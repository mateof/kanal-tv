package com.mateof.kanal.ui.screens.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mateof.kanal.R
import com.mateof.kanal.core.UiText
import com.mateof.kanal.core.asObject
import com.mateof.kanal.core.double
import com.mateof.kanal.core.firstImage
import com.mateof.kanal.core.firstStr
import com.mateof.kanal.core.int
import com.mateof.kanal.core.log.FileLogger
import com.mateof.kanal.data.download.DownloadItem
import com.mateof.kanal.data.download.DownloadRepository
import com.mateof.kanal.data.download.EnqueueResult
import com.mateof.kanal.data.download.downloadId
import com.mateof.kanal.data.db.EpisodeEntity
import com.mateof.kanal.data.db.MovieEntity
import com.mateof.kanal.data.db.SeriesEntity
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.model.Source
import com.mateof.kanal.data.model.SourceType
import com.mateof.kanal.data.model.favoriteKey
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.repo.ContentRepository
import com.mateof.kanal.data.repo.SyncRepository
import com.mateof.kanal.data.tmdb.TmdbExtras
import com.mateof.kanal.data.tmdb.TmdbRepository
import com.mateof.kanal.data.xtream.XtreamClient
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MovieDetailState(
    val movie: MovieEntity? = null,
    val plot: String = "",
    val cast: String = "",
    val director: String = "",
    val genre: String = "",
    val releaseDate: String = "",
    val durationSecs: Int = 0,
    val backdrop: String = "",
    val rating: Double = 0.0,
    val isFavorite: Boolean = false,
    val resumeMs: Long = 0L,
    val tmdb: TmdbExtras? = null,
    val loading: Boolean = true,
    val error: UiText? = null
)

