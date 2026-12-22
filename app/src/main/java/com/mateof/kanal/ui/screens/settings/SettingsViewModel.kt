package com.mateof.kanal.ui.screens.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mateof.kanal.R
import com.mateof.kanal.core.AppLanguage
import com.mateof.kanal.core.Plural
import com.mateof.kanal.core.SleepTimer
import com.mateof.kanal.core.UiText
import com.mateof.kanal.core.log.FileLogger
import com.mateof.kanal.data.db.KanalDatabase
import com.mateof.kanal.data.model.Source
import com.mateof.kanal.data.prefs.AppTheme
import com.mateof.kanal.data.prefs.SubtitleLook
import com.mateof.kanal.data.prefs.SubtitleSize
import com.mateof.kanal.data.repo.ContentRepository
import com.mateof.kanal.data.repo.AccountRepository
import com.mateof.kanal.data.repo.AccountStatus
import com.mateof.kanal.data.db.CategoryEntity
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.prefs.ChannelSort
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.prefs.BufferProfile
import com.mateof.kanal.data.prefs.Settings
import com.mateof.kanal.data.prefs.StreamFormat
import com.mateof.kanal.data.prefs.CastRouteMode
import com.mateof.kanal.data.repo.SyncRepository
import com.mateof.kanal.data.repo.SyncState
import com.mateof.kanal.data.model.Profile
import com.mateof.kanal.data.prefs.PosterSize
import com.mateof.kanal.data.tmdb.TmdbRepository
import com.mateof.kanal.launcher.HomeChannels
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val sync: SyncRepository,
    private val db: KanalDatabase,
    private val logger: FileLogger,
    private val sleepTimer: SleepTimer,
    private val accounts: AccountRepository,
    private val content: ContentRepository,
    private val tmdb: TmdbRepository,
    private val homeChannels: HomeChannels
) : ViewModel() {

    val settings: StateFlow<Settings> =
        prefs.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    val sources: StateFlow<List<Source>> =
        prefs.sources.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeSourceId: StateFlow<String?> =
        prefs.activeSourceId.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val syncState: StateFlow<SyncState> = sync.state

    val sleepRemaining: StateFlow<Long?> = sleepTimer.remainingMs

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    // Named rather than written out: the screen turns it into words in whichever
    // language the interface settled on.
    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    fun setActive(id: String) = viewModelScope.launch { prefs.setActiveSource(id) }

    fun deleteSource(source: Source) = viewModelScope.launch {
        withContext(Dispatchers.IO) {
            db.channels().clear(source.id)
            db.movies().clear(source.id)
            db.series().clear(source.id)
            db.episodes().clear(source.id)
            db.epg().clear(source.id)
        }
        prefs.deleteSource(source.id)
        logger.i("Settings", "Fuente '${source.name}' eliminada")
        _message.value = UiText(R.string.msg_source_deleted, source.name)
    }

    fun syncNow(epgOnly: Boolean = false) = viewModelScope.launch {
        val source = prefs.activeSource.first() ?: return@launch
        _busy.value = true
        _message.value = null
        if (epgOnly) {
            val count = runCatching { sync.syncEpg(source) }.getOrElse { -1 }
            _message.value = if (count >= 0) {
                UiText(R.string.msg_guide_updated, listOf(Plural(R.plurals.count_programmes, count)))
            } else {
                UiText(R.string.msg_guide_failed)
            }
        } else {
            when (val result = sync.syncAll(source)) {
                is SyncState.Failed -> _message.value = result.message
                is SyncState.Done -> _message.value = with(result.summary) {
                    UiText(
                        R.string.msg_sync_done,
                        listOf(
                            Plural(R.plurals.count_channels, channels),
                            Plural(R.plurals.count_movies, movies),
                            Plural(R.plurals.count_series, series),
                            Plural(R.plurals.count_programmes, programmes)
                        )
                    )
                }

                else -> Unit
            }
        }
        _busy.value = false
    }

    fun clearCache() = viewModelScope.launch {
        _busy.value = true
        withContext(Dispatchers.IO) { db.clearAllTables() }
        prefs.forgetSyncTimes()
        prefs.forgetCatalogMarks()
        _busy.value = false
        syncNow().join()
        if (_message.value == null) _message.value = UiText(R.string.msg_cache_cleared)
    }

    fun clearHistory() = viewModelScope.launch {
        prefs.clearHistory()
        _message.value = UiText(R.string.msg_history_cleared)
    }

    fun setLanguage(value: AppLanguage) = viewModelScope.launch { prefs.setLanguage(value) }
    fun setStreamFormat(value: StreamFormat) = viewModelScope.launch { prefs.setStreamFormat(value) }
    fun setCastRouteMode(value: CastRouteMode) = viewModelScope.launch { prefs.setCastRouteMode(value) }
    fun setCastDlna(value: Boolean) = viewModelScope.launch { prefs.setCastDlna(value) }
    fun setCastWebOs(value: Boolean) = viewModelScope.launch { prefs.setCastWebOs(value) }
    fun setCastGoogle(value: Boolean) = viewModelScope.launch { prefs.setCastGoogle(value) }
    fun setCastKanal(value: Boolean) = viewModelScope.launch { prefs.setCastKanal(value) }

    /**
     * Blank means "any free port". Below 1024 needs root and above 65535 does
     * not exist, so those are left as they were rather than saved.
     */
    fun setCastRelayPort(text: String) = viewModelScope.launch {
        val port = text.trim().ifEmpty { "0" }.toIntOrNull() ?: return@launch
        if (port == 0 || port in 1024..65535) prefs.setCastRelayPort(port)
    }
    fun setBufferProfile(value: BufferProfile) = viewModelScope.launch { prefs.setBufferProfile(value) }
    fun setPreview(value: Boolean) = viewModelScope.launch { prefs.setPreviewEnabled(value) }
    fun setKeepLastChannel(value: Boolean) = viewModelScope.launch { prefs.setKeepLastChannel(value) }
    fun setResilient(value: Boolean) = viewModelScope.launch { prefs.setResilientPlayback(value) }
    fun setAutoUpdate(value: Boolean) = viewModelScope.launch { prefs.setAutoUpdate(value) }
    fun setHideAdult(value: Boolean) = viewModelScope.launch { prefs.setHideAdult(value) }
    fun setVerboseHttp(value: Boolean) = viewModelScope.launch { prefs.setVerboseHttpLog(value) }
    fun setUserAgent(value: String) = viewModelScope.launch { prefs.setUserAgent(value) }
    fun setEpgDays(value: Int) = viewModelScope.launch { prefs.setEpgDays(value.coerceIn(1, 14)) }
    fun setAutoSyncHours(value: Int) = viewModelScope.launch { prefs.setAutoSyncHours(value.coerceIn(0, 168)) }
    fun setStillWatching(value: Boolean) = viewModelScope.launch { prefs.setStillWatching(value) }

    fun setDownloadWifiOnly(value: Boolean) =
        viewModelScope.launch { prefs.setDownloadWifiOnly(value) }

    fun setDownloadDeleteWatched(value: Boolean) =
        viewModelScope.launch { prefs.setDownloadDeleteWatched(value) }

    fun setDownloadLimitGb(value: Int) = viewModelScope.launch { prefs.setDownloadLimitGb(value) }

    fun setSleepMinutes(value: Int) = viewModelScope.launch {
        prefs.setSleepTimerMinutes(value.coerceIn(SleepTimer.MIN_MINUTES, SleepTimer.MAX_MINUTES))
    }

    fun startSleepTimer() = viewModelScope.launch {
        sleepTimer.start(prefs.settings.first().sleepTimerMinutes)
    }

    fun cancelSleepTimer() = sleepTimer.cancel()

    /** What the panel last said about the account's connections. */
    val account: StateFlow<AccountStatus?> = accounts.status

    fun checkAccount() = viewModelScope.launch {
        val source = prefs.activeSource.first() ?: return@launch
        accounts.refresh(source)
    }

    /** Live categories of the active source, for switching them off. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val liveCategories: StateFlow<List<CategoryEntity>> = prefs.activeSource
        .flatMapLatest { source ->
            if (source == null) flowOf(emptyList())
            else content.categories(source.id, ContentKind.LIVE)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hiddenChannels: StateFlow<Set<String>> = prefs.hiddenChannels
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val hiddenCategories: StateFlow<Set<String>> = prefs.hiddenCategories
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptySet())

    val hasParentalPin: StateFlow<Boolean> = prefs.hasParentalPin
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    private val _pinPrompt = MutableStateFlow(false)

    /** True while the pin is being asked for before revealing adult content. */
    val pinPrompt: StateFlow<Boolean> = _pinPrompt.asStateFlow()

    fun setParentalPin(pin: String?) = viewModelScope.launch { prefs.setParentalPin(pin) }

    /**
     * Turning the adult filter *off* is the direction that needs the pin. Turning
     * it on is something anyone should be able to do.
     */
    fun requestHideAdult(hide: Boolean) = viewModelScope.launch {
        if (!hide && prefs.hasParentalPin.first()) {
            _pinPrompt.value = true
            return@launch
        }
        prefs.setHideAdult(hide)
    }

    fun submitPin(pin: String) = viewModelScope.launch {
        if (prefs.parentalPinAccepts(pin)) {
            _pinPrompt.value = false
            prefs.setHideAdult(false)
        }
    }

    fun dismissPin() {
        _pinPrompt.value = false
    }

    fun setChannelSort(value: ChannelSort) = viewModelScope.launch { prefs.setChannelSort(value) }

    fun toggleCategory(categoryId: String) = viewModelScope.launch {
        val source = prefs.activeSource.first() ?: return@launch
        prefs.toggleHiddenCategory(source.id, categoryId)
    }

    fun showEverything() = viewModelScope.launch { prefs.showEverything() }

    fun setSubtitleSize(value: SubtitleSize) = viewModelScope.launch { prefs.setSubtitleSize(value) }

    fun setSubtitleLook(value: SubtitleLook) = viewModelScope.launch { prefs.setSubtitleLook(value) }

    fun setTheme(value: AppTheme) = viewModelScope.launch { prefs.setTheme(value) }

    fun setPosterSize(value: PosterSize) = viewModelScope.launch { prefs.setPosterSize(value) }

    fun setReduceMotion(value: Boolean) = viewModelScope.launch { prefs.setReduceMotion(value) }

    val homeChannelsSupported: Boolean get() = homeChannels.supported

    fun setHomeChannels(value: Boolean) = viewModelScope.launch {
        prefs.setHomeChannels(value)
        homeChannels.refreshSoon()
    }

    fun saveTmdbKey(key: String) = viewModelScope.launch {
        val trimmed = key.trim()
        if (trimmed.isEmpty()) {
            prefs.setTmdbKey("")
            _message.value = UiText(R.string.settings_tmdb_removed)
            return@launch
        }
        _message.value = UiText(R.string.settings_tmdb_checking)
        val ok = tmdb.test(trimmed)
        if (ok) prefs.setTmdbKey(trimmed)
        _message.value = UiText(if (ok) R.string.settings_tmdb_ok else R.string.settings_tmdb_bad)
    }

    val profiles: StateFlow<List<Profile>> = prefs.profiles
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val activeProfileId: StateFlow<String?> = prefs.activeProfile.map { it.id }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val askProfileOnStart: StateFlow<Boolean> = prefs.askProfileOnStart
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun setAskProfileOnStart(value: Boolean) = viewModelScope.launch { prefs.setAskProfileOnStart(value) }

    fun addProfile(name: String, kids: Boolean) = viewModelScope.launch {
        val clean = name.trim()
        if (clean.isEmpty()) return@launch
        val count = prefs.profiles.first().size
        prefs.upsertProfile(Profile(id = java.util.UUID.randomUUID().toString(), name = clean, color = count, kids = kids))
        if (kids && !prefs.hasParentalPin.first()) _message.value = UiText(R.string.profile_kids_needs_pin)
    }

    fun saveProfile(profile: Profile) = viewModelScope.launch {
        prefs.upsertProfile(profile.copy(name = profile.name.trim()))
        if (profile.kids && !prefs.hasParentalPin.first()) _message.value = UiText(R.string.profile_kids_needs_pin)
    }

    fun deleteProfile(id: String) = viewModelScope.launch { prefs.deleteProfile(id) }

    fun useProfile(id: String) = viewModelScope.launch { prefs.setActiveProfile(id) }

    fun setFillMissingLogos(value: Boolean) = viewModelScope.launch {
        prefs.setFillMissingLogos(value)
    }
}
