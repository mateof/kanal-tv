package com.mateof.kanal.data.tmdb

import com.mateof.kanal.core.TitleCleaner
import com.mateof.kanal.core.log.FileLogger
import com.mateof.kanal.core.systemLanguageTag
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.data.repo.ContentRepository
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

data class SimilarItem(val kind: ContentKind, val id: String, val title: String, val cover: String)

data class TmdbExtras(
    val details: TmdbDetails,
    val similar: List<SimilarItem>
)

@Singleton
class TmdbRepository @Inject constructor(
    private val prefs: AppPreferences,
    private val client: TmdbClient,
    private val content: ContentRepository,
    private val logger: FileLogger
) {
    private val cache = object : LinkedHashMap<String, TmdbExtras?>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TmdbExtras?>?) = size > 40
    }

    suspend fun lookup(kind: ContentKind, sourceId: String, itemId: String, name: String): TmdbExtras? {
        val key = prefs.settings.first().tmdbKey
        if (key.isBlank() || kind == ContentKind.LIVE) return null
        val cacheKey = "$kind:$sourceId:$itemId"
        synchronized(cache) { if (cache.containsKey(cacheKey)) return cache[cacheKey] }
        val result = runCatching { fetch(key, kind, sourceId, itemId, name) }
            .onFailure { logger.w("Tmdb", "Sin datos de TMDB para «$name»: ${it.message}") }
            .getOrNull()
        synchronized(cache) { cache[cacheKey] = result }
        return result
    }

    suspend fun test(key: String): Boolean =
        runCatching { client.search(key.trim(), TmdbKind.MOVIE, "Casablanca", 1942, "en-US").isNotEmpty() }.getOrDefault(false)

    private suspend fun fetch(key: String, kind: ContentKind, sourceId: String, itemId: String, name: String): TmdbExtras? {
        val tmdbKind = if (kind == ContentKind.MOVIE) TmdbKind.MOVIE else TmdbKind.TV
        val language = language()
        val clean = TitleCleaner.clean(name)
        val hits = client.search(key, tmdbKind, clean.title, clean.year, language)
            .ifEmpty { if (clean.year != null) client.search(key, tmdbKind, clean.title, null, language) else emptyList() }
        val wanted = TitleCleaner.comparable(clean.title)
        val best = hits.firstOrNull { TitleCleaner.comparable(it.title) == wanted } ?: hits.firstOrNull() ?: return null
        var details = client.details(key, tmdbKind, best.id, language)
        if (details.overview.isBlank() && language != "es-ES") {
            runCatching { client.details(key, tmdbKind, best.id, "es-ES") }.getOrNull()
                ?.let { spanish -> details = details.copy(overview = spanish.overview) }
        }
        val similar = matchLocal(kind, sourceId, itemId, details.recommendations)
        return TmdbExtras(details, similar)
    }

    private suspend fun matchLocal(kind: ContentKind, sourceId: String, itemId: String, titles: List<TmdbTitle>): List<SimilarItem> {
        val found = LinkedHashMap<String, SimilarItem>()
        for (title in titles.take(20)) {
            if (found.size >= 12) break
            val wanted = TitleCleaner.comparable(title.title)
            if (wanted.length < 2) continue
            val results = content.search(sourceId, TitleCleaner.clean(title.title).title, limit = 12)
            if (kind == ContentKind.MOVIE) {
                results.movies.firstOrNull { it.streamId != itemId && TitleCleaner.comparable(it.name) == wanted }?.let {
                    found.getOrPut(it.streamId) { SimilarItem(ContentKind.MOVIE, it.streamId, TitleCleaner.clean(it.name).title, it.cover.ifBlank { title.poster }) }
                }
            } else {
                results.series.firstOrNull { it.seriesId != itemId && TitleCleaner.comparable(it.name) == wanted }?.let {
                    found.getOrPut(it.seriesId) { SimilarItem(ContentKind.SERIES, it.seriesId, TitleCleaner.clean(it.name).title, it.cover.ifBlank { title.poster }) }
                }
            }
        }
        return found.values.toList()
    }

    private suspend fun language(): String {
        val tag = prefs.settings.first().language.tag.ifBlank { systemLanguageTag() }
        return when (tag.take(2)) {
            "en" -> "en-US"
            "gl" -> "gl-ES"
            else -> "es-ES"
        }
    }
}