@HiltViewModel
class MovieDetailViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val content: ContentRepository,
    private val xtream: XtreamClient,
    private val downloads: DownloadRepository,
    private val tmdb: TmdbRepository,
    private val logger: FileLogger
) : ViewModel() {

    private val _state = MutableStateFlow(MovieDetailState())
    val state: StateFlow<MovieDetailState> = _state.asStateFlow()

    private var loadedId = ""

    fun load(movieId: String) {
        if (loadedId == movieId) return
        loadedId = movieId
        viewModelScope.launch {
            val source = prefs.activeSource.first()
            if (source == null) {
                _state.value = MovieDetailState(loading = false, error = UiText(R.string.error_no_source))
                return@launch
            }
            val movie = content.movie(source.id, movieId)
            if (movie == null) {
                _state.value = MovieDetailState(loading = false, error = UiText(R.string.detail_movie_not_found))
                return@launch
            }
            val favorites = prefs.favorites.first()
            _state.value = MovieDetailState(
                movie = movie,
                genre = movie.categoryName,
                rating = movie.rating,
                isFavorite = favorites.contains(favoriteKey(ContentKind.MOVIE, source.id, movieId)),
                resumeMs = prefs.resumePositionOf("${ContentKind.MOVIE.name}:${source.id}:$movieId"),
                loading = false
            )
            // Followed rather than read once: this page stays underneath the
            // player, and coming back to it offered to carry on from where the
            // film was before it was watched.
            val key = "${ContentKind.MOVIE.name}:${source.id}:$movieId"
            launch {
                prefs.history
                    .map { items -> items.firstOrNull { it.key == key && !it.isFinished }?.positionMs ?: 0L }
                    .distinctUntilChanged()
                    .collect { position -> _state.value = _state.value.copy(resumeMs = position) }
            }

            if (source.type == SourceType.XTREAM) loadPanelInfo(source, movieId, movie)
            val extras = tmdb.lookup(ContentKind.MOVIE, source.id, movieId, movie.name) ?: return@launch
            val found = extras.details
            val current = _state.value
            _state.value = current.copy(
                tmdb = extras,
                plot = current.plot.ifBlank { found.overview },
                genre = if (current.genre.isBlank() || current.genre == movie.categoryName) {
                    found.genres.joinToString(", ").ifBlank { current.genre }
                } else {
                    current.genre
                },
                releaseDate = current.releaseDate.ifBlank { found.year?.toString().orEmpty() },
                durationSecs = current.durationSecs.takeIf { it > 0 } ?: (found.runtimeMinutes * 60),
                backdrop = if (current.backdrop.isBlank() || current.backdrop == movie.cover) found.backdrop.ifBlank { current.backdrop } else current.backdrop,
                rating = current.rating.takeIf { it > 0 } ?: found.rating,
                cast = current.cast.ifBlank { found.cast.take(6).joinToString(", ") { it.name } }
            )
        }
    }

    private suspend fun loadPanelInfo(source: Source, movieId: String, movie: MovieEntity) {
        // The catalogue listing has no plot or cast; get_vod_info does.
        val info = runCatching { xtream.vodInfo(source, movieId) }.getOrNull() ?: return
        val details = info["info"].asObject() ?: return
        _state.value = _state.value.copy(
            plot = details.firstStr("plot", "description", "overview"),
            cast = details.firstStr("cast", "actors"),
            director = details.firstStr("director"),
            genre = details.firstStr("genre").ifBlank { movie.categoryName },
            releaseDate = details.firstStr("releasedate", "release_date"),
            durationSecs = details.int("duration_secs"),
            backdrop = details.firstImage("backdrop_path", "movie_image", "cover_big"),
            rating = details.double("rating").takeIf { it > 0 } ?: movie.rating
        )
    }

    /**
     * What this film's copy is doing, if there is one.
     *
     * Combined with the state rather than reading it inside the map: the film
     * is loaded a moment after the screen opens, and a map over the downloads
     * alone would have answered "no copy" before it arrived and never looked
     * again.
     */
    val download: StateFlow<DownloadItem?> = combine(_state, downloads.downloads) { state, all ->
        val id = state.movie?.streamId ?: return@combine null
        all.firstOrNull { it.itemId == id }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    fun download() {
        val movie = _state.value.movie ?: return
        viewModelScope.launch {
            val source = prefs.activeSource.first() ?: return@launch
            _message.value = when (val result = downloads.enqueueMovie(source, movie)) {
                EnqueueResult.Queued -> UiText(R.string.download_queued)
                EnqueueResult.AlreadyThere -> UiText(R.string.download_already)
                is EnqueueResult.NoRoom -> UiText(R.string.download_no_room)
                is EnqueueResult.OverLimit -> UiText(R.string.download_over_limit, result.limitGb)
            }
        }
    }

    fun retryDownload() {
        val movie = _state.value.movie ?: return
        viewModelScope.launch {
            val source = prefs.activeSource.first() ?: return@launch
            downloads.retry(downloadId(ContentKind.MOVIE, source.id, movie.streamId))
        }
    }

    fun toggleFavorite() {
        val movie = _state.value.movie ?: return
        viewModelScope.launch {
            val source = prefs.activeSource.first() ?: return@launch
            val nowFavorite = prefs.toggleFavorite(ContentKind.MOVIE, source.id, movie.streamId)
            _state.value = _state.value.copy(isFavorite = nowFavorite)
            logger.d("Detail", "Favorito ${movie.name}: $nowFavorite")
        }
    }
}

data class SeriesDetailState(
    val series: SeriesEntity? = null,
    val seasons: List<Int> = emptyList(),
    val selectedSeason: Int = 1,
    val episodes: List<EpisodeEntity> = emptyList(),
    val backdrop: String = "",
    val isFavorite: Boolean = false,
    val tmdb: TmdbExtras? = null,
    val loading: Boolean = true,
    val error: UiText? = null
)

@HiltViewModel
class SeriesDetailViewModel @Inject constructor(
    private val prefs: AppPreferences,
    private val content: ContentRepository,
    private val sync: SyncRepository,
    private val downloads: DownloadRepository,
    private val tmdb: TmdbRepository
) : ViewModel() {

    private val _state = MutableStateFlow(SeriesDetailState())
    val state: StateFlow<SeriesDetailState> = _state.asStateFlow()

    /** Every episode's copy, by episode id, so each row can show its own state. */
    val downloadsByEpisode: StateFlow<Map<String, DownloadItem>> = downloads.downloads
        .map { all -> all.associateBy { it.itemId } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _message = MutableStateFlow<UiText?>(null)
    val message: StateFlow<UiText?> = _message.asStateFlow()

    fun downloadEpisode(episodeId: String) {
        val episode = _state.value.episodes.firstOrNull { it.episodeId == episodeId } ?: return
        val name = _state.value.series?.name.orEmpty()
        viewModelScope.launch {
            val source = prefs.activeSource.first() ?: return@launch
            _message.value = when (val result = downloads.enqueueEpisode(source, episode, name)) {
                EnqueueResult.Queued -> UiText(R.string.download_queued)
                EnqueueResult.AlreadyThere -> UiText(R.string.download_already)
                is EnqueueResult.NoRoom -> UiText(R.string.download_no_room)
                is EnqueueResult.OverLimit -> UiText(R.string.download_over_limit, result.limitGb)
            }
        }
    }

    /** The season on screen, skipping whatever is already downloaded. */
    fun downloadSeason() {
        val episodes = _state.value.episodes.ifEmpty { return }
        val name = _state.value.series?.name.orEmpty()
        viewModelScope.launch {
            val source = prefs.activeSource.first() ?: return@launch
            val queued = downloads.enqueueAll(source, episodes, name)
            _message.value = if (queued > 0) {
                UiText(R.string.download_season_queued, queued)
            } else {
                UiText(R.string.download_already)
            }
        }
    }

    private var loadedId = ""

    fun load(seriesId: String) {
        if (loadedId == seriesId) return
        loadedId = seriesId
        viewModelScope.launch {
            val source = prefs.activeSource.first()
            if (source == null) {
                _state.value = SeriesDetailState(loading = false, error = UiText(R.string.error_no_source))
                return@launch
            }
            val series = content.seriesById(source.id, seriesId)
            if (series == null) {
                _state.value = SeriesDetailState(loading = false, error = UiText(R.string.detail_series_not_found))
                return@launch
            }
            val favorites = prefs.favorites.first()
            _state.value = SeriesDetailState(
                series = series,
                isFavorite = favorites.contains(favoriteKey(ContentKind.SERIES, source.id, seriesId)),
                loading = true
            )

            // Xtream only lists series in the catalogue; episodes need a second call.
            var episodes = content.episodes(source.id, seriesId).first()
            var backdrop = content.seriesBackdrop(source.id, seriesId)
            if (episodes.isEmpty() && source.type == SourceType.XTREAM) {
                sync.loadSeriesEpisodes(source, seriesId)
                episodes = content.episodes(source.id, seriesId).first()
                backdrop = content.seriesBackdrop(source.id, seriesId)
            }
            val seasons = episodes.map { it.season }.distinct().sorted()
            _state.value = _state.value.copy(
                episodes = episodes,
                backdrop = backdrop.orEmpty(),
                seasons = seasons,
                selectedSeason = seasons.firstOrNull() ?: 1,
                loading = false,
                error = if (episodes.isEmpty()) UiText(R.string.detail_no_episodes) else null
            )
            if (backdrop == null && episodes.isNotEmpty() && source.type == SourceType.XTREAM) {
                runCatching { sync.loadSeriesEpisodes(source, seriesId) }
                content.seriesBackdrop(source.id, seriesId)?.let { _state.value = _state.value.copy(backdrop = it) }
            }
            val extras = tmdb.lookup(ContentKind.SERIES, source.id, seriesId, series.name) ?: return@launch
            val current = _state.value
            _state.value = current.copy(
                tmdb = extras,
                backdrop = if (current.backdrop.isBlank() || current.backdrop == series.cover) extras.details.backdrop.ifBlank { current.backdrop } else current.backdrop
            )
        }
    }

    fun selectSeason(season: Int) {
        _state.value = _state.value.copy(selectedSeason = season)
    }

    fun toggleFavorite() {
        val series = _state.value.series ?: return
        viewModelScope.launch {
            val source = prefs.activeSource.first() ?: return@launch
            val nowFavorite = prefs.toggleFavorite(ContentKind.SERIES, source.id, series.seriesId)
            _state.value = _state.value.copy(isFavorite = nowFavorite)
        }
    }
}
