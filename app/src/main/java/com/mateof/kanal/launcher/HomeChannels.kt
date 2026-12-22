package com.mateof.kanal.launcher

import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.BaseColumns
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.tvprovider.media.tv.PreviewChannel
import androidx.tvprovider.media.tv.PreviewChannelHelper
import androidx.tvprovider.media.tv.PreviewProgram
import androidx.tvprovider.media.tv.TvContractCompat
import androidx.tvprovider.media.tv.WatchNextProgram
import com.mateof.kanal.R
import com.mateof.kanal.core.TitleCleaner
import com.mateof.kanal.core.log.FileLogger
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.model.HistoryItem
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.repo.ContentRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class HomeChannels @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: AppPreferences,
    private val content: ContentRepository,
    private val logger: FileLogger
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val nudges = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    private var started = false

    val supported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)

    fun refreshSoon() {
        nudges.tryEmit(Unit)
    }

    @OptIn(FlowPreview::class)
    fun start() {
        if (started || !supported) return
        started = true
        scope.launch {
            val favourites = prefs.activeSource.flatMapLatest { source ->
                if (source == null) {
                    flowOf(Triple<String?, List<Entry>, List<Entry>>(null, emptyList(), emptyList()))
                } else {
                    combine(content.favoriteMovies(source.id), content.favoriteSeries(source.id)) { movies, series ->
                        Triple(source.id, movies.map { Entry(ContentKind.MOVIE, it.streamId, it.name, it.cover) }, series.map { Entry(ContentKind.SERIES, it.seriesId, it.name, it.cover) })
                    }
                }
            }
            combine(
                prefs.settings.map { it.homeChannels },
                favourites,
                prefs.history,
                nudges.onStart { emit(Unit) }
            ) { enabled, fav, history, _ -> Snapshot(enabled, fav.first, fav.second + fav.third, history) }
                .debounce(2_000)
                .collect { snapshot ->
                    runCatching { publish(snapshot) }
                        .onFailure { logger.w("Launcher", "No se pudo actualizar la pantalla de inicio de la tele", it) }
                }
        }
    }

    private data class Entry(val kind: ContentKind, val id: String, val name: String, val cover: String)

    private data class Snapshot(val enabled: Boolean, val sourceId: String?, val favourites: List<Entry>, val history: List<HistoryItem>)

    @SuppressLint("RestrictedApi")
    private suspend fun publish(snapshot: Snapshot) {
        val helper = PreviewChannelHelper(context)
        clearWatchNext()
        val existing = helper.allChannels.firstOrNull { it.internalProviderId == CHANNEL_ID }
        if (!snapshot.enabled || snapshot.sourceId == null) {
            existing?.let { helper.deletePreviewChannel(it.id) }
            return
        }
        val sourceId = snapshot.sourceId
        val channelId = existing?.id ?: helper.publishChannel(
            PreviewChannel.Builder()
                .setDisplayName(context.getString(R.string.launcher_favorites_channel))
                .setAppLinkIntentUri(Uri.parse("kanal://open/favorites"))
                .setInternalProviderId(CHANNEL_ID)
                .setLogo(ContextCompat.getDrawable(context, R.mipmap.ic_launcher)!!.toBitmap(160, 160))
                .build()
        ).also { id -> runCatching { TvContractCompat.requestChannelBrowsable(context, id) } }

        clearPrograms(channelId)
        snapshot.favourites.take(MAX_PROGRAMS).forEachIndexed { index, entry ->
            helper.publishPreviewProgram(
                PreviewProgram.Builder()
                    .setChannelId(channelId)
                    .setType(if (entry.kind == ContentKind.MOVIE) TvContractCompat.PreviewPrograms.TYPE_MOVIE else TvContractCompat.PreviewPrograms.TYPE_TV_SERIES)
                    .setTitle(TitleCleaner.clean(entry.name).title)
                    .setPosterArtUri(Uri.parse(entry.cover.ifBlank { "android.resource://${context.packageName}/${R.drawable.banner}" }))
                    .setPosterArtAspectRatio(TvContractCompat.PreviewPrograms.ASPECT_RATIO_2_3)
                    .setIntentUri(DeepLink.detail(entry.kind, sourceId, entry.id))
                    .setInternalProviderId("${entry.kind}:${entry.id}")
                    .setWeight(MAX_PROGRAMS - index)
                    .build() as PreviewProgram
            )
        }

        snapshot.history
            .filter { it.kind != ContentKind.LIVE && !it.isFinished && it.positionMs > 60_000 && it.durationMs > 0 }
            .take(MAX_WATCH_NEXT)
            .forEach { item ->
                helper.publishWatchNextProgram(
                    WatchNextProgram.Builder()
                        .setWatchNextType(TvContractCompat.WatchNextPrograms.WATCH_NEXT_TYPE_CONTINUE)
                        .setType(if (item.kind == ContentKind.MOVIE) TvContractCompat.WatchNextPrograms.TYPE_MOVIE else TvContractCompat.WatchNextPrograms.TYPE_TV_EPISODE)
                        .setLastEngagementTimeUtcMillis(item.playedAt)
                        .setLastPlaybackPositionMillis(item.positionMs.toInt())
                        .setDurationMillis(item.durationMs.toInt())
                        .setTitle(TitleCleaner.clean(item.name).title)
                        .setPosterArtUri(Uri.parse(item.logo.ifBlank { "android.resource://${context.packageName}/${R.drawable.banner}" }))
                        .setPosterArtAspectRatio(TvContractCompat.WatchNextPrograms.ASPECT_RATIO_2_3)
                        .setIntentUri(DeepLink.play(item.kind, item.sourceId, item.itemId))
                        .setInternalProviderId(item.key)
                        .build() as WatchNextProgram
                )
            }
    }

    private fun clearPrograms(channelId: Long) {
        val resolver = context.contentResolver
        val ids = mutableListOf<Long>()
        resolver.query(TvContractCompat.buildPreviewProgramsUriForChannel(channelId), arrayOf(BaseColumns._ID), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) ids += cursor.getLong(0)
        }
        ids.forEach { resolver.delete(TvContractCompat.buildPreviewProgramUri(it), null, null) }
    }

    private fun clearWatchNext() {
        val resolver = context.contentResolver
        val ids = mutableListOf<Long>()
        resolver.query(TvContractCompat.WatchNextPrograms.CONTENT_URI, arrayOf(BaseColumns._ID), null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) ids += cursor.getLong(0)
        }
        ids.forEach { resolver.delete(TvContractCompat.buildWatchNextProgramUri(it), null, null) }
    }

    private companion object {
        const val CHANNEL_ID = "kanal_favorites"
        const val MAX_PROGRAMS = 30
        const val MAX_WATCH_NEXT = 12
    }
}
