package com.mateof.kanal.launcher

import android.net.Uri
import com.mateof.kanal.data.model.ContentKind
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

sealed interface LinkTarget {
    data class Detail(val kind: ContentKind, val id: String) : LinkTarget
    data class Play(val kind: ContentKind, val id: String) : LinkTarget
    data object Favorites : LinkTarget
    data class Search(val query: String, val voice: Boolean) : LinkTarget
}

data class ParsedLink(val target: LinkTarget, val sourceId: String?)

object DeepLink {
    private val pending = MutableStateFlow<LinkTarget?>(null)
    val requests: StateFlow<LinkTarget?> = pending.asStateFlow()

    fun request(target: LinkTarget) {
        pending.value = target
    }

    fun consume() {
        pending.value = null
    }

    fun detail(kind: ContentKind, sourceId: String, id: String): Uri =
        Uri.parse("kanal://${if (kind == ContentKind.MOVIE) "movie" else "serie"}/${Uri.encode(id)}?source=${Uri.encode(sourceId)}")

    fun play(kind: ContentKind, sourceId: String, id: String): Uri =
        Uri.parse("kanal://play/${kind.name}/${Uri.encode(id)}?source=${Uri.encode(sourceId)}")

    fun parse(uri: Uri?): ParsedLink? {
        if (uri == null || uri.scheme != "kanal") return null
        val segments = uri.pathSegments
        val source = uri.getQueryParameter("source")
        val target = when (uri.host) {
            "movie" -> segments.firstOrNull()?.let { LinkTarget.Detail(ContentKind.MOVIE, it) }
            "serie" -> segments.firstOrNull()?.let { LinkTarget.Detail(ContentKind.SERIES, it) }
            "play" -> {
                val kind = segments.getOrNull(0)?.let { name -> ContentKind.entries.firstOrNull { it.name == name } }
                val id = segments.getOrNull(1)
                if (kind != null && id != null) LinkTarget.Play(kind, id) else null
            }
            "open" -> if (segments.firstOrNull() == "favorites") LinkTarget.Favorites else null
            else -> null
        } ?: return null
        return ParsedLink(target, source)
    }
}
