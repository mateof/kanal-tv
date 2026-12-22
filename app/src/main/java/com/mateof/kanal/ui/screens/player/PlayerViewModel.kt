package com.mateof.kanal.ui.screens.player

import com.mateof.kanal.data.prefs.CastRouteMode
import com.mateof.kanal.cast.DirectRefused
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.datasource.HttpDataSource
import com.mateof.kanal.core.formatDuration
import com.mateof.kanal.R
import com.mateof.kanal.core.SleepTimer
import com.mateof.kanal.core.UiText
import com.mateof.kanal.cast.CastController
import com.mateof.kanal.cast.CastDevice
import com.mateof.kanal.cast.CastHints
import com.mateof.kanal.cast.CastRequest
import com.mateof.kanal.cast.CastDiscovery
import com.mateof.kanal.cast.webos.WebOsClient
import com.mateof.kanal.core.log.FileLogger
import com.mateof.kanal.data.db.ChannelEntity
import com.mateof.kanal.data.db.EpgEntity
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.model.Source
import com.mateof.kanal.data.model.favoriteKey
import com.mateof.kanal.data.net.redactUrl
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.prefs.SubtitleLook
import com.mateof.kanal.data.prefs.SubtitleSize
import com.mateof.kanal.data.prefs.Settings
import com.mateof.kanal.data.repo.AccountRepository
import com.mateof.kanal.data.repo.AccountStatus
import com.mateof.kanal.data.repo.ContentRepository
import com.mateof.kanal.data.repo.EpgRepository
import com.mateof.kanal.data.repo.Playable
import com.mateof.kanal.data.repo.PlaybackRepository
import com.mateof.kanal.player.PlayerFactory
import com.mateof.kanal.player.StreamProbe
import com.mateof.kanal.player.MiniPlayer
import com.mateof.kanal.player.PipController
import com.mateof.kanal.player.PlayerHandover
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.mateof.kanal.link.KIND_REMOTE
import com.mateof.kanal.data.download.DownloadItem
import com.mateof.kanal.data.download.DownloadRepository
import com.mateof.kanal.data.download.EnqueueResult
import com.mateof.kanal.data.model.TrackChoice
import com.mateof.kanal.ui.screens.downloads.KIND_RECORDING
import com.mateof.kanal.link.KanalPeer
import com.mateof.kanal.link.LinkClient
import com.mateof.kanal.link.LinkInbox
import com.mateof.kanal.link.NowPlaying
import kotlinx.coroutines.async
import javax.inject.Inject

/** How many silent reconnections before the user is told something is wrong. */
private const val MAX_RECONNECTS = 6

/**
 * How long to leave a panel alone when it says the channel is still stopping.
 * Dispatcharr's own wait before it will hand one over again is five seconds.
 */
private const val NOT_READY_DELAY_MS = 6_000L
private const val MAX_NOT_READY_WAITS = 2

/**
 * How long the clock may run with no new frame on screen before the picture is
 * taken for frozen. Long enough that a channel at a handful of frames a second
 * never trips it.
 */
private const val FROZEN_PICTURE_MS = 5_000L

/** Reloads the watchdog may do on its own for one item before leaving it be. */
private const val MAX_FROZEN_RELOADS = 3

/** Ticks of half a second between progress writes. */
private const val SAVE_EVERY_TICKS = 30

/** Grace for the provider to notice the connection has gone. */
private const val SLOT_RELEASE_MS = 1_200L

/** Seconds of grace before an episode rolls into the next one. */
private const val NEXT_UP_SECONDS = 8

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f, 2f)
private const val SKIP_INTRO_MS = 85_000L
const val RECORD_UNTIL_END = -1

/** Tiles loaded either side of the selection for the channel strip. */
private const val STRIP_WINDOW = 40

data class TrackOption(
    val id: String,
    /** What the provider called the track, or null when it did not name it. */
    val name: String?,
    /** Codec and channel count, already formatted; may be empty. */
    val details: String,
    /** 1-based position, used to name a track the provider left unnamed. */
    val number: Int,
    val selected: Boolean,
    val groupIndex: Int,
    val trackIndex: Int
)

/**
 * A channel being looked at without being tuned to.
 *
 * Up and down walk the list while the current channel carries on playing, so
 * the guide can be checked before committing to a change. Holds its own copy of
 * what to show, because none of it belongs to what is on screen.
 */
data class BrowseInfo(
    val index: Int,
    val title: String,
    val subtitle: String,
    val logo: String,
    val now: EpgEntity? = null,
    val next: EpgEntity? = null
)

/**
 * What the stream is actually doing, for when "va a trompicones" needs a number.
 *
 * Read straight off the player rather than measured here: the decoder counters
 * and the buffer are the ones that tell a weak connection apart from a picture
 * the device cannot keep up with.
 */
data class PlaybackStats(
    val resolution: String,
    val videoCodec: String,
    val bitrateKbps: Int,
    /** True when the figure is the measured throughput, not a declared one. */
    val measuredBitrate: Boolean,
    val frameRate: Float,
    val audioCodec: String,
    val audioChannels: Int,
    val bufferedMs: Long,
    val droppedFrames: Int
)

/** The episode queued up behind the one that just finished. */
data class NextUp(
    val episodeId: String,
    val title: String,
    val secondsLeft: Int
)

data class PlayerUiState(
    val playable: Playable? = null,
    val loading: Boolean = true,
    val error: UiText? = null,
    val buffering: Boolean = false,
    val playing: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val now: EpgEntity? = null,
    val next: EpgEntity? = null,
    val audioTracks: List<TrackOption> = emptyList(),
    val subtitleTracks: List<TrackOption> = emptyList(),
    val channelIndex: Int = -1,
    val channelCount: Int = 0,
    /** Non-null while the arrows are walking the list instead of zapping. */
    val browse: BrowseInfo? = null,
    /** Every channel that can be zapped to, in order; the strip's tiles. */
    val channelIds: List<String> = emptyList(),
    /** Rows loaded so far for those ids, keyed by stream id. */
    val stripChannels: Map<String, ChannelEntity> = emptyMap(),
    /** True from queueing a new channel until its first frame is on screen. */
    val switching: Boolean = false,
    /** Non-zero while silently reconnecting after a dropout. */
    val reconnectAttempt: Int = 0,
    val castDevices: List<CastDevice> = emptyList(),
    /** Other devices with Kanal open on the network. */
    val castPeers: List<KanalPeer> = emptyList(),
    val castSearching: Boolean = false,
    /** An LG television waiting for its owner to accept Kanal. */
    val castPairing: String? = null,
    /** Name of the device the stream was handed to, if any. */
    val castingTo: String? = null,
    /** Whether the stream goes through this phone rather than straight from the server. */
    val castViaPhone: Boolean = false,
    /** Why the last attempt failed, shown as-is: the UPnP code is the clue. */
    val castError: String? = null,
    /** Plain-language reading of the renderer's refusal, when it is known. */
    val castHint: UiText? = null,
    /** Directo failed in a way the relay gets past: offer it. */
    val castCanTryRelay: Boolean = false,
    /** What the server actually answered, when a stream would not play. */
    val errorDetail: UiText? = null,
    /** Set when the reason is simply that the account has no free connection. */
    val errorAccount: AccountStatus? = null,
    /** Counting down to the next episode, or null when nothing follows. */
    val nextUp: NextUp? = null,
    val upcoming: NextUp? = null,
    val upcomingDismissed: Boolean = false,
    /** Non-null while the stats overlay is on. */
    val stats: PlaybackStats? = null,
    val subtitleSize: SubtitleSize = SubtitleSize.NORMAL,
    val subtitleLook: SubtitleLook = SubtitleLook.OUTLINED,
    /** True while what is playing can be made a favourite at all. */
    val canFavorite: Boolean = false,
    val isFavorite: Boolean = false,
    /** Days the provider sent guide for, for the in-player guide panel. */
    val guideDays: List<Long> = emptyList(),
    val selectedDay: Long = 0L,
    val dayProgrammes: List<EpgEntity> = emptyList(),
    val speed: Float = 1f,
    val recording: DownloadItem? = null,
    val recordMessage: UiText? = null
)

