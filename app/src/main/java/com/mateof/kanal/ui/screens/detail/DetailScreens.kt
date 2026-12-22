package com.mateof.kanal.ui.screens.detail

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material.icons.outlined.Theaters
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.mateof.kanal.R
import com.mateof.kanal.core.formatDuration
import com.mateof.kanal.core.resolve
import com.mateof.kanal.data.db.EpisodeEntity
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.download.DownloadItem
import com.mateof.kanal.data.download.DownloadState
import com.mateof.kanal.ui.cast.CastSheet
import com.mateof.kanal.ui.cast.CastTarget
import com.mateof.kanal.ui.cast.CastViewModel
import com.mateof.kanal.ui.components.ArtworkImage
import com.mateof.kanal.ui.components.ButtonTone
import com.mateof.kanal.ui.components.ErrorState
import com.mateof.kanal.ui.components.FocusableSurface
import com.mateof.kanal.ui.components.KanalButton
import com.mateof.kanal.ui.components.KanalChip
import com.mateof.kanal.ui.components.LoadingState
import com.mateof.kanal.ui.components.rememberFocusReturn
import com.mateof.kanal.ui.isCompact
import com.mateof.kanal.ui.theme.KanalColors
import com.mateof.kanal.ui.theme.KanalMotion
import kotlinx.coroutines.delay

@Composable
fun MovieDetailScreen(
    movieId: String,
    onPlay: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSimilar: (ContentKind, String) -> Unit = { _, _ -> }
) {
    val vm: MovieDetailViewModel = hiltViewModel()
    val castVm: CastViewModel = hiltViewModel()
    val download by vm.download.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val castState by castVm.state.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val compact = isCompact
    val context = LocalContext.current

    LaunchedEffect(movieId) { vm.load(movieId) }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize()) {
        when {
            state.loading -> LoadingState(stringResource(R.string.detail_loading))
            state.movie == null -> ErrorState(state.error?.resolve().orEmpty()) { KanalButton(stringResource(R.string.common_back), onBack) }
            else -> {
                val movie = state.movie!!
                MovieDetailContent(
                    state = state,
                    compact = compact,
                    downloadLabel = downloadLabel(download),
                    message = message?.resolve(),
                    onPlay = { onPlay(movie.streamId) },
                    onToggleFavorite = vm::toggleFavorite,
                    onBack = onBack,
                    onCast = { castVm.open(CastTarget.Movie(movie.streamId), movie.name) },
                    onDownload = {
                        if (download?.state == DownloadState.FAILED) {
                            vm.retryDownload()
                        } else if (download?.isDone != true) {
                            vm.download()
                        }
                    },
                    onTrailer = state.tmdb?.details?.trailerKey?.let { key -> { openTrailer(context, key) } },
                    onOpenSimilar = onOpenSimilar
                )
            }
        }
        CastSheet(
            state = castState,
            onSearch = castVm::search,
            onPick = castVm::sendTo,
            onPickPeer = castVm::sendToPeer,
            onAdd = castVm::addByAddress,
            onStop = castVm::stopSending,
            onClose = castVm::close,
            onTryRelay = castVm::sendViaPhone
        )
    }
}

