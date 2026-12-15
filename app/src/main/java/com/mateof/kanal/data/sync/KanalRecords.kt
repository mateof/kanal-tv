package com.mateof.kanal.data.sync

import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.model.HistoryItem
import com.mateof.kanal.data.prefs.ChannelSort
import com.mateof.kanal.data.prefs.Settings
import com.mateof.kanal.data.prefs.StreamFormat
import com.mateof.kanal.data.prefs.SubtitleLook
import com.mateof.kanal.data.prefs.SubtitleSize
import com.mateof.kanal.link.SourceKey
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.security.MessageDigest

/**
 * The preferences that follow a person between devices; the rest belongs to the device.
 * The adult filter stays out on purpose: it is guarded by the parental pin, and a sync
 * must not be a way around it.
 */
data class SyncedSettings(
    val streamFormat: StreamFormat,
    val channelSort: ChannelSort,
    val subtitlesEnabled: Boolean,
    val subtitleSize: SubtitleSize,
    val subtitleLook: SubtitleLook,
    val stillWatching: Boolean,
    val sleepTimerMinutes: Int,
    val epgDaysAhead: Int
) {
    companion object {
        fun of(s: Settings) = SyncedSettings(
            s.streamFormat, s.channelSort, s.subtitlesEnabled, s.subtitleSize, s.subtitleLook,
            s.stillWatching, s.sleepTimerMinutes, s.epgDaysAhead
        )
    }
}

/** Everything of the device that is synced, as read from the preferences. */
data class LocalState(
    val favorites: Set<String>,
    val history: List<HistoryItem>,
    val hiddenChannels: Set<String>,
    val hiddenCategories: Set<String>,
    val settings: SyncedSettings
)

/**
 * One synced document as the device sees it. [localKeys] are the preference
 * entries it stands for (the same provider account added twice gives two).
 */
data class LocalRecord(
    val collection: String,
    val id: String,
    val data: JsonObject,
    val localKeys: List<String>,
    /** Last-writer-wins clock for this record when pushed. */
    val updatedAt: Long? = null
) {
    val key get() = recordKey(collection, id)
}

/** Remote documents turned into edits of the preferences, applied in one go. */
data class SyncEdits(
    val addFavorites: MutableSet<String> = mutableSetOf(),
    val removeFavorites: MutableSet<String> = mutableSetOf(),
    val upsertHistory: MutableList<HistoryItem> = mutableListOf(),
    val removeHistory: MutableSet<String> = mutableSetOf(),
    val addHiddenChannels: MutableSet<String> = mutableSetOf(),
    val removeHiddenChannels: MutableSet<String> = mutableSetOf(),
    val addHiddenCategories: MutableSet<String> = mutableSetOf(),
    val removeHiddenCategories: MutableSet<String> = mutableSetOf(),
    var settings: SyncedSettings? = null
) {
    val isEmpty
        get() = addFavorites.isEmpty() && removeFavorites.isEmpty() && upsertHistory.isEmpty() &&
            removeHistory.isEmpty() && addHiddenChannels.isEmpty() && removeHiddenChannels.isEmpty() &&
            addHiddenCategories.isEmpty() && removeHiddenCategories.isEmpty() && settings == null
}

fun recordKey(collection: String, id: String) = "$collection/$id"

/**
 * How Kanal's preferences map to Cabazo documents and back. Pure, so it is unit
 * tested without a device.
 *
 * Items only mean something within one provider account, so every record carries
 * [sourceHash]: a digest of the account's type, normalised url and username — never
 * the password — that is the same on every device that has the account. Document
 * ids are derived from the content and prefixed with the user id, so two people
 * sharing one database never collide and the same favourite gets the same id on
 * every device.
 */
object KanalRecords {
    const val FAVORITES = "favorites"
    const val HISTORY = "history"
    const val HIDDEN = "hidden"
    const val SETTINGS = "settings"
    val COLLECTIONS = listOf(FAVORITES, HISTORY, HIDDEN, SETTINGS)

    private const val SETTINGS_KEY = "settings"

    fun sourceHash(key: SourceKey): String =
        sha256("${key.type}|${key.url.trim().trimEnd('/')}|${key.username.trim()}").take(32)

    fun docId(userId: String, collection: String, vararg parts: String): String =
        "$userId:" + sha256((listOf(collection) + parts).joinToString("\u0000")).take(32)

    fun settingsId(userId: String) = "$userId:settings"

