package com.mateof.kanal.data.repo

import com.mateof.kanal.data.db.ChannelEntity
import com.mateof.kanal.data.db.EpgEntity
import com.mateof.kanal.data.db.EpisodeEntity
import com.mateof.kanal.data.db.MovieEntity
import com.mateof.kanal.data.download.DownloadLibrary
import com.mateof.kanal.data.download.DownloadRepository
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.model.HistoryItem
import com.mateof.kanal.data.model.Source
import com.mateof.kanal.data.model.SourceType
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.prefs.DEFAULT_USER_AGENT
import com.mateof.kanal.data.prefs.StreamFormat
import com.mateof.kanal.data.xtream.XtreamUrls
import kotlinx.coroutines.flow.first
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import javax.inject.Inject
import javax.inject.Singleton

/** Everything the player screen needs to start, in one object. */
data class Playable(
    val kind: ContentKind,
    val sourceId: String,
    val itemId: String,
    val title: String,
    val subtitle: String,
    val logo: String,
    val url: String,
    val userAgent: String,
    val isLive: Boolean,
    val seriesId: String = "",
    val startPositionMs: Long = 0L,
    /** Xtream channel id used to look the guide up while playing. */
    val epgChannelId: String = "",
    /**
     * Other urls for the same content, tried in order when the first one fails
     * to parse. Panels are not consistent: within one account some channels
     * only answer in MPEG-TS, others only in HLS, and a few still use the old
     * prefix-less path.
     */
    val fallbackUrls: List<String> = emptyList(),
    /**
     * Names each url in [url] followed by [fallbackUrls], so the one that ends
     * up working can be remembered without storing an address that carries
     * credentials and changes with them.
     */
    val candidateIds: List<String> = emptyList()
)

/** Identifies a way of asking for a live channel, for [Playable.candidateIds]. */
private fun candidateId(format: StreamFormat): String = format.extension

private const val LEGACY_CANDIDATE = "legacy"