@Composable
internal fun MovieDetailContent(
    state: MovieDetailState,
    compact: Boolean,
    downloadLabel: String,
    message: String?,
    onPlay: () -> Unit,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    onCast: () -> Unit,
    onDownload: () -> Unit,
    onTrailer: (() -> Unit)?,
    onOpenSimilar: (ContentKind, String) -> Unit
) {
    val movie = state.movie ?: return
    Box(Modifier.fillMaxSize()) {
        val playFocus = remember { FocusRequester() }
        val reveal = rememberReveal()
        if (!compact) FocusOnArrival(playFocus, movie.streamId)

        val backdrop = state.backdrop.ifBlank { movie.cover }
        val soft = state.backdrop.isBlank() || state.backdrop == movie.cover
        val meta = buildList {
            state.releaseDate.takeIf { it.isNotBlank() }?.let { add(MetaItem(it.take(4))) }
            state.durationSecs.takeIf { it > 0 }?.let { add(MetaItem(formatDuration(it * 1000L), Icons.Outlined.Schedule)) }
            state.rating.takeIf { it > 0 }?.let { add(MetaItem("%.1f".format(it), Icons.Filled.Star, KanalColors.Warning)) }
            genresOf(state.genre).forEach { add(MetaItem(it)) }
        }

        val body: @Composable () -> Unit = {
            Column {
                RevealItem(reveal, 0) {
                    Text(
                        movie.name,
                        style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                        color = KanalColors.OnBackground,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (meta.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    RevealItem(reveal, 1) { MetaPills(meta) }
                }
                if (state.plot.isNotBlank()) {
                    Spacer(Modifier.height(18.dp))
                    RevealItem(reveal, 2) {
                        Text(
                            state.plot,
                            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                            color = KanalColors.OnBackground.copy(alpha = 0.82f),
                            maxLines = if (compact) 10 else 5,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (state.cast.isNotBlank() || state.director.isNotBlank()) {
                    Spacer(Modifier.height(14.dp))
                    RevealItem(reveal, 3) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            if (state.director.isNotBlank()) {
                                Text(
                                    stringResource(R.string.detail_director, state.director),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KanalColors.OnSurfaceMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (state.cast.isNotBlank()) {
                                Text(
                                    stringResource(R.string.detail_cast, state.cast),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = KanalColors.OnSurfaceMuted,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(26.dp))
                RevealItem(reveal, 4) {
                    DetailActions(
                        compact = compact,
                        playLabel = if (state.resumeMs > 0) {
                            stringResource(R.string.detail_resume, formatDuration(state.resumeMs))
                        } else {
                            stringResource(R.string.detail_play)
                        },
                        playFocus = playFocus,
                        onPlay = onPlay,
                        isFavorite = state.isFavorite,
                        onToggleFavorite = onToggleFavorite,
                        onBack = onBack,
                        onCast = onCast,
                        onTrailer = onTrailer,
                        downloadLabel = downloadLabel,
                        onDownload = onDownload
                    )
                }
                message?.let { DetailMessage(it) }
                state.tmdb?.let { extras ->
                    if (extras.details.cast.isNotEmpty()) {
                        Spacer(Modifier.height(24.dp))
                        CastRow(extras.details.cast)
                    }
                    if (extras.similar.isNotEmpty()) {
                        Spacer(Modifier.height(18.dp))
                        SimilarRow(extras.similar, onOpenSimilar)
                    }
                }
            }
        }

        if (compact) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
            ) {
                CompactHero(image = backdrop, soft = soft, poster = movie.cover.ifBlank { state.tmdb?.details?.poster.orEmpty() }, title = movie.name, fallback = Icons.Outlined.Movie)
                Box(Modifier.padding(start = 20.dp, end = 20.dp, bottom = 32.dp)) { body() }
            }
        } else {
            DetailBackdrop(image = backdrop, soft = soft)
            Row(
                Modifier
                    .fillMaxSize()
                    .padding(start = 56.dp, end = 56.dp, top = 40.dp, bottom = 28.dp)
            ) {
                RevealItem(reveal, 0) { Poster(movie.cover.ifBlank { state.tmdb?.details?.poster.orEmpty() }, movie.name, Icons.Outlined.Movie, 210.dp) }
                Spacer(Modifier.width(40.dp))
                Column(
                    Modifier
                        .weight(1f)
                        .widthIn(max = 760.dp)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    body()
                }
            }
        }
    }
}

@Composable
fun SeriesDetailScreen(
    seriesId: String,
    onPlayEpisode: (String) -> Unit,
    onBack: () -> Unit,
    onOpenSimilar: (ContentKind, String) -> Unit = { _, _ -> }
) {
    val vm: SeriesDetailViewModel = hiltViewModel()
    val castVm: CastViewModel = hiltViewModel()
    val episodeDownloads by vm.downloadsByEpisode.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val castState by castVm.state.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val compact = isCompact
    val context = LocalContext.current

    LaunchedEffect(seriesId) { vm.load(seriesId) }
    BackHandler { onBack() }

    Box(Modifier.fillMaxSize()) {
        when {
            state.loading && state.series == null -> LoadingState(stringResource(R.string.detail_loading_episodes))
            state.series == null -> ErrorState(state.error?.resolve().orEmpty()) { KanalButton(stringResource(R.string.common_back), onBack) }
            else -> {
                val series = state.series!!
                val episodes = state.episodes.filter { it.season == state.selectedSeason }
                val reveal = rememberReveal()
                val listState = rememberLazyListState()
                val focusReturn = rememberFocusReturn()
                val firstEpisode = remember { FocusRequester() }
                val favoriteFocus = remember { FocusRequester() }
                val backdrop = state.backdrop.ifBlank { series.cover }
                val soft = state.backdrop.isBlank() || state.backdrop == series.cover
                val found = state.tmdb?.details
                val plot = series.plot.ifBlank { found?.overview.orEmpty() }
                val meta = seriesMeta(
                    series.releaseDate.ifBlank { found?.year?.toString().orEmpty() },
                    series.genre.ifBlank { found?.genres?.joinToString(", ").orEmpty() },
                    series.rating.takeIf { it > 0 } ?: found?.rating ?: 0.0,
                    state.episodes.size
                )
                val extras: @Composable () -> Unit = {
                    state.tmdb?.let { tmdb ->
                        if (tmdb.details.cast.isNotEmpty()) {
                            Spacer(Modifier.height(22.dp))
                            CastRow(tmdb.details.cast)
                        }
                        if (tmdb.similar.isNotEmpty()) {
                            Spacer(Modifier.height(16.dp))
                            SimilarRow(tmdb.similar, onOpenSimilar)
                        }
                    }
                }

                val playEpisode: (EpisodeEntity) -> Unit = { episode ->
                    focusReturn.leaveThrough(episode.episodeId, listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
                    onPlayEpisode(episode.episodeId)
                }
                val castEpisode: (EpisodeEntity) -> Unit = { episode ->
                    castVm.open(CastTarget.Episode(episode.episodeId), episode.title)
                }

                if (!compact) {
                    LaunchedEffect(state.loading, episodes.isNotEmpty()) {
                        if (state.loading) return@LaunchedEffect
                        if (focusReturn.target != null) {
                            focusReturn.restore { index, offset -> listState.scrollToItem(index, offset) }
                        } else {
                            requestWithRetry(if (episodes.isNotEmpty()) firstEpisode else favoriteFocus)
                        }
                    }
                }

                val seasonChips: @Composable () -> Unit = {
                    if (state.seasons.size > 1) {
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                        ) {
                            items(state.seasons) { season ->
                                KanalChip(
                                    label = stringResource(R.string.detail_season, season),
                                    selected = season == state.selectedSeason,
                                    onClick = { vm.selectSeason(season) }
                                )
                            }
                        }
                    }
                }

                val actions: @Composable () -> Unit = {
                    DetailActions(
                        compact = compact,
                        playLabel = null,
                        playFocus = null,
                        favoriteFocus = favoriteFocus,
                        onPlay = {},
                        isFavorite = state.isFavorite,
                        onToggleFavorite = vm::toggleFavorite,
                        onBack = onBack,
                        onTrailer = found?.trailerKey?.let { key -> { openTrailer(context, key) } },
                        downloadLabel = if (state.episodes.isNotEmpty()) stringResource(R.string.download_action_season) else null,
                        onDownload = vm::downloadSeason
                    )
                }

                if (compact) {
                    // One list for everything: a scrolling column with a nested
                    // episode list would be two vertical scrolls in a row.
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        state = listState,
                        contentPadding = PaddingValues(bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item {
                            CompactHero(image = backdrop, soft = soft, poster = series.cover.ifBlank { found?.poster.orEmpty() }, title = series.name, fallback = Icons.Outlined.Tv)
                        }
                        item {
                            Column(Modifier.padding(horizontal = 20.dp)) {
                                Text(
                                    series.name,
                                    style = MaterialTheme.typography.headlineMedium,
                                    color = KanalColors.OnBackground,
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(12.dp))
                                MetaPills(meta)
                                if (plot.isNotBlank()) {
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        plot,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = KanalColors.OnBackground.copy(alpha = 0.82f),
                                        maxLines = 8,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Spacer(Modifier.height(20.dp))
                                actions()
                                message?.let { DetailMessage(it.resolve()) }
                                extras()
                                Spacer(Modifier.height(16.dp))
                                EpisodesHeading(state.episodes.size)
                            }
                        }
                        item { Box(Modifier.padding(horizontal = 14.dp)) { seasonChips() } }
                        if (state.loading) {
                            item { LoadingState(stringResource(R.string.detail_loading_episodes), Modifier.height(160.dp)) }
                        }
                        state.error?.let { errorText ->
                            item {
                                Text(
                                    errorText.resolve(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = KanalColors.Warning,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                            }
                        }
                        items(episodes, key = { it.episodeId }) { episode ->
                            Box(Modifier.padding(horizontal = 16.dp)) {
                                EpisodeRow(
                                    episode,
                                    compact = true,
                                    seriesName = series.name,
                                    fallbackArt = backdrop,
                                    download = episodeDownloads[episode.episodeId],
                                    onDownload = { vm.downloadEpisode(episode.episodeId) },
                                    onLongClick = { castEpisode(episode) }
                                ) { playEpisode(episode) }
                            }
                        }
                    }
                } else {
                    DetailBackdrop(image = backdrop, soft = soft)
                    Row(
                        Modifier
                            .fillMaxSize()
                            .padding(start = 52.dp, end = 40.dp, top = 36.dp)
                    ) {
                        Column(
                            Modifier
                                .fillMaxWidth(0.42f)
                                .fillMaxHeight()
                                .verticalScroll(rememberScrollState())
                                .padding(start = 6.dp, end = 6.dp, top = 6.dp, bottom = 32.dp)
                        ) {
                            RevealItem(reveal, 0) {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Poster(series.cover.ifBlank { found?.poster.orEmpty() }, series.name, Icons.Outlined.Tv, 112.dp)
                                    Spacer(Modifier.width(20.dp))
                                    Text(
                                        series.name,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = KanalColors.OnBackground,
                                        maxLines = 3,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(16.dp))
                            RevealItem(reveal, 1) { MetaPills(meta) }
                            if (plot.isNotBlank()) {
                                Spacer(Modifier.height(16.dp))
                                RevealItem(reveal, 2) {
                                    Text(
                                        plot,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = KanalColors.OnBackground.copy(alpha = 0.82f),
                                        maxLines = 6,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(Modifier.height(22.dp))
                            RevealItem(reveal, 3) { actions() }
                            message?.let { DetailMessage(it.resolve()) }
                            extras()
                        }

                        Spacer(Modifier.width(32.dp))

                        Column(
                            Modifier
                                .weight(1f)
                                .fillMaxHeight()
                        ) {
                            RevealItem(reveal, 1) {
                                Column {
                                    EpisodesHeading(state.episodes.size)
                                    seasonChips()
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val errorText = state.error
                            when {
                                state.loading -> LoadingState(stringResource(R.string.detail_loading_episodes))
                                errorText != null -> Text(
                                    errorText.resolve(),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = KanalColors.Warning,
                                    modifier = Modifier.padding(6.dp)
                                )
                                else -> RevealItem(reveal, 2) {
                                    LazyColumn(
                                        state = listState,
                                        contentPadding = PaddingValues(start = 6.dp, end = 10.dp, top = 6.dp, bottom = 48.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        itemsIndexed(episodes, key = { _, it -> it.episodeId }) { index, episode ->
                                            EpisodeRow(
                                                episode,
                                                compact = false,
                                                modifier = focusReturn.modifierFor(episode.episodeId)
                                                    .then(if (index == 0) Modifier.focusRequester(firstEpisode) else Modifier),
                                                seriesName = series.name,
                                                fallbackArt = backdrop,
                                                leftTarget = favoriteFocus,
                                                download = episodeDownloads[episode.episodeId],
                                                onDownload = { vm.downloadEpisode(episode.episodeId) },
                                                onLongClick = { castEpisode(episode) }
                                            ) { playEpisode(episode) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        CastSheet(
            state = castState,
            onSearch = castVm::search,
            onPick = castVm::sendTo,
            onPickPeer = castVm::sendToPeer,
            onAdd = castVm::addByAddress,
            onStop = castVm::stopSending,
            onClose = castVm::close,
            onTryRelay = castVm::sendViaPhone
        )
    }
}

private data class MetaItem(val text: String, val icon: ImageVector? = null, val tint: Color? = null)

private val EPISODE_CODE = Regex("""^[Ss]\d+\s*[Ee]\d+""")
private val LEADING_SEPARATORS = Regex("""^[\s\-–—:|·.]+""")

private fun episodeTitle(title: String, seriesName: String): String {
    var afterName = title.trim()
    if (seriesName.isNotBlank() && afterName.startsWith(seriesName, ignoreCase = true)) afterName = afterName.substring(seriesName.length)
    afterName = afterName.replace(LEADING_SEPARATORS, "")
    val rest = afterName.replace(EPISODE_CODE, "").replace(LEADING_SEPARATORS, "")
    return rest.ifBlank { afterName.ifBlank { title } }
}

private fun genresOf(genre: String): List<String> =
    genre.split(',', '/', '|').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3)

@Composable
private fun seriesMeta(releaseDate: String, genre: String, rating: Double, episodes: Int): List<MetaItem> = buildList {
    releaseDate.takeIf { it.isNotBlank() }?.let { add(MetaItem(it.take(4))) }
    if (episodes > 0) add(MetaItem(pluralStringResource(R.plurals.detail_episodes, episodes, episodes), Icons.Outlined.Tv))
    rating.takeIf { it > 0 }?.let { add(MetaItem("%.1f".format(it), Icons.Filled.Star, KanalColors.Warning)) }
    genresOf(genre).forEach { add(MetaItem(it)) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MetaPills(items: List<MetaItem>) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { item ->
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(KanalColors.Surface.copy(alpha = 0.72f))
                    .border(1.dp, KanalColors.Outline.copy(alpha = 0.8f), RoundedCornerShape(50))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                item.icon?.let {
                    Icon(it, contentDescription = null, tint = item.tint ?: KanalColors.OnSurfaceMuted, modifier = Modifier.size(15.dp))
                    Spacer(Modifier.width(6.dp))
                }
                Text(item.text, style = MaterialTheme.typography.labelMedium, color = KanalColors.OnBackground, maxLines = 1)
            }
        }
    }
}

@Composable
private fun EpisodesHeading(count: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 6.dp)) {
        Box(
            Modifier
                .width(4.dp)
                .height(22.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(KanalColors.Accent)
        )
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.detail_episodes_heading), style = MaterialTheme.typography.titleLarge, color = KanalColors.OnBackground)
        if (count > 0) {
            Spacer(Modifier.width(10.dp))
            Text("$count", style = MaterialTheme.typography.titleMedium, color = KanalColors.OnSurfaceFaint)
        }
    }
}

@Composable
private fun DetailMessage(text: String) {
    Spacer(Modifier.height(12.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium, color = KanalColors.Accent)
}

@Composable
private fun Poster(url: String, title: String, fallback: ImageVector, width: Dp) {
    Box(
        Modifier
            .width(width)
            .aspectRatio(2f / 3f)
            .shadow(24.dp, RoundedCornerShape(18.dp), ambientColor = KanalColors.Accent.copy(alpha = 0.35f), spotColor = Color.Black)
            .clip(RoundedCornerShape(18.dp))
            .background(KanalColors.Surface)
            .border(1.dp, Color.White.copy(alpha = 0.08f), RoundedCornerShape(18.dp))
    ) {
        ArtworkImage(url, title, fallback)
    }
}

@Composable
private fun DetailBackdrop(image: String, soft: Boolean) {
    val background = KanalColors.Background
    val accent = KanalColors.Accent
    Box(
        Modifier
            .fillMaxSize()
            .clipToBounds()
            .drawBehind {
                drawRect(
                    Brush.radialGradient(
                        listOf(accent.copy(alpha = 0.16f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.1f),
                        radius = size.width * 0.7f
                    )
                )
            }
    ) {
        if (image.isNotBlank()) DriftingImage(image, soft)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        0f to background.copy(alpha = 0.97f),
                        0.38f to background.copy(alpha = 0.86f),
                        0.7f to background.copy(alpha = 0.62f),
                        1f to background.copy(alpha = 0.45f)
                    )
                )
        )
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to background.copy(alpha = 0.35f),
                        0.3f to Color.Transparent,
                        0.7f to Color.Transparent,
                        1f to background
                    )
                )
        )
    }
}

@Composable
private fun BoxScope.DriftingImage(image: String, soft: Boolean) {
    var loaded by remember(image) { mutableStateOf(false) }
    val still = KanalMotion.reduced
    val alpha by animateFloatAsState(if (loaded) (if (soft) 0.55f else 0.95f) else 0f, tween(if (still) 0 else 900), label = "backdropAlpha")
    val drift = if (still) {
        0f
    } else {
        val transition = rememberInfiniteTransition(label = "backdropDrift")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(28_000, easing = LinearEasing), RepeatMode.Reverse),
            label = "drift"
        ).value
    }
    AsyncImage(
        model = image,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        onSuccess = { loaded = true },
        modifier = Modifier
            .matchParentSize()
            .graphicsLayer {
                val scale = 1.06f + 0.07f * drift
                scaleX = scale
                scaleY = scale
                translationX = -28.dp.toPx() * drift
                this.alpha = alpha
            }
            .then(if (soft) Modifier.blur(26.dp) else Modifier)
    )
}

@Composable
private fun CompactHero(image: String, soft: Boolean, poster: String, title: String, fallback: ImageVector) {
    val background = KanalColors.Background
    Box(
        Modifier
            .fillMaxWidth()
            .height(300.dp)
            .clipToBounds()
    ) {
        if (image.isNotBlank()) DriftingImage(image, soft)
        Box(
            Modifier
                .matchParentSize()
                .background(
                    Brush.verticalGradient(
                        0f to background.copy(alpha = 0.25f),
                        0.55f to background.copy(alpha = 0.55f),
                        1f to background
                    )
                )
        )
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 20.dp, bottom = 16.dp)
        ) {
            Poster(poster, title, fallback, 118.dp)
        }
    }
    Spacer(Modifier.height(16.dp))
}

private class Reveal(val progress: Animatable<Float, *>)

@Composable
private fun rememberReveal(): Reveal {
    val still = KanalMotion.reduced
    val reveal = remember { Reveal(Animatable(if (still) 1f else 0f)) }
    LaunchedEffect(Unit) { if (!still) reveal.progress.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    return reveal
}

@Composable
private fun RevealItem(reveal: Reveal, order: Int, content: @Composable () -> Unit) {
    Box(
        Modifier.graphicsLayer {
            val start = order * 0.12f
            val local = ((reveal.progress.value - start) / (1f - start)).coerceIn(0f, 1f)
            alpha = local
            translationY = (1f - local) * 26.dp.toPx()
        }
    ) {
        content()
    }
}

@Composable
private fun FocusOnArrival(requester: FocusRequester, key: Any) {
    LaunchedEffect(key) { requestWithRetry(requester) }
}

private suspend fun requestWithRetry(requester: FocusRequester) {
    repeat(12) {
        if (runCatching { requester.requestFocus() }.isSuccess) return
        delay(40)
    }
}

/** What the download button says, given what the copy is doing. */
@Composable
private fun downloadLabel(item: DownloadItem?): String = when (item?.state) {
    null -> stringResource(R.string.download_action)
    DownloadState.QUEUED -> stringResource(R.string.download_state_queued)
    DownloadState.WAITING -> stringResource(R.string.downloads_waiting_wifi)
    DownloadState.RUNNING ->
        "${stringResource(R.string.download_state_running)} ${(item.progress * 100).toInt()}%"
    DownloadState.DONE -> stringResource(R.string.download_downloaded)
    DownloadState.FAILED -> stringResource(R.string.download_retry)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DetailActions(
    compact: Boolean,
    playLabel: String?,
    playFocus: FocusRequester?,
    onPlay: () -> Unit,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
    favoriteFocus: FocusRequester? = null,
    /** Sending straight from here never opens a connection on this device. */
    onCast: (() -> Unit)? = null,
    onTrailer: (() -> Unit)? = null,
    /** Null hides the button: a live channel has nothing to keep. */
    downloadLabel: String? = null,
    onDownload: (() -> Unit)? = null
) {
    val favoriteLabel = if (isFavorite) stringResource(R.string.detail_in_favorites) else stringResource(R.string.detail_add_favorite)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (playLabel != null) {
            KanalButton(
                text = playLabel,
                onClick = onPlay,
                icon = Icons.Filled.PlayArrow,
                tone = ButtonTone.Primary,
                large = true,
                modifier = (if (compact) Modifier.fillMaxWidth() else Modifier)
                    .then(if (playFocus != null) Modifier.focusRequester(playFocus) else Modifier)
            )
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            KanalButton(
                text = favoriteLabel,
                onClick = onToggleFavorite,
                icon = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarOutline,
                selected = isFavorite,
                modifier = if (favoriteFocus != null) Modifier.focusRequester(favoriteFocus) else Modifier
            )
            onTrailer?.let {
                KanalButton(text = stringResource(R.string.detail_trailer), onClick = it, icon = Icons.Outlined.Theaters)
            }
            onCast?.let {
                KanalButton(text = stringResource(R.string.cast_send), onClick = it, icon = Icons.Outlined.Cast)
            }
            if (downloadLabel != null && onDownload != null) {
                KanalButton(text = downloadLabel, onClick = onDownload, icon = Icons.Outlined.Download)
            }
            KanalButton(text = stringResource(R.string.common_back), onClick = onBack, icon = Icons.Outlined.ArrowBack)
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: EpisodeEntity,
    compact: Boolean,
    seriesName: String,
    fallbackArt: String,
    modifier: Modifier = Modifier,
    leftTarget: FocusRequester? = null,
    download: DownloadItem? = null,
    onDownload: (() -> Unit)? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        FocusableSurface(
            onClick = onClick,
            onLongClick = onLongClick,
            modifier = Modifier
                .weight(1f)
                .then(if (leftTarget != null) Modifier.focusProperties { left = leftTarget } else Modifier),
            shape = RoundedCornerShape(16.dp),
            color = KanalColors.Surface.copy(alpha = 0.88f),
            focusedColor = KanalColors.SurfaceVariant,
            focusedScale = 1.02f
        ) { focused ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(if (compact) 10.dp else 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .width(if (compact) 112.dp else 150.dp)
                        .aspectRatio(16f / 9f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(KanalColors.BackgroundElevated)
                ) {
                    ArtworkImage(episode.cover.ifBlank { fallbackArt }, "", Icons.Outlined.Tv)
                    Box(
                        Modifier
                            .matchParentSize()
                            .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f))))
                    )
                    Text(
                        "${episode.number}",
                        style = MaterialTheme.typography.labelLarge,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                    )
                    if (focused) {
                        Box(
                            Modifier
                                .align(Alignment.Center)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(KanalColors.Accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = KanalColors.OnAccent, modifier = Modifier.size(22.dp))
                        }
                    }
                }
                Spacer(Modifier.width(if (compact) 12.dp else 16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        episodeTitle(episode.title, seriesName),
                        style = MaterialTheme.typography.titleSmall,
                        color = if (focused) KanalColors.Accent else KanalColors.OnBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val details = listOfNotNull(
                        stringResource(R.string.detail_season, episode.season),
                        episode.durationSecs.takeIf { it > 0 }?.let { formatDuration(it * 1000L) },
                        episode.airDate.takeIf { it.isNotBlank() }?.take(10)
                    ).joinToString("  ·  ")
                    Text(details, style = MaterialTheme.typography.labelSmall, color = KanalColors.OnSurfaceFaint, maxLines = 1)
                    if (episode.plot.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            episode.plot,
                            style = MaterialTheme.typography.bodySmall,
                            color = KanalColors.OnSurfaceMuted,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
        if (onDownload != null) {
            Spacer(Modifier.width(10.dp))
            // Its own target rather than a menu: one press per episode is
            // the whole point, and with the remote it is simply the next
            // thing to the right of the row.
            EpisodeDownloadMark(download, onDownload)
        }
    }
}

@Composable
private fun EpisodeDownloadMark(item: DownloadItem?, onDownload: () -> Unit) {
    when (item?.state) {
        DownloadState.DONE -> Icon(
            Icons.Outlined.CheckCircle,
            contentDescription = stringResource(R.string.download_downloaded),
            tint = KanalColors.Accent,
            modifier = Modifier.padding(8.dp).size(22.dp)
        )

        DownloadState.RUNNING, DownloadState.QUEUED, DownloadState.WAITING -> Text(
            text = if (item.state == DownloadState.RUNNING) {
                "${(item.progress * 100).toInt()}%"
            } else {
                stringResource(R.string.download_state_queued)
            },
            style = MaterialTheme.typography.labelSmall,
            color = KanalColors.OnSurfaceMuted
        )

        else -> FocusableSurface(
            onClick = onDownload,
            shape = CircleShape,
            color = KanalColors.Surface.copy(alpha = 0.74f),
            focusedColor = KanalColors.Accent
        ) { focused ->
            Icon(
                Icons.Outlined.Download,
                contentDescription = stringResource(R.string.download_action),
                tint = when {
                    focused -> KanalColors.OnAccent
                    item?.state == DownloadState.FAILED -> KanalColors.Error
                    else -> KanalColors.OnSurfaceMuted
                },
                modifier = Modifier.padding(10.dp).size(20.dp)
            )
        }
    }
}