    /** Builds every record of the device. [sourceHashes] maps local source id → account hash. */
    fun records(userId: String, state: LocalState, sourceHashes: Map<String, String>): Map<String, LocalRecord> {
        val out = LinkedHashMap<String, LocalRecord>()
        fun add(record: LocalRecord) {
            val existing = out[record.key]
            out[record.key] = if (existing == null) record else existing.copy(localKeys = existing.localKeys + record.localKeys)
        }

        for (key in state.favorites) {
            val parts = key.split(':', limit = 3)
            if (parts.size != 3) continue
            val kind = parts[0].takeIf { k -> ContentKind.entries.any { it.name == k } } ?: continue
            val source = sourceHashes[parts[1]] ?: continue
            add(LocalRecord(FAVORITES, docId(userId, FAVORITES, source, kind, parts[2]), favoriteData(source, kind, parts[2]), listOf(key)))
        }
        for (item in state.history) {
            val source = sourceHashes[item.sourceId] ?: continue
            add(
                LocalRecord(
                    HISTORY,
                    docId(userId, HISTORY, source, item.kind.name, item.itemId),
                    historyData(source, item),
                    listOf(item.key),
                    updatedAt = item.playedAt.takeIf { it > 0 }
                )
            )
        }
        for ((type, set) in listOf("channel" to state.hiddenChannels, "category" to state.hiddenCategories)) {
            for (key in set) {
                val sourceId = key.substringBefore(':', "")
                val itemId = key.substringAfter(':', "")
                if (sourceId.isEmpty() || itemId.isEmpty()) continue
                val source = sourceHashes[sourceId] ?: continue
                add(LocalRecord(HIDDEN, docId(userId, HIDDEN, source, type, itemId), hiddenData(source, type, itemId), listOf("$type|$key")))
            }
        }
        add(LocalRecord(SETTINGS, settingsId(userId), settingsData(state.settings), listOf(SETTINGS_KEY)))
        return out
    }

    fun favoriteData(source: String, kind: String, itemId: String) = buildJsonObject {
        put("source", source); put("kind", kind); put("itemId", itemId)
    }

    fun hiddenData(source: String, type: String, itemId: String) = buildJsonObject {
        put("source", source); put("type", type); put("itemId", itemId)
    }

    fun historyData(source: String, item: HistoryItem) = buildJsonObject {
        put("source", source)
        put("kind", item.kind.name)
        put("itemId", item.itemId)
        put("name", item.name)
        put("logo", item.logo)
        put("seriesId", item.seriesId)
        put("positionMs", item.positionMs.coerceAtLeast(0))
        put("durationMs", item.durationMs.coerceAtLeast(0))
        put("playedAt", item.playedAt.coerceAtLeast(0))
    }

    fun settingsData(s: SyncedSettings) = buildJsonObject {
        put("streamFormat", s.streamFormat.name)
        put("channelSort", s.channelSort.name)
        put("subtitlesEnabled", s.subtitlesEnabled)
        put("subtitleSize", s.subtitleSize.name)
        put("subtitleLook", s.subtitleLook.name)
        put("stillWatching", s.stillWatching)
        put("sleepTimerMinutes", s.sleepTimerMinutes)
        put("epgDaysAhead", s.epgDaysAhead)
    }

    private fun JsonObject.str(name: String) = this[name]?.jsonPrimitive?.contentOrNull
    private fun JsonObject.long(name: String) = this[name]?.jsonPrimitive?.longOrNull
    private fun JsonObject.bool(name: String) = this[name]?.jsonPrimitive?.booleanOrNull
    private fun JsonObject.int(name: String) = this[name]?.jsonPrimitive?.intOrNull

    fun settingsFrom(data: JsonObject, fallback: SyncedSettings) = SyncedSettings(
        streamFormat = data.str("streamFormat")?.let { n -> StreamFormat.entries.firstOrNull { it.name == n } } ?: fallback.streamFormat,
        channelSort = data.str("channelSort")?.let { n -> ChannelSort.entries.firstOrNull { it.name == n } } ?: fallback.channelSort,
        subtitlesEnabled = data.bool("subtitlesEnabled") ?: fallback.subtitlesEnabled,
        subtitleSize = data.str("subtitleSize")?.let { n -> SubtitleSize.entries.firstOrNull { it.name == n } } ?: fallback.subtitleSize,
        subtitleLook = data.str("subtitleLook")?.let { n -> SubtitleLook.entries.firstOrNull { it.name == n } } ?: fallback.subtitleLook,
        stillWatching = data.bool("stillWatching") ?: fallback.stillWatching,
        sleepTimerMinutes = data.int("sleepTimerMinutes") ?: fallback.sleepTimerMinutes,
        epgDaysAhead = data.int("epgDaysAhead") ?: fallback.epgDaysAhead
    )