@HiltViewModel
class PlayerViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val content: ContentRepository,
    private val playback: PlaybackRepository,
    private val epg: EpgRepository,
    private val playerFactory: PlayerFactory,
    private val handover: PlayerHandover,
    private val mini: MiniPlayer,
    private val pip: PipController,
    private val sleepTimer: SleepTimer,
    private val probe: StreamProbe,
    private val accounts: AccountRepository,
    private val discovery: CastDiscovery,
    webOs: WebOsClient,
    private val cast: CastController,
    private val inbox: LinkInbox,
    private val link: LinkClient,
    private val downloads: DownloadRepository,
    private val logger: FileLogger
) : ViewModel() {

    private val _state = MutableStateFlow(PlayerUiState())
    val state: StateFlow<PlayerUiState> = _state.asStateFlow()

    var player: ExoPlayer? = null
        private set

    private var source: Source? = null
    private var channelIds: List<String> = emptyList()
    private var ticker: Job? = null
    private var loadedKey = ""
    private var loadedKind = ""
    private var loadedItemId = ""
    private var loadedStart = 0L

    /** Set just before the screen closes to leave the picture in a corner of the app. */
    private var minimizing = false

    /** Urls still to try for the current item, in order. */
    private var candidates: List<String> = emptyList()
    private var candidateIndex = 0
    private var reconnectJob: Job? = null
    private var favoritesJob: Job? = null
    private var browseJob: Job? = null
    private var nextUpJob: Job? = null
    private var reconnects = 0

    private var statsOn = false

    /** Where the arrows have walked to, kept out of the state so it can lead it. */
    private var browseIndex: Int? = null

    /** Channel rows fetched for the strip, kept across openings. */
    private val stripRows = mutableMapOf<String, ChannelEntity>()

    /** Stamped when a stream is queued, to time how long the picture takes. */
    private var startedAt = 0L

    /** Identifies what is playing, for the handover to match on. */
    private var streamKey = ""
    private var signature = ""

    /** Set while the app is away, with where to come back to for a film. */
    private var standing = false
    private var standbyPositionMs = 0L

    /** Mirrors "recordar el último canal": without it there is nobody to hand to. */
    private var keepChannelOnExit = false
    private var resilient = false

    /** Whether this item ever put a frame on screen; see [isRecoverable]. */
    private var everPlayed = false

    /** How many times the panel has been given a moment to get ready. */
    private var notReadyWaits = 0

    /** Last decoder output seen by [watchForFrozenPicture], and when it moved. */
    private var lastRenderedFrames = -1
    private var lastDroppedFrames = 0
    private var lastFrameAt = 0L
    private var frozenReloads = 0

    /** The device the stream was handed to, so a relay that ends can be matched to it. */
    private var castDevice: CastDevice? = null

    /** Kept after it stops, so a resend from the panel can be matched to it. */
    private var lastCastDevice: CastDevice? = null

    /** The device a send just failed on, for "try through the phone". */
    private var failedCastDevice: CastDevice? = null

    /** Another Kanal the stream was handed to, which plays it by itself. */
    private var castPeer: KanalPeer? = null

    init {
        viewModelScope.launch {
            webOs.pairing.collect { _state.value = _state.value.copy(castPairing = it) }
        }
        // The device that sent this here took it back: let go of the stream
        // completely, rather than parking it in the preview as leaving
        // normally would.
        viewModelScope.launch {
            inbox.stops.collect {
                keepChannelOnExit = false
                player?.stop()
            }
        }
        // The relay can end without anyone here asking: the television went
        // away, or the phone lost the network or the server. The picture
        // comes back here, as with "bring it back".
        // The transmission panel is about to send again what stopped: the
        // picture this screen took back has to let go of the connection first.
        viewModelScope.launch {
            cast.reclaiming.collect { device ->
                if (castDevice != null || device.controlUrl != lastCastDevice?.controlUrl) return@collect
                player?.stop()
            }
        }
        viewModelScope.launch {
            cast.resumed.collect { resumed ->
                if (resumed.device.controlUrl != lastCastDevice?.controlUrl) return@collect
                castDevice = resumed.device
                _state.value = _state.value.copy(
                    castingTo = resumed.device.name,
                    castViaPhone = resumed.outcome.viaPhone,
                    castError = null,
                    castHint = null
                )
            }
        }
        viewModelScope.launch {
            cast.ended.collect { ended ->
                if (ended.device.controlUrl != castDevice?.controlUrl) return@collect
                castDevice = null
                val resumeFrom = _state.value.positionMs
                _state.value = _state.value.copy(
                    castingTo = null,
                    castViaPhone = false,
                    castError = ended.problem,
                    castHint = ended.hint
                )
                delay(SLOT_RELEASE_MS)
                resumeLocally(resumeFrom)
            }
        }
        // Followed rather than read once: changing them in the settings while a
        // film is paused behind should land without reopening anything.
        viewModelScope.launch {
            prefs.settings.collect { settings ->
                _state.value = _state.value.copy(
                    subtitleSize = settings.subtitleSize,
                    subtitleLook = settings.subtitleLook
                )
            }
        }
    }

    fun load(kind: String, itemId: String, startMillis: Long) {
        val key = "$kind/$itemId/$startMillis"
        if (loadedKey == key) return
        loadedKey = key
        loadedKind = kind
        loadedItemId = itemId
        loadedStart = startMillis

        viewModelScope.launch {
            // Sent from another device as a bare url: there may be no source
            // here at all, and nothing to zap through.
            if (kind == KIND_RECORDING) {
                val item = prefs.downloadsNow().firstOrNull { it.id == itemId && it.isDone }
                if (item == null) {
                    _state.value = _state.value.copy(loading = false, error = UiText(R.string.error_not_found))
                } else {
                    start(
                        Playable(
                            kind = ContentKind.MOVIE,
                            sourceId = "",
                            itemId = item.id,
                            title = item.title,
                            subtitle = item.subtitle,
                            logo = item.cover,
                            url = item.target,
                            userAgent = prefs.settings.first().userAgent,
                            isLive = false
                        )
                    )
                }
                return@launch
            }
            if (kind == KIND_REMOTE) {
                val playable = inbox.remote(itemId)
                if (playable == null) {
                    _state.value = _state.value.copy(loading = false, error = UiText(R.string.error_not_found))
                } else {
                    start(playable)
                }
                return@launch
            }

            val current = prefs.activeSource.first()
            if (current == null) {
                _state.value = _state.value.copy(loading = false, error = UiText(R.string.error_no_source))
                return@launch
            }
            source = current

            val resolved = resolve(current, kind, itemId, startMillis)
            // A film sent from another device carries on from where it was there.
            val playable = inbox.takeStartPosition(kind, itemId)
                ?.let { position -> resolved?.copy(startPositionMs = position) }
                ?: resolved
            if (playable == null) {
                _state.value = _state.value.copy(loading = false, error = UiText(R.string.error_not_found))
                return@launch
            }

            if (playable.isLive || kind == "LIVE") {
                channelIds = content.channelIds(current.id, "", "")
                _state.value = _state.value.copy(channelIds = channelIds)
            }

            start(playable)
        }
    }

    private suspend fun resolve(
        source: Source,
        kind: String,
        itemId: String,
        startMillis: Long
    ): Playable? = when (kind) {
        "MOVIE" -> content.movie(source.id, itemId)?.let { playback.forMovie(source, it) }
        "SERIES" -> content.episode(source.id, itemId)?.let { episode ->
            val series = content.seriesById(source.id, episode.seriesId)
            playback.forEpisode(source, episode, series?.name.orEmpty())
        }

        else -> content.channel(source.id, itemId)?.let { channel ->
            if (startMillis > 0) {
                val programme = epg.window(
                    source.id,
                    channel.epgChannelId,
                    startMillis - 1,
                    startMillis + 1
                ).firstOrNull { it.start == startMillis }
                if (programme != null) {
                    playback.forCatchup(source, channel, programme)
                        ?: playback.forChannel(source, channel)
                } else {
                    playback.forChannel(source, channel)
                }
            } else {
                playback.forChannel(source, channel)
            }
        }
    }

    private suspend fun start(playable: Playable) {
        startedAt = System.currentTimeMillis()
        val settings = prefs.settings.first()
        resilient = settings.resilientPlayback
        keepChannelOnExit = settings.keepLastChannel
        reconnectJob?.cancel()
        reconnects = 0
        everPlayed = false
        notReadyWaits = 0
        frozenReloads = 0
        lastRenderedFrames = -1
        signature = buildSignature(settings, playable.userAgent)
        val previousKey = streamKey
        streamKey = playable.url

        // The preview may already be playing this very channel. Taking its
        // player over keeps the connection and the buffer, so opening a channel
        // from the list is instant instead of reconnecting from scratch.
        var adoptedFromPreview = false
        // Or the corner of the app, when it is the same thing coming back full size.
        val adopted = player ?: (handover.adopt(streamKey, signature) ?: mini.adopt(streamKey, signature))?.also {
            it.addListener(listener)
            player = it
            adoptedFromPreview = true
        }
        val fresh = adopted == null
        // Something else is in the corner: one stream at a time, so it goes
        // before this one asks the provider for another connection.
        if (fresh) mini.close()
        val exo = adopted ?: playerFactory.create(
            playable.userAgent,
            settings.bufferProfile,
            settings.resilientPlayback,
            settings.subtitlesEnabled
        ).also {
            it.addListener(listener)
            player = it
        }

        candidates = listOf(playable.url) + playable.fallbackUrls
        candidateIndex = 0

        // Only a player taken over from the preview is already showing this
        // stream. Anything else has to be pointed at it — including the player
        // we already had, which is the case when changing channel. Skipping this
        // left the previous channel running: it carried on until it happened to
        // fail, and only then did the retry pick up the new url, which is what
        // made a change of channel take seconds and sound like the old one.
        // A player taken over from the preview is only worth keeping if it is
        // still running one. After standby the preview is stopped, and adopting
        // it without giving it the url again left the screen with a player that
        // had nothing to play — the picture never arrived and nothing said why.
        val idle = adopted?.playbackState == Player.STATE_IDLE
        val alreadyPlayingThis =
            (adoptedFromPreview && !idle) || (!fresh && previousKey == playable.url && !idle)
        if (!alreadyPlayingThis) {
            // Stopped first and on purpose: a channel change should cut, not
            // fade. It also frees the provider's connection slot before the
            // next request asks for another one.
            exo.stop()
            exo.clearMediaItems()
            _state.value = _state.value.copy(switching = true)
            val item = playerFactory.mediaItem(playable.url, playable.title)
            if (playable.startPositionMs > 0 && !playable.isLive) {
                logger.i("Player", "Se reanuda en ${formatDuration(playable.startPositionMs)}")
                exo.setMediaItem(item, playable.startPositionMs)
            } else {
                exo.setMediaItem(item)
            }
            exo.prepare()
        }
        exo.playWhenReady = true
        val speed = if (playable.isLive) 1f else _state.value.speed
        if (exo.playbackParameters.speed != speed) exo.setPlaybackSpeed(speed)

        val index = channelIds.indexOf(playable.itemId)
        _state.value = _state.value.copy(
            playable = playable,
            loading = false,
            error = null,
            errorDetail = null,
            errorAccount = null,
            nextUp = null,
            channelIndex = index,
            channelCount = channelIds.size,
            reconnectAttempt = 0,
            speed = speed
        )
        logger.i("Player", "Reproduciendo '${playable.title}'")
        inbox.reportNowPlaying(NowPlaying(playable.title, playable.startPositionMs, playable.isLive))

        loadGuide(playable)
        watchFavorites(playable)
        watchRecording(playable)
        loadUpcoming(playable)
        startTicker()
    }

    private fun loadUpcoming(playable: Playable) {
        _state.value = _state.value.copy(upcoming = null, upcomingDismissed = false)
        if (playable.kind != ContentKind.SERIES || playable.sourceId.isBlank()) return
        val current = source ?: return
        viewModelScope.launch {
            val episode = content.episode(current.id, playable.itemId) ?: return@launch
            val next = content.episodeAfter(episode) ?: return@launch
            if (_state.value.playable?.itemId != playable.itemId) return@launch
            val label = next.title.ifBlank { "T${next.season}E${next.number}" }
            _state.value = _state.value.copy(upcoming = NextUp(next.episodeId, label, 0))
        }
    }

    fun playNextEpisode() {
        val upcoming = _state.value.upcoming ?: return
        recordProgress()
        nextUpJob?.cancel()
        nextUpJob = viewModelScope.launch { startEpisode(upcoming.episodeId) }
    }

    fun dismissUpcoming() {
        _state.value = _state.value.copy(upcomingDismissed = true)
    }

    /**
     * Keeps the menu's favourite entry honest for whatever is playing now.
     *
     * Read from the stored set rather than kept as a local flag, so marking a
     * channel here and marking it in the list cannot disagree. Zapping restarts
     * the subscription, since the answer belongs to the channel, not the player.
     *
     * An episode is deliberately left out: favourites of that kind are keyed by
     * series, and an episode id in that slot would save something the series
     * page could never find again.
     */
    private fun watchFavorites(playable: Playable) {
        favoritesJob?.cancel()
        val kind = playable.kind
        if ((kind != ContentKind.LIVE && kind != ContentKind.MOVIE) || playable.sourceId.isBlank()) {
            _state.value = _state.value.copy(canFavorite = false, isFavorite = false)
            return
        }
        val key = favoriteKey(kind, playable.sourceId, playable.itemId)
        favoritesJob = viewModelScope.launch {
            prefs.favorites.collect { keys ->
                _state.value = _state.value.copy(
                    canFavorite = true,
                    isFavorite = keys.contains(key)
                )
            }
        }
    }

    fun toggleFavorite() {
        val playable = _state.value.playable ?: return
        if (!_state.value.canFavorite) return
        viewModelScope.launch {
            val nowFavorite = prefs.toggleFavorite(playable.kind, playable.sourceId, playable.itemId)
            logger.d("Player", "Favorito '${playable.title}': $nowFavorite")
        }
    }

    private fun loadGuide(playable: Playable) {
        if (!playable.isLive || playable.epgChannelId.isBlank()) {
            _state.value = _state.value.copy(
                now = null,
                next = null,
                guideDays = emptyList(),
                dayProgrammes = emptyList()
            )
            return
        }
        viewModelScope.launch {
            val current = source ?: return@launch
            val channelId = playable.epgChannelId
            val nowNext = epg.nowNext(current.id, channelId)
            val days = epg.availableDays(current.id, channelId)
            val today = days.firstOrNull() ?: 0L
            _state.value = _state.value.copy(
                now = nowNext.now,
                next = nowNext.next,
                guideDays = days,
                selectedDay = today,
                dayProgrammes = if (today > 0) {
                    epg.programmesOfDay(current.id, channelId, today)
                } else {
                    emptyList()
                }
            )
        }
    }

    fun selectGuideDay(day: Long) {
        val channelId = _state.value.playable?.epgChannelId.orEmpty()
        val current = source ?: return
        if (channelId.isBlank()) return
        viewModelScope.launch {
            _state.value = _state.value.copy(
                selectedDay = day,
                dayProgrammes = epg.programmesOfDay(current.id, channelId, day)
            )
        }
    }

    /** Refreshes now/next so the OSD is right after a programme changes over. */
    fun refreshNowNext() {
        val playable = _state.value.playable ?: return
        if (!playable.isLive || playable.epgChannelId.isBlank()) return
        viewModelScope.launch {
            val current = source ?: return@launch
            val nowNext = epg.nowNext(current.id, playable.epgChannelId)
            _state.value = _state.value.copy(now = nowNext.now, next = nowNext.next)
        }
    }

    private fun startTicker() {
        ticker?.cancel()
        ticker = viewModelScope.launch {
            // Progress is written every so often as well as on pause and on the
            // way out: a film left running when the app is killed from the
            // launcher would otherwise resume from where it last paused.
            var sinceSave = 0
            while (true) {
                val exo = player
                if (exo != null) {
                    if (++sinceSave >= SAVE_EVERY_TICKS && exo.isPlaying) {
                        sinceSave = 0
                        recordProgress()
                    }
                    watchForFrozenPicture(exo)
                    _state.value.playable?.let { playing ->
                        inbox.reportNowPlaying(
                            NowPlaying(playing.title, exo.currentPosition.coerceAtLeast(0), playing.isLive)
                        )
                    }
                    _state.value = _state.value.copy(
                        positionMs = exo.currentPosition.coerceAtLeast(0),
                        durationMs = exo.duration.takeIf { it > 0 } ?: 0L,
                        playing = exo.isPlaying,
                        buffering = exo.playbackState == Player.STATE_BUFFERING,
                        stats = if (statsOn) readStats(exo) else null
                    )
                }
                delay(500)
            }
        }
    }

    private val listener = object : Player.Listener {
        override fun onPlayerError(error: PlaybackException) {
            // The status and the position go in too: a refusal right after a
            // seek reads very differently from one on the first request.
            val status = (error.cause as? HttpDataSource.InvalidResponseCodeException)
                ?.let { " · HTTP ${it.responseCode}" }.orEmpty()
            val at = player?.currentPosition?.takeIf { it > 0 && _state.value.playable?.isLive == false }
                ?.let { " · en ${formatDuration(it)}" }.orEmpty()
            logger.w("Player", "Error de reproducción: ${error.errorCodeName}$status$at")
            // A stream that would not parse gets asked what it sent before
            // anything else is decided: the answer is often "the channel is
            // still shutting down, try again shortly", and walking through the
            // other formats only makes that worse.
            if (worthAskingTheServer(error) && notReadyWaits < MAX_NOT_READY_WAITS) {
                _state.value = _state.value.copy(error = null, buffering = true)
                viewModelScope.launch { resolveParsingFailure(error) }
                return
            }
            giveUpOrRetry(error, null)
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) offerNextEpisode()
        }

        // The new channel is on screen, so the picture is worth keeping again if
        // the connection stumbles later.
        override fun onRenderedFirstFrame() {
            everPlayed = true
            if (_state.value.switching) _state.value = _state.value.copy(switching = false)
            // A picture is the only proof that this url was the right one, so
            // the note is taken here and not when playback merely started.
            val playable = _state.value.playable ?: return
            viewModelScope.launch { playback.rememberWorkingCandidate(playable, candidateIndex) }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            // The floating window is given the picture's own shape, so a 4:3
            // channel does not end up letterboxed inside a 16:9 box.
            pip.setVideoSize(videoSize.width, videoSize.height)
        }

        override fun onTracksChanged(tracks: Tracks) {
            _state.value = _state.value.copy(
                audioTracks = optionsFor(tracks, C.TRACK_TYPE_AUDIO),
                subtitleTracks = optionsFor(tracks, C.TRACK_TYPE_TEXT)
            )
            applySeriesTracks(tracks)
        }

        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying && startedAt > 0) {
                logger.i("Player", "Primera imagen en ${System.currentTimeMillis() - startedAt} ms")
                startedAt = 0
            }
            // A clean run means the dropout is over; let it earn its retries back.
            if (isPlaying && _state.value.reconnectAttempt > 0) {
                reconnects = 0
                _state.value = _state.value.copy(reconnectAttempt = 0)
            }
            _state.value = _state.value.copy(playing = isPlaying)
            if (!isPlaying) recordProgress()
        }
    }

    /**
     * Whether to go and ask the url what it is sending before deciding anything.
     *
     * Only before a first frame: until then every failure is "this never
     * started", and the panel's own answer settles it in one request. A channel
     * caught mid-teardown shows up in several disguises — a container that will
     * not parse, and, once the loader has spent its retries on the same note, a
     * plain timeout — so the disguise is not what is checked.
     */
    private fun worthAskingTheServer(error: PlaybackException): Boolean {
        if (everPlayed) return false
        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
            PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
            PlaybackException.ERROR_CODE_TIMEOUT -> true

            else -> false
        }
    }

    /**
     * Waits out a channel that is not ready yet, or lets the usual path run.
     *
     * The panel answers a request that arrives too soon with a note — HTTP 200,
     * labelled as video, a sentence of JSON inside. Nothing is wrong with the
     * channel: it needs a few seconds to finish letting go of the last viewer,
     * and asking again immediately only restarts that clock.
     */
    private suspend fun resolveParsingFailure(error: PlaybackException) {
        val url = candidates.getOrNull(candidateIndex)
        val userAgent = _state.value.playable?.userAgent
        val report = if (url != null && userAgent != null) probe.inspect(url, userAgent) else null

        if (report?.notReady == true && url != null) {
            notReadyWaits++
            logger.i(
                "Player",
                "El servidor aún no tiene el canal listo; se reintenta en ${NOT_READY_DELAY_MS}ms " +
                    "(espera $notReadyWaits/$MAX_NOT_READY_WAITS)"
            )
            delay(NOT_READY_DELAY_MS)
            val exo = player ?: return
            reopen(exo, url)
            exo.playWhenReady = true
            return
        }
        giveUpOrRetry(error, report?.message)
    }

    /** The old path: another format, a reconnection, or an error on screen. */
    private fun giveUpOrRetry(error: PlaybackException, detail: UiText?) {
        if (tryNextCandidate(error)) return
        if (scheduleReconnect(error)) return
        logger.e("Player", "Sin más formatos que probar", error)
        _state.value = _state.value.copy(
            error = friendlyError(error),
            errorDetail = detail,
            buffering = false,
            playing = false
        )
        // Already asked when the failure was a parsing one.
        if (detail == null) examineFailure(error)
    }

    /**
     * Asks the url that just failed what it was really serving.
     *
     * Only for the failures where the answer is in doubt — a container nothing
     * could read. A timeout or a refused connection already says what happened.
     */
    private fun examineFailure(error: PlaybackException) {
        if (!worthExamining(error)) return
        val url = candidates.getOrNull(candidateIndex) ?: return
        val userAgent = _state.value.playable?.userAgent ?: return
        viewModelScope.launch {
            // The stream first. A panel that cannot reach the provider answers
            // with a sentence saying so, and repeating it beats any guess made
            // from the account's counters — which is exactly the guess that was
            // being made: a burst of failed attempts fills the connection count
            // for a moment, and the screen blamed a full account for a file the
            // server never had.
            val detail = probe.describe(url, userAgent)
            if (detail != null) _state.value = _state.value.copy(errorDetail = detail)

            val current = source ?: return@launch
            val account = accounts.refresh(current)
            // Kept for the case it was written for: nothing else to say, and
            // the panel really is out of connections.
            if (detail == null && account?.full == true) {
                _state.value = _state.value.copy(errorAccount = account)
            }
        }
    }

    /**
     * Whether asking the url what it served is likely to add anything.
     *
     * A container nothing could read, and now a bad status too: the message the
     * user was shown for one of those said "too many open connections?" for any
     * refusal at all, which sent more than one afternoon looking at the wrong
     * thing. A panel that cannot fetch from its provider answers with a
     * sentence explaining exactly that, and it is worth going to get it.
     */
    private fun worthExamining(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> true

        else -> false
    }

    /**
     * Panels are inconsistent channel by channel: some only answer in MPEG-TS,
     * some only in HLS, and a few still use the prefix-less path. When the
     * failure looks like "this is not what I asked for", walk the alternatives
     * instead of showing the user an error they cannot act on.
     *
     * @return true when another url was queued.
     */
    private fun tryNextCandidate(error: PlaybackException): Boolean {
        if (!isWorthRetrying(error)) return false
        if (candidateIndex + 1 >= candidates.size) return false
        val exo = player ?: return false

        candidateIndex++
        val url = candidates[candidateIndex]
        val title = _state.value.playable?.title.orEmpty()
        logger.i("Player", "Reintentando '$title' con ${redactUrl(url)}")
        // Written down now and not only on success: otherwise a panel that
        // never answers the preferred format is met with the same wasted
        // attempt on every channel, for ever — and against a server that drops
        // a channel as soon as its last viewer leaves, that wasted attempt is
        // what keeps the good one from working.
        _state.value.playable?.let { playable ->
            viewModelScope.launch { playback.rememberCandidateToTry(playable, candidateIndex) }
        }

        _state.value = _state.value.copy(error = null, buffering = true)
        reopen(exo, url)
        exo.playWhenReady = true
        return true
    }

    /**
     * Points the player at [url] again, from where it was for anything but a
     * live channel.
     *
     * A bare `setMediaItem` starts from zero. Every retry used to go through
     * one, so a film whose first request after a seek failed — or one resumed
     * from the middle, whose first request is a seek — came back from the
     * beginning, and to the user it looked as if resuming never worked.
     */
    private fun reopen(exo: ExoPlayer, url: String) {
        val item = playerFactory.mediaItem(url, _state.value.playable?.title.orEmpty())
        val at = exo.currentPosition
        if (_state.value.playable?.isLive == false && at > 0) {
            exo.setMediaItem(item, at)
        } else {
            exo.setMediaItem(item)
        }
        exo.prepare()
    }

    private fun isWorthRetrying(error: PlaybackException): Boolean = when (error.errorCode) {
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS,
        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED -> true

        else -> false
    }

    /**
     * A stream that dies mid-programme is almost always the provider hiccuping,
     * not something the user can act on. Rather than dropping an error on the
     * screen, reconnect quietly a few times and only give up if it keeps failing.
     *
     * @return true when a reconnection was queued.
     */
    private fun scheduleReconnect(error: PlaybackException): Boolean {
        if (!resilient) return false
        if (!isRecoverable(error)) return false
        if (reconnects >= MAX_RECONNECTS) return false
        val exo = player ?: return false

        reconnects++
        val delayMs = (1_000L * reconnects).coerceAtMost(6_000L)
        logger.i("Player", "Reconectando en ${delayMs}ms (intento $reconnects/$MAX_RECONNECTS)")
        _state.value = _state.value.copy(
            reconnectAttempt = reconnects,
            error = null,
            buffering = true
        )

        reconnectJob?.cancel()
        reconnectJob = viewModelScope.launch {
            delay(delayMs)
            // Always come back on the candidate that was working.
            val url = candidates.getOrNull(candidateIndex)
            if (url != null) reopen(exo, url) else exo.prepare()
            exo.playWhenReady = true
        }
        return true
    }

    /**
     * Only reconnect when the *connection* broke. Decoding and container errors
     * usually mean the source itself is damaged — a weak aerial feeding a DVB
     * tuner, for instance — and restarting the stream on every corrupt frame
     * replaces a momentary artefact with a full rebuffer. Riding it out is
     * better, and ExoPlayer already skips what it cannot decode.
     */
    private fun isRecoverable(error: PlaybackException): Boolean = when (error.errorCode) {
        // A refusal that arrives before a single frame is not a stumble: the
        // answer will be the same however many times it is asked, and each
        // attempt opens another session on the server — which is what made a
        // file the panel could not fetch look like an account out of
        // connections. Once something has played, the same code means the
        // stream dropped, and retrying is right.
        //
        // A film whose container has already been read is the exception: the
        // server has the file, and a refusal on the next request — the one a
        // seek or a resume makes — is the account's only connection not yet
        // released after the request before it.
        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS -> everPlayed || fileAlreadyRead()

        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT,
        PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
        PlaybackException.ERROR_CODE_TIMEOUT -> true

        else -> false
    }

    private fun fileAlreadyRead(): Boolean =
        _state.value.playable?.isLive == false && (player?.duration ?: C.TIME_UNSET) > 0

    private fun optionsFor(tracks: Tracks, type: Int): List<TrackOption> {
        val options = mutableListOf<TrackOption>()
        tracks.groups.forEachIndexed { groupIndex, group ->
            if (group.type != type) return@forEachIndexed
            for (trackIndex in 0 until group.length) {
                val format = group.getTrackFormat(trackIndex)
                val language = format.language?.takeIf { it.isNotBlank() && it != "und" }
                val name = (format.label ?: language)?.let { base ->
                    if (language != null && format.label != null) "$base ($language)" else base
                }
                val details = buildString {
                    format.codecs?.let { append(" · $it") }
                    if (type == C.TRACK_TYPE_AUDIO && format.channelCount > 0) {
                        append(" · ${format.channelCount}ch")
                    }
                }
                options += TrackOption(
                    id = "$groupIndex:$trackIndex",
                    name = name,
                    details = details,
                    number = options.size + 1,
                    selected = group.isTrackSelected(trackIndex),
                    groupIndex = groupIndex,
                    trackIndex = trackIndex
                )
            }
        }
        return options
    }

    private var tracksAppliedFor = ""

    private fun seriesTrackKey(): String? {
        val playable = _state.value.playable ?: return null
        if (playable.kind != ContentKind.SERIES || playable.seriesId.isBlank()) return null
        return "${playable.sourceId}:${playable.seriesId}"
    }

    private fun trackIdentity(format: androidx.media3.common.Format): String =
        listOfNotNull(format.language?.takeIf { it.isNotBlank() && it != "und" }, format.label?.takeIf { it.isNotBlank() })
            .joinToString("|")

    private fun applySeriesTracks(tracks: Tracks) {
        val key = seriesTrackKey() ?: return
        val itemId = _state.value.playable?.itemId ?: return
        if (tracksAppliedFor == itemId || tracks.groups.isEmpty()) return
        tracksAppliedFor = itemId
        viewModelScope.launch {
            val choice = prefs.trackChoice(key) ?: return@launch
            val exo = player ?: return@launch
            var params = exo.trackSelectionParameters.buildUpon()
            var changed = false
            fun find(type: Int, identity: String): Pair<androidx.media3.common.TrackGroup, Int>? {
                if (identity.isBlank()) return null
                for (group in exo.currentTracks.groups) {
                    if (group.type != type) continue
                    for (index in 0 until group.length) {
                        val id = trackIdentity(group.getTrackFormat(index))
                        if (id == identity) return group.mediaTrackGroup to index
                    }
                }
                val language = identity.substringBefore('|')
                for (group in exo.currentTracks.groups) {
                    if (group.type != type) continue
                    for (index in 0 until group.length) {
                        if (group.getTrackFormat(index).language == language) return group.mediaTrackGroup to index
                    }
                }
                return null
            }
            find(C.TRACK_TYPE_AUDIO, choice.audio)?.let { (group, index) ->
                params = params.setOverrideForType(TrackSelectionOverride(group, index))
                changed = true
            }
            if (choice.subtitlesOff) {
                params = params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
                changed = true
            } else {
                find(C.TRACK_TYPE_TEXT, choice.subtitle)?.let { (group, index) ->
                    params = params.setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
                        .setOverrideForType(TrackSelectionOverride(group, index))
                    changed = true
                }
            }
            if (changed) {
                exo.trackSelectionParameters = params.build()
                logger.d("Player", "Pistas recordadas de la serie aplicadas")
            }
        }
    }

    private fun rememberSeriesTracks(audio: String? = null, subtitle: String? = null, subtitlesOff: Boolean? = null) {
        val key = seriesTrackKey() ?: return
        viewModelScope.launch {
            val current = prefs.trackChoice(key) ?: TrackChoice()
            prefs.rememberTrackChoice(
                key,
                current.copy(
                    audio = audio ?: current.audio,
                    subtitle = subtitle ?: current.subtitle,
                    subtitlesOff = subtitlesOff ?: current.subtitlesOff
                )
            )
        }
    }

    fun cycleSpeed() {
        val exo = player ?: return
        val next = SPEEDS[(SPEEDS.indexOf(_state.value.speed).takeIf { it >= 0 }?.plus(1) ?: 1) % SPEEDS.size]
        exo.setPlaybackSpeed(next)
        _state.value = _state.value.copy(speed = next)
    }

    fun skipIntro() = seekBy(SKIP_INTRO_MS)

    fun record(minutes: Int) = viewModelScope.launch {
        val playable = _state.value.playable ?: return@launch
        val current = source ?: return@launch
        val channel = content.channel(current.id, playable.itemId) ?: return@launch
        val title = _state.value.now?.title?.takeIf { minutes == RECORD_UNTIL_END }
        val length = if (minutes == RECORD_UNTIL_END) {
            val end = _state.value.now?.stop ?: return@launch
            ((end - System.currentTimeMillis()) / 60_000L).toInt() + 1
        } else {
            minutes
        }
        _state.value = _state.value.copy(
            recordMessage = when (val result = downloads.scheduleRecording(current, channel, length.coerceIn(1, 600), title)) {
                EnqueueResult.Queued -> UiText(R.string.recording_started)
                EnqueueResult.AlreadyThere -> UiText(R.string.recording_already)
                is EnqueueResult.NoRoom -> UiText(R.string.download_no_room)
                is EnqueueResult.OverLimit -> UiText(R.string.download_over_limit, result.limitGb)
            }
        )
    }

    fun stopRecording() {
        val item = _state.value.recording ?: return
        downloads.pause(item.id)
    }

    fun clearRecordMessage() {
        _state.value = _state.value.copy(recordMessage = null)
    }

    private var recordingJob: Job? = null

    private fun watchRecording(playable: Playable) {
        recordingJob?.cancel()
        if (!playable.isLive || playable.sourceId.isBlank()) {
            _state.value = _state.value.copy(recording = null)
            return
        }
        recordingJob = viewModelScope.launch {
            downloads.downloads.collect { all ->
                _state.value = _state.value.copy(recording = downloads.activeRecording(all, playable.sourceId, playable.itemId))
            }
        }
    }

    fun selectTrack(option: TrackOption) {
        val exo = player ?: return
        val group = exo.currentTracks.groups.getOrNull(option.groupIndex) ?: return
        val identity = trackIdentity(group.getTrackFormat(option.trackIndex))
        if (group.type == C.TRACK_TYPE_AUDIO) rememberSeriesTracks(audio = identity)
        if (group.type == C.TRACK_TYPE_TEXT) rememberSeriesTracks(subtitle = identity, subtitlesOff = false)
        val isSubtitle = group.type == C.TRACK_TYPE_TEXT
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            // Picking a subtitle has to lift the type-wide block as well, or the
            // override is set on a track type that stays switched off.
            .apply { if (isSubtitle) setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false) }
            .setOverrideForType(TrackSelectionOverride(group.mediaTrackGroup, option.trackIndex))
            .build()
        if (isSubtitle) rememberSubtitles(true)
    }

    fun disableSubtitles() {
        val exo = player ?: return
        exo.trackSelectionParameters = exo.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true)
            .build()
        rememberSubtitles(false)
        rememberSeriesTracks(subtitlesOff = true)
    }

    /** Subtitles are off until asked for, and the answer outlives the channel. */
    private fun rememberSubtitles(enabled: Boolean) = viewModelScope.launch {
        prefs.setSubtitlesEnabled(enabled)
    }

    fun toggleStats() {
        statsOn = !statsOn
        if (!statsOn) _state.value = _state.value.copy(stats = null)
    }

    val statsVisible: Boolean get() = statsOn

    private fun readStats(exo: ExoPlayer): PlaybackStats {
        val video = exo.videoFormat
        val audio = exo.audioFormat
        val counters = exo.videoDecoderCounters
        // The container's own figure when the stream declares one, and the
        // player's running estimate when it does not, which is the usual case
        // for a raw transport stream.
        val declared = video?.bitrate?.takeIf { it > 0 }
            ?: video?.averageBitrate?.takeIf { it > 0 }
        val bitrate = declared?.toLong() ?: playerFactory.networkBitrate()
        return PlaybackStats(
            resolution = video?.let { "${it.width}×${it.height}" }.orEmpty(),
            videoCodec = video?.sampleMimeType?.substringAfter('/').orEmpty(),
            bitrateKbps = (bitrate / 1000).toInt(),
            measuredBitrate = declared == null,
            frameRate = video?.frameRate ?: 0f,
            audioCodec = audio?.sampleMimeType?.substringAfter('/').orEmpty(),
            audioChannels = audio?.channelCount ?: 0,
            bufferedMs = exo.totalBufferedDuration,
            droppedFrames = counters?.droppedBufferCount ?: 0
        )
    }

    fun togglePlayPause() {
        val exo = player ?: return
        if (exo.isPlaying) exo.pause() else exo.play()
    }

    fun searchCastDevices() {
        if (_state.value.castSearching) return
        viewModelScope.launch {
            _state.value = _state.value.copy(castSearching = true)
            val peers = async { if (discovery.kanalEnabled()) link.discover() else emptyList() }
            val found = discovery.discover()
            _state.value = _state.value.copy(
                castDevices = found,
                castPeers = peers.await(),
                castSearching = false
            )
        }
    }

    /** Adds a device typed in by hand, for televisions discovery misses. */
    fun addCastDevice(address: String) {
        viewModelScope.launch {
            _state.value = _state.value.copy(castSearching = true, castError = null, castHint = null)
            // Another Kanal answers on its own port; a television on UPnP's.
            link.probe(address)?.takeIf { discovery.kanalEnabled() }?.let { peer ->
                prefs.rememberLinkAddress(address.trim())
                _state.value = _state.value.copy(
                    castSearching = false,
                    castPeers = (_state.value.castPeers + peer).distinctBy { it.id }
                )
                return@launch
            }
            val found = discovery.describeManual(address)
            _state.value = if (found.isEmpty()) {
                _state.value.copy(
                    castSearching = false,
                    castError = address.trim(),
                    castHint = UiText(R.string.cast_no_answer_at_address)
                )
            } else {
                _state.value.copy(
                    castSearching = false,
                    castDevices = (_state.value.castDevices + found).distinctBy { it.id }
                )
            }
        }
    }

    /**
     * Hands the stream to [device].
     *
     * Local playback is stopped *first*, and that order matters. Most IPTV
     * accounts allow very few simultaneous connections — often exactly one — and
     * the television fetches the stream itself. Asking it to play something this
     * app is still holding gets the second client refused by the provider, which
     * the renderer reports back as "716 Resource not found": an error that points
     * at the URL and hides the real cause. Pausing is not enough either, since a
     * paused player keeps its connection open.
     */
    /** After Directo failed: the same thing, to the same television, through this phone. */
    fun castViaPhone() {
        failedCastDevice?.let { castTo(it, CastRouteMode.RELAY) }
    }

    fun castTo(device: CastDevice, route: CastRouteMode? = null) {
        val playable = _state.value.playable ?: return
        val url = candidates.getOrNull(candidateIndex) ?: playable.url
        viewModelScope.launch {
            val resumeFrom = player?.currentPosition ?: 0L
            player?.stop()
            // Providers do not always free the slot the instant the socket goes.
            delay(SLOT_RELEASE_MS)

            _state.value = _state.value.copy(castCanTryRelay = false)
            cast.send(device, CastRequest.from(playable, url).copy(route = route))
                .onSuccess { outcome ->
                    castDevice = device
                    lastCastDevice = device
                    _state.value = _state.value.copy(
                        castingTo = device.name,
                        castViaPhone = outcome.viaPhone,
                        castError = null,
                        castHint = null
                    )
                }
                .onFailure { failure ->
                    logger.w("Cast", "No se pudo enviar a ${device.name}", failure)
                    resumeLocally(resumeFrom)
                    // Shown verbatim on purpose: "no se pudo enviar" is useless
                    // when the renderer already said exactly what it objects to.
                    val detail = failure.message ?: failure.javaClass.simpleName
                    failedCastDevice = device
                    _state.value = _state.value.copy(
                        castError = detail,
                        castHint = CastHints.of(failure),
                        castCanTryRelay = failure is DirectRefused
                    )
                }
        }
    }

    /**
     * Hands what is playing to another Kanal, which opens it in its own
     * player. Local playback stops first for the same reason as with a
     * television: the account may only allow one connection, and the other
     * device is about to ask for it.
     */
    fun castToPeer(peer: KanalPeer) {
        val playable = _state.value.playable ?: return
        viewModelScope.launch {
            val position = player?.currentPosition ?: 0L
            val command = link.commandFor(playable, source?.takeIf { it.id == playable.sourceId }, position)
            if (command.urls.isEmpty()) {
                _state.value = _state.value.copy(castError = "", castHint = UiText(R.string.link_send_local_only))
                return@launch
            }
            player?.stop()
            delay(SLOT_RELEASE_MS)
            link.play(peer, command)
                .onSuccess {
                    castPeer = peer
                    _state.value = _state.value.copy(
                        castingTo = peer.name,
                        castViaPhone = false,
                        castError = null,
                        castHint = null
                    )
                }
                .onFailure { failure ->
                    resumeLocally(position)
                    _state.value = _state.value.copy(
                        castError = failure.message ?: failure.javaClass.simpleName,
                        castHint = UiText(R.string.link_send_failed, peer.name),
                        castCanTryRelay = false
                    )
                }
        }
    }

    /** Stops the other device and takes the stream back here. */
    /** True while the app is the little floating window. */
    val inPip: StateFlow<Boolean> = pip.active

    /** Asks the activity to shrink into a floating window. */
    fun enterPip() = pip.request()

    /**
     * Leaves the picture playing in a corner of the app once this screen closes.
     *
     * @return false when there is nothing here to leave there: no picture yet,
     *   or the stream is on another device.
     */
    fun minimize(): Boolean {
        val exo = player ?: return false
        if (_state.value.playable == null || _state.value.castingTo != null) return false
        if (exo.playbackState == Player.STATE_IDLE) return false
        minimizing = true
        return true
    }

    // --- Sleep timer ---------------------------------------------------------
    //
    // The same singleton the settings screen arms, so the two cannot disagree
    // about whether a countdown is running. Offered here as well because the
    // moment somebody decides to fall asleep to something is the moment they
    // are already watching it, and leaving the film to find a setting is
    // precisely what they do not want to do.

    /** Milliseconds left on the countdown, or null when none is armed. */
    val sleepRemainingMs: StateFlow<Long?> = sleepTimer.remainingMs

    fun startSleep(minutes: Int) = sleepTimer.start(minutes)

    fun cancelSleep() = sleepTimer.cancel()

    fun stopCast() {
        castPeer?.let { peer ->
            castPeer = null
            viewModelScope.launch {
                // A film comes back at the point the other device had reached.
                val there = link.stop(peer).getOrNull()?.positionMs ?: 0L
                val resumeFrom = if (there > 0) there else _state.value.positionMs
                _state.value = _state.value.copy(castingTo = null, castViaPhone = false)
                delay(SLOT_RELEASE_MS)
                resumeLocally(resumeFrom)
            }
            return
        }
        val device = castDevice ?: _state.value.castDevices.firstOrNull { it.name == _state.value.castingTo }
        castDevice = null
        val resumeFrom = _state.value.positionMs
        viewModelScope.launch {
            device?.let { cast.stop(it) }
            _state.value = _state.value.copy(castingTo = null, castViaPhone = false)
            delay(SLOT_RELEASE_MS)
            resumeLocally(resumeFrom)
        }
    }

    /** Restarts playback here after the connection was handed over or given up. */
    private fun resumeLocally(positionMs: Long) {
        val exo = player ?: return
        exo.prepare()
        if (positionMs > 0 && _state.value.playable?.isLive == false) exo.seekTo(positionMs)
        exo.playWhenReady = true
    }

    /**
     * Lets go of the stream when the screen goes off.
     *
     * Leaving it paused is what produced the report this comes from: the
     * television was switched off mid-channel and, a day later, came back to
     * the moment it stopped — audio from the previous evening over a picture
     * that never arrived, because the connection behind it had been dead for
     * hours. A live stream cannot be paused; it can only be abandoned and asked
     * for again.
     *
     * It also gives the provider its connection back. An account with a single
     * slot spends the night unable to use it otherwise.
     */
    fun onStandby() {
        if (standing) return
        // Leaving for the corner of the app also stops this screen's lifecycle,
        // but the picture is going on, not off.
        if (minimizing) return
        val playable = _state.value.playable ?: return
        val exo = player ?: return
        standing = true
        recordProgress()
        standbyPositionMs = if (playable.isLive) 0L else exo.currentPosition.coerceAtLeast(0)
        reconnectJob?.cancel()
        exo.stop()
        exo.clearMediaItems()
    }

    /** Asks for the stream again: live comes back as *now*, a film where it was. */
    fun onReturn() {
        if (!standing) return
        standing = false
        val exo = player ?: return
        val playable = _state.value.playable ?: return
        val url = candidates.getOrNull(candidateIndex) ?: playable.url

        reconnects = 0
        // switching clears the held frame, so the last thing seen before the
        // screen went dark is not left sitting there while this loads.
        _state.value = _state.value.copy(
            error = null,
            errorDetail = null,
            buffering = true,
            switching = true,
            reconnectAttempt = 0
        )
        startedAt = System.currentTimeMillis()
        exo.setMediaItem(playerFactory.mediaItem(url, playable.title))
        exo.prepare()
        if (!playable.isLive && standbyPositionMs > 0) exo.seekTo(standbyPositionMs)
        exo.playWhenReady = true
    }

    /** Absolute seek, used by the progress bar. */
    fun seekTo(positionMs: Long) {
        val exo = player ?: return
        if (_state.value.playable?.isLive == true) return
        val duration = exo.duration.takeIf { it > 0 } ?: Long.MAX_VALUE
        exo.seekTo(positionMs.coerceIn(0L, duration))
        _state.value = _state.value.copy(positionMs = exo.currentPosition.coerceAtLeast(0))
        recordProgress()
    }

    fun seekBy(deltaMs: Long) {
        val exo = player ?: return
        if (_state.value.playable?.isLive == true) return
        exo.seekTo((exo.currentPosition + deltaMs).coerceAtLeast(0))
    }

    /**
     * Moves the browsed position by [delta] without touching what is playing.
     *
     * The index advances at once and the details are filled in when the read
     * lands, so holding the arrow down runs along the list at the speed of the
     * remote rather than the speed of the database.
     *
     * @return false when there is nothing to walk through.
     */
    fun browse(delta: Int): Boolean {
        val from = browseIndex ?: _state.value.channelIndex
        if (from < 0) return false
        return browseTo((from + delta).mod(channelIds.size.coerceAtLeast(1)))
    }

    /** Walks straight to [target], for a tap on the strip or for opening it. */
    fun browseTo(target: Int): Boolean {
        val current = source ?: return false
        if (target !in channelIds.indices) return false
        browseIndex = target
        loadStripWindow(target)
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            val channel = content.channel(current.id, channelIds[target]) ?: return@launch
            val nowNext = channel.epgChannelId
                .takeIf { it.isNotBlank() }
                ?.let { epg.nowNext(current.id, it) }
            _state.value = _state.value.copy(
                browse = BrowseInfo(
                    index = target,
                    title = channel.name,
                    subtitle = channel.categoryName,
                    logo = channel.logo,
                    now = nowNext?.now,
                    next = nowNext?.next
                )
            )
        }
        return true
    }

    /**
     * Fills in the tiles around [center] that are not loaded yet.
     *
     * A window rather than the whole list: the strip only ever shows a handful,
     * and a large playlist would cost megabytes to hold in full for them.
     */
    private fun loadStripWindow(center: Int) {
        val current = source ?: return
        if (channelIds.isEmpty()) return
        val from = (center - STRIP_WINDOW).coerceAtLeast(0)
        val to = (center + STRIP_WINDOW).coerceAtMost(channelIds.lastIndex)
        val missing = (from..to).map { channelIds[it] }.filterNot { stripRows.containsKey(it) }
        if (missing.isEmpty()) return
        viewModelScope.launch {
            content.channelsByIds(current.id, missing).forEach { stripRows[it.streamId] = it }
            _state.value = _state.value.copy(stripChannels = stripRows.toMap())
        }
    }

    /** Opens the strip on whatever is playing, so it starts where the eye is. */
    fun openStrip() {
        val index = _state.value.channelIndex
        if (index >= 0) browseTo(index) else loadStripWindow(0)
    }

    /**
     * Queues whatever follows the episode that just ended.
     *
     * With a few seconds of grace and a way out: rolling straight into the next
     * one is what somebody watching a series wants, and is also the last thing
     * somebody who has just finished for the night wants.
     */
    private fun offerNextEpisode() {
        val playable = _state.value.playable ?: return
        if (playable.kind != ContentKind.SERIES) return
        val current = source ?: return

        nextUpJob?.cancel()
        nextUpJob = viewModelScope.launch {
            val episode = content.episode(current.id, playable.itemId) ?: return@launch
            val next = content.episodeAfter(episode) ?: return@launch
            val label = next.title.ifBlank { "T${next.season}E${next.number}" }
            for (left in NEXT_UP_SECONDS downTo 1) {
                _state.value = _state.value.copy(nextUp = NextUp(next.episodeId, label, left))
                delay(1_000)
            }
            startEpisode(next.episodeId)
        }
    }

    fun playNextNow() {
        val queued = _state.value.nextUp ?: return
        nextUpJob?.cancel()
        nextUpJob = viewModelScope.launch { startEpisode(queued.episodeId) }
    }

    fun cancelNextUp() {
        nextUpJob?.cancel()
        _state.value = _state.value.copy(nextUp = null)
    }

    private suspend fun startEpisode(episodeId: String) {
        val current = source ?: return
        val episode = content.episode(current.id, episodeId) ?: return
        val series = content.seriesById(current.id, episode.seriesId)
        val playable = playback.forEpisode(current, episode, series?.name.orEmpty())
        // Kept in step with load(), or coming back to this screen would decide
        // nothing had changed and leave the previous episode on.
        loadedKey = "SERIES/$episodeId/0"
        _state.value = _state.value.copy(nextUp = null, error = null, buffering = true)
        start(playable)
    }

    /** Gives up on the browsed channel and goes back to reporting the current one. */
    fun cancelBrowse() {
        if (browseIndex == null && _state.value.browse == null) return
        browseIndex = null
        browseJob?.cancel()
        _state.value = _state.value.copy(browse = null)
    }

    /**
     * Tunes to whatever was being browsed.
     *
     * @return false when nothing was being browsed, so the caller can treat the
     *   press as the plain "show me what is on" it then is.
     */
    fun playBrowsed(): Boolean {
        val target = browseIndex ?: return false
        val current = source ?: return false
        cancelBrowse()
        if (target == _state.value.channelIndex) return false

        viewModelScope.launch {
            val channel = content.channel(current.id, channelIds[target]) ?: return@launch
            val playable = playback.forChannel(current, channel)
            _state.value = _state.value.copy(channelIndex = target, error = null, buffering = true)
            start(playable)
        }
        return true
    }

    fun retry() {
        val exo = player ?: return
        reconnects = 0
        _state.value = _state.value.copy(
            error = null,
            errorDetail = null,
            errorAccount = null,
            buffering = true,
            reconnectAttempt = 0
        )
        // Start the candidate walk over: the channel may simply have been down.
        candidateIndex = 0
        candidates.firstOrNull()?.let { url ->
            exo.setMediaItem(playerFactory.mediaItem(url, _state.value.playable?.title.orEmpty()))
        }
        exo.prepare()
        exo.playWhenReady = true
    }

    /**
     * Asks for what is playing again from scratch, on the url that was working.
     *
     * The stop is the point, not a formality: it resets the renderers, which
     * releases the video decoder. A frozen picture over running audio is very
     * often the decoder having wedged, and only a new one gets it moving — a
     * new connection feeding the same decoder would freeze the same way.
     */
    fun reload() {
        val exo = player ?: return
        val playable = _state.value.playable ?: return
        if (standing) return
        val url = candidates.getOrNull(candidateIndex) ?: playable.url
        val positionMs = if (playable.isLive) 0L else exo.currentPosition.coerceAtLeast(0)
        logger.i("Player", "Recargando '${playable.title}'")

        reconnectJob?.cancel()
        reconnects = 0
        // A fresh request, so it is judged like one: a refusal now is not a
        // dropout, and a panel still tearing the channel down gets its wait.
        everPlayed = false
        notReadyWaits = 0
        lastRenderedFrames = -1
        _state.value = _state.value.copy(
            error = null,
            errorDetail = null,
            errorAccount = null,
            buffering = true,
            switching = true,
            reconnectAttempt = 0
        )
        startedAt = System.currentTimeMillis()
        exo.stop()
        exo.clearMediaItems()
        exo.setMediaItem(playerFactory.mediaItem(url, playable.title))
        exo.prepare()
        if (positionMs > 0) exo.seekTo(positionMs)
        exo.playWhenReady = true
    }

    /**
     * Notices the picture stopping while the sound carries on, and reloads.
     *
     * ExoPlayer raises no error for it: audio drives the clock, so playback is
     * "fine" as far as it can tell. What gives it away is the video decoder's
     * output counter standing still while the clock runs. The log line keeps
     * the counters, because they are what tells the possible causes apart:
     * frames still arriving but all dropped means they are late (a decoder too
     * slow for the stream, or timestamps that jumped backwards); nothing at all
     * means the decoder wedged, the video stopped coming, or its timestamps
     * jumped ahead of the sound.
     */
    private fun watchForFrozenPicture(exo: ExoPlayer) {
        val counters = exo.videoDecoderCounters
        val now = android.os.SystemClock.elapsedRealtime()
        // Only once a frame has been seen: before that a slow start is not a
        // freeze, and an audio-only channel has no decoder to watch.
        if (counters == null || exo.videoFormat == null || !everPlayed || standing ||
            !exo.isPlaying || _state.value.switching
        ) {
            lastFrameAt = now
            return
        }
        counters.ensureUpdated()
        val rendered = counters.renderedOutputBufferCount
        if (rendered != lastRenderedFrames) {
            lastRenderedFrames = rendered
            lastDroppedFrames = counters.droppedBufferCount
            lastFrameAt = now
            return
        }
        val frozenMs = now - lastFrameAt
        if (frozenMs < FROZEN_PICTURE_MS) return

        val video = exo.videoFormat
        val dropped = counters.droppedBufferCount - lastDroppedFrames
        val detail = "${video?.width}×${video?.height} ${video?.sampleMimeType}, " +
            "perdidos +$dropped, saltados ${counters.skippedOutputBufferCount}, " +
            "búfer ${exo.totalBufferedDuration} ms"
        if (frozenReloads >= MAX_FROZEN_RELOADS) {
            // Logged once and then left alone: a channel that keeps doing it
            // would otherwise reconnect forever, and the user can still reload.
            if (frozenReloads == MAX_FROZEN_RELOADS) {
                frozenReloads++
                logger.w("Player", "Imagen congelada otra vez ($detail); no se recarga más sola")
            }
            lastFrameAt = now
            return
        }
        frozenReloads++
        logger.w(
            "Player",
            "Imagen congelada ${frozenMs / 1000} s con el audio en marcha ($detail); " +
                "recargando ($frozenReloads/$MAX_FROZEN_RELOADS)"
        )
        reload()
    }

    private fun recordProgress() {
        val playable = _state.value.playable ?: return
        // Sent from another device and not from a source here: nothing to file it under.
        if (playable.sourceId.isBlank()) return
        val exo = player ?: return
        val position = exo.currentPosition
        val duration = exo.duration.takeIf { it > 0 } ?: 0L
        viewModelScope.launch { playback.record(playable, position, duration) }
    }

    private fun friendlyError(error: PlaybackException): UiText = when (error.errorCode) {
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED,
        PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT ->
            UiText(R.string.error_no_connection)

        PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS ->
            UiText(R.string.error_rejected)

        PlaybackException.ERROR_CODE_IO_FILE_NOT_FOUND ->
            UiText(R.string.error_gone)

        PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_UNSUPPORTED,
        PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED ->
            UiText(R.string.error_container)

        PlaybackException.ERROR_CODE_DECODING_FAILED,
        PlaybackException.ERROR_CODE_DECODER_INIT_FAILED ->
            UiText(R.string.error_decode)

        else -> UiText(R.string.error_generic, error.errorCodeName)
    }

    override fun onCleared() {
        inbox.reportNowPlaying(null)
        pip.clearVideo()
        recordProgress()
        reconnectJob?.cancel()
        ticker?.cancel()
        val exo = player
        val playable = _state.value.playable
        // A live channel is handed to the preview instead of being torn down;
        // anything else has nowhere to go and is released.
        val keep = keepChannelOnExit && !inbox.stoppedRecently()
        if (exo != null && playable != null && minimizing) {
            exo.removeListener(listener)
            // Zapping moves away from the route the screen was opened with, so
            // the way back is built from what is playing now. Something sent
            // from another device has no catalogue entry and keeps its own route.
            // Only live zaps, and an episode's item id is not its route's.
            val sameItem = playable.sourceId.isBlank() || !playable.isLive || playable.itemId == loadedItemId
            mini.show(
                exo,
                playable,
                kind = if (sameItem) loadedKind else "LIVE",
                itemId = if (sameItem) loadedItemId else playable.itemId,
                startMillis = if (sameItem) loadedStart else 0L,
                streamKey = streamKey,
                signature = signature
            )
        } else if (exo != null && playable?.isLive == true && keep) {
            handover.park(exo, streamKey, signature, listener)
        } else {
            exo?.release()
        }
        player = null
        super.onCleared()
    }

    private fun buildSignature(settings: Settings, userAgent: String): String =
        "${settings.bufferProfile.name}|${settings.resilientPlayback}|" +
            "${settings.subtitlesEnabled}|$userAgent"

}