@Singleton
class PlaybackRepository @Inject constructor(
    private val prefs: AppPreferences,
    private val library: DownloadLibrary,
    private val downloads: DownloadRepository
) {
    suspend fun forChannel(source: Source, channel: ChannelEntity): Playable {
        val settings = prefs.settings.first()
        val url: String
        val fallbacks: List<String>
        var ids: List<String> = emptyList()
        when (source.type) {
            SourceType.M3U -> {
                url = channel.url
                fallbacks = emptyList()
            }

            SourceType.XTREAM -> {
                val preferred = settings.streamFormat
                val other = if (preferred == StreamFormat.TS) StreamFormat.HLS else StreamFormat.TS
                var ordered = listOf(
                    candidateId(preferred) to XtreamUrls.live(source, channel.streamId, preferred.extension),
                    candidateId(other) to XtreamUrls.live(source, channel.streamId, other.extension),
                    LEGACY_CANDIDATE to XtreamUrls.legacyLive(source, channel.streamId)
                )

                // Panels answer one channel in MPEG-TS and the next only in HLS,
                // and the wrong guess is not free: the failure takes a couple of
                // seconds to arrive before the next url is even tried, on every
                // single opening. So whichever produced a picture last time goes
                // first, and a channel never seen before follows whatever the
                // rest of this source has been answering to.
                val choices = prefs.streamChoices.first()
                val remembered = choices[choiceKey(source.id, channel.streamId)]
                    ?: mostCommonChoice(choices, source.id)
                if (remembered != null) {
                    ordered = ordered.sortedBy { if (it.first == remembered) 0 else 1 }
                }

                url = ordered.first().second
                fallbacks = ordered.drop(1).map { it.second }
                ids = ordered.map { it.first }
            }
        }
        return Playable(
            kind = ContentKind.LIVE,
            sourceId = source.id,
            itemId = channel.streamId,
            title = channel.name,
            subtitle = channel.categoryName,
            logo = channel.logo,
            url = url,
            userAgent = userAgentFor(source),
            isLive = true,
            epgChannelId = channel.epgChannelId,
            fallbackUrls = fallbacks,
            candidateIds = ids
        )
    }

    /** Notes that [index] of the candidates is the one that produced a picture. */
    suspend fun rememberWorkingCandidate(playable: Playable, index: Int) =
        rememberCandidate(playable, index)

    /**
     * Notes the one about to be tried after another was refused.
     *
     * Learning only from success is not enough: a panel that never answers the
     * preferred format leaves nothing remembered, so every channel opens by
     * failing the same way first — and against a server that tears a channel
     * down the moment its last viewer leaves, that wasted attempt is what stops
     * the good one from working.
     */
    suspend fun rememberCandidateToTry(playable: Playable, index: Int) =
        rememberCandidate(playable, index)

    private suspend fun rememberCandidate(playable: Playable, index: Int) {
        if (!playable.isLive) return
        val id = playable.candidateIds.getOrNull(index) ?: return
        prefs.rememberStreamChoice(choiceKey(playable.sourceId, playable.itemId), id)
    }

    private fun choiceKey(sourceId: String, itemId: String) = "$sourceId:$itemId"

    /** What the rest of this source has been answering to, for a new channel. */
    private fun mostCommonChoice(choices: Map<String, String>, sourceId: String): String? {
        val prefix = "$sourceId:"
        return choices.entries
            .filter { it.key.startsWith(prefix) }
            .groupingBy { it.value }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key
    }

    /**
     * The provider's own address for a film, with no regard for whether it is
     * already on the device. The downloader needs exactly this: asking for the
     * playable url would hand it back the copy it is about to write.
     */
    fun remoteMovieUrl(source: Source, movie: MovieEntity): String = when (source.type) {
        SourceType.M3U -> movie.url
        SourceType.XTREAM -> XtreamUrls.movie(source, movie.streamId, movie.containerExtension)
    }

    fun remoteEpisodeUrl(source: Source, episode: EpisodeEntity): String = when (source.type) {
        SourceType.M3U -> episode.url
        SourceType.XTREAM -> XtreamUrls.episode(source, episode.episodeId, episode.containerExtension)
    }

    fun remoteLiveUrl(source: Source, channel: ChannelEntity): String = when (source.type) {
        SourceType.M3U -> channel.url
        SourceType.XTREAM -> XtreamUrls.live(source, channel.streamId, StreamFormat.TS.extension)
    }

    suspend fun forMovie(source: Source, movie: MovieEntity): Playable {
        val remote = remoteMovieUrl(source, movie)
        // A downloaded copy wins, with the provider kept as the fallback the
        // player already knows how to try: a file the user deleted from their
        // Downloads behind our back then costs a stumble, not an error.
        val local = library.localUri(ContentKind.MOVIE, source.id, movie.streamId)
        val url = local ?: remote
        return Playable(
            kind = ContentKind.MOVIE,
            sourceId = source.id,
            itemId = movie.streamId,
            title = movie.name,
            subtitle = movie.categoryName,
            logo = movie.cover,
            url = url,
            userAgent = userAgentFor(source),
            isLive = false,
            startPositionMs = prefs.resumePositionOf("${ContentKind.MOVIE.name}:${source.id}:${movie.streamId}"),
            fallbackUrls = if (local != null) listOf(remote) else emptyList()
        )
    }

    suspend fun forEpisode(source: Source, episode: EpisodeEntity, seriesName: String): Playable {
        val remote = remoteEpisodeUrl(source, episode)
        val local = library.localUri(ContentKind.SERIES, source.id, episode.episodeId)
        val url = local ?: remote
        return Playable(
            kind = ContentKind.SERIES,
            sourceId = source.id,
            itemId = episode.episodeId,
            title = "${episode.season}x${episode.number.toString().padStart(2, '0')} · ${episode.title}",
            subtitle = seriesName,
            logo = episode.cover,
            url = url,
            userAgent = userAgentFor(source),
            isLive = false,
            seriesId = episode.seriesId,
            startPositionMs = prefs.resumePositionOf("${ContentKind.SERIES.name}:${source.id}:${episode.episodeId}"),
            fallbackUrls = if (local != null) listOf(remote) else emptyList()
        )
    }

    /**
     * Catch-up playback of an already-aired programme. Only Xtream panels with
     * `tv_archive` expose it, and the timestamp must be UTC.
     */
    suspend fun forCatchup(source: Source, channel: ChannelEntity, programme: EpgEntity): Playable? {
        if (source.type != SourceType.XTREAM || channel.archiveDays <= 0) return null
        val settings = prefs.settings.first()
        val minutes = ((programme.stop - programme.start) / 60_000L).toInt().coerceAtLeast(1)
        val start = TIMESHIFT_FORMAT.get()!!.format(Date(programme.start))
        return Playable(
            kind = ContentKind.LIVE,
            sourceId = source.id,
            itemId = "${channel.streamId}@${programme.start}",
            title = programme.title,
            subtitle = "${channel.name} · Repetición",
            logo = channel.logo,
            url = XtreamUrls.timeshift(
                source, channel.streamId, minutes, start, settings.streamFormat.extension
            ),
            userAgent = userAgentFor(source),
            isLive = false,
            epgChannelId = channel.epgChannelId
        )
    }

    suspend fun record(playable: Playable, positionMs: Long, durationMs: Long) {
        // Live has no meaningful position, but it still belongs in "recientes".
        prefs.recordPlayback(
            HistoryItem(
                sourceId = playable.sourceId,
                kind = playable.kind,
                itemId = playable.itemId,
                name = playable.title,
                logo = playable.logo,
                seriesId = playable.seriesId,
                positionMs = if (playable.isLive) 0L else positionMs,
                durationMs = if (playable.isLive) 0L else durationMs,
                playedAt = System.currentTimeMillis()
            )
        )
        // Watched to the end: the setting decides whether the copy goes.
        if (!playable.isLive && durationMs > 0 && positionMs > durationMs * 0.95) {
            downloads.onWatched(playable.kind, playable.sourceId, playable.itemId)
        }
    }

    private suspend fun userAgentFor(source: Source): String =
        source.userAgent.ifBlank { prefs.settings.first().userAgent }.ifBlank { DEFAULT_USER_AGENT }

    private companion object {
        val TIMESHIFT_FORMAT: ThreadLocal<SimpleDateFormat> = object : ThreadLocal<SimpleDateFormat>() {
            override fun initialValue() = SimpleDateFormat("yyyy-MM-dd:HH-mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
        }
    }
}