    /**
     * Folds one remote document into [edits].
     *
     * @param current the device's records now, to find what a tombstone (which
     *   carries no data) stood for.
     * @param sourcesByHash account hash → local source ids.
     * @return the document's data as the device will store it — what the shadow
     *   remembers — or null when nothing was applied (deleted, or the account is
     *   not on this device).
     */
    fun applyRemote(
        collection: String,
        id: String,
        deleted: Boolean,
        data: JsonObject,
        current: Map<String, LocalRecord>,
        sourcesByHash: Map<String, List<String>>,
        settingsNow: SyncedSettings,
        edits: SyncEdits
    ): JsonObject? {
        if (deleted) {
            val local = current[recordKey(collection, id)] ?: return null
            for (key in local.localKeys) when (collection) {
                FAVORITES -> edits.removeFavorites += key
                HISTORY -> edits.removeHistory += key
                HIDDEN -> {
                    val type = key.substringBefore('|')
                    val raw = key.substringAfter('|')
                    if (type == "category") edits.removeHiddenCategories += raw else edits.removeHiddenChannels += raw
                }
            }
            return null
        }
        if (collection == SETTINGS) {
            val merged = settingsFrom(data, settingsNow)
            edits.settings = merged
            return settingsData(merged)
        }
        val source = data.str("source") ?: return null
        val localSources = sourcesByHash[source].orEmpty()
        if (localSources.isEmpty()) return null
        val itemId = data.str("itemId") ?: return null
        return when (collection) {
            FAVORITES -> {
                val kind = data.str("kind")?.takeIf { k -> ContentKind.entries.any { it.name == k } } ?: return null
                for (sourceId in localSources) edits.addFavorites += "$kind:$sourceId:$itemId"
                favoriteData(source, kind, itemId)
            }
            HIDDEN -> {
                val type = data.str("type")?.takeIf { it == "channel" || it == "category" } ?: return null
                for (sourceId in localSources) {
                    if (type == "category") edits.addHiddenCategories += "$sourceId:$itemId" else edits.addHiddenChannels += "$sourceId:$itemId"
                }
                hiddenData(source, type, itemId)
            }
            HISTORY -> {
                val kind = data.str("kind")?.let { k -> ContentKind.entries.firstOrNull { it.name == k } } ?: return null
                var stored: JsonObject? = null
                for (sourceId in localSources) {
                    val item = HistoryItem(
                        sourceId = sourceId,
                        kind = kind,
                        itemId = itemId,
                        name = data.str("name").orEmpty(),
                        logo = data.str("logo").orEmpty(),
                        seriesId = data.str("seriesId").orEmpty(),
                        positionMs = data.long("positionMs") ?: 0L,
                        durationMs = data.long("durationMs") ?: 0L,
                        playedAt = data.long("playedAt") ?: 0L
                    )
                    edits.upsertHistory += item
                    stored = historyData(source, item)
                }
                stored
            }
            else -> null
        }
    }

    /**
     * Differences between the device and what was last agreed with the server
     * ([shadow]: record key → content hash). New or changed records are upserts;
     * records the shadow knows and the device no longer has are deletions.
     */
    fun diff(current: Map<String, LocalRecord>, shadow: Map<String, String>): Pair<List<LocalRecord>, List<String>> {
        val changed = current.values.filter { shadow[it.key] != hashOf(it.data) }
        val removed = shadow.keys.filter { it !in current }
        return changed to removed
    }

    /** Content hash independent of key order. */
    fun hashOf(data: JsonObject): String =
        sha256(data.entries.sortedBy { it.key }.joinToString("\u0001") { (k, v) -> "$k=${canonical(v)}" }).take(24)

    private fun canonical(value: kotlinx.serialization.json.JsonElement): String = when (value) {
        is JsonPrimitive -> if (value.isString) "s:${value.content}" else "p:${value.content}"
        is JsonObject -> "{" + value.entries.sortedBy { it.key }.joinToString(",") { (k, v) -> "$k=${canonical(v)}" } + "}"
        is kotlinx.serialization.json.JsonArray -> value.joinToString(",", "[", "]") { canonical(it) }
        else -> "null"
    }

    fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}
