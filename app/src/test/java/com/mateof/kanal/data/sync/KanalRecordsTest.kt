package com.mateof.kanal.data.sync

import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.model.HistoryItem
import com.mateof.kanal.data.prefs.ChannelSort
import com.mateof.kanal.data.prefs.Settings
import com.mateof.kanal.link.SourceKey
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KanalRecordsTest {
    private val account = SourceKey("XTREAM", "http://panel.example:8080", "ana")
    private val hash = KanalRecords.sourceHash(account)
    private val settings = SyncedSettings.of(Settings())

    private fun state(
        favorites: Set<String> = emptySet(),
        history: List<HistoryItem> = emptyList(),
        hidden: Set<String> = emptySet()
    ) = LocalState(favorites, history, hidden, emptySet(), settings)

    @Test
    fun accountHashIgnoresThePasswordAndIsStable() {
        assertEquals(hash, KanalRecords.sourceHash(SourceKey("XTREAM", "http://panel.example:8080/", "ana")))
        assertNotEquals(hash, KanalRecords.sourceHash(account.copy(username = "bruno")))
        assertEquals(32, hash.length)
    }

    @Test
    fun sameFavouriteGivesTheSameIdOnEveryDeviceButNotForAnotherPerson() {
        val onPhone = KanalRecords.records("u1", state(favorites = setOf("LIVE:phone-src:42")), mapOf("phone-src" to hash))
        val onTv = KanalRecords.records("u1", state(favorites = setOf("LIVE:tv-src:42")), mapOf("tv-src" to hash))
        val other = KanalRecords.records("u2", state(favorites = setOf("LIVE:tv-src:42")), mapOf("tv-src" to hash))
        val fav = { m: Map<String, LocalRecord> -> m.values.first { it.collection == KanalRecords.FAVORITES } }
        assertEquals(fav(onPhone).id, fav(onTv).id)
        assertNotEquals(fav(onTv).id, fav(other).id)
        assertTrue(fav(onTv).id.startsWith("u1:"))
        assertEquals(fav(onPhone).data, fav(onTv).data)
    }

    @Test
    fun itemsOfAnAccountThatIsNotHereAreLeftOut() {
        val records = KanalRecords.records("u1", state(favorites = setOf("LIVE:gone:1")), mapOf("src" to hash))
        assertTrue(records.values.none { it.collection == KanalRecords.FAVORITES })
        // Settings are always there.
        assertTrue(records.values.any { it.collection == KanalRecords.SETTINGS })
    }

    @Test
    fun diffFindsNewChangedAndRemovedRecords() {
        val hashes = mapOf("src" to hash)
        val before = KanalRecords.records("u1", state(favorites = setOf("LIVE:src:1", "LIVE:src:2")), hashes)
        val shadow = before.mapValues { KanalRecords.hashOf(it.value.data) }
        val (none, gone0) = KanalRecords.diff(before, shadow)
        assertTrue(none.isEmpty() && gone0.isEmpty())

        val after = KanalRecords.records("u1", state(favorites = setOf("LIVE:src:2", "MOVIE:src:9")), hashes)
        val (changed, removed) = KanalRecords.diff(after, shadow)
        assertEquals(listOf("9"), changed.map { it.data["itemId"].toString().trim('"') })
        assertEquals(1, removed.size)
        assertEquals(before.values.first { it.localKeys == listOf("LIVE:src:1") }.key, removed.single())
    }

    @Test
    fun remoteFavouriteLandsOnEveryLocalCopyOfTheAccount() {
        val edits = SyncEdits()
        val data = KanalRecords.favoriteData(hash, "SERIES", "77")
        val stored = KanalRecords.applyRemote(
            KanalRecords.FAVORITES, "u1:x", false, data, emptyMap(), mapOf(hash to listOf("a", "b")), settings, edits
        )
        assertEquals(setOf("SERIES:a:77", "SERIES:b:77"), edits.addFavorites)
        assertEquals(KanalRecords.hashOf(data), KanalRecords.hashOf(stored!!))
    }

    @Test
    fun remoteRecordOfAnUnknownAccountIsIgnored() {
        val edits = SyncEdits()
        val stored = KanalRecords.applyRemote(
            KanalRecords.FAVORITES, "u1:x", false, KanalRecords.favoriteData("other", "LIVE", "1"), emptyMap(), mapOf(hash to listOf("a")), settings, edits
        )
        assertNull(stored)
        assertTrue(edits.isEmpty)
    }

    @Test
    fun tombstoneRemovesWhatTheRecordStoodFor() {
        val current = KanalRecords.records("u1", state(hidden = setOf("src:55")), mapOf("src" to hash))
        val hidden = current.values.first { it.collection == KanalRecords.HIDDEN }
        val edits = SyncEdits()
        KanalRecords.applyRemote(KanalRecords.HIDDEN, hidden.id, true, buildJsonObject { }, current, emptyMap(), settings, edits)
        assertEquals(setOf("src:55"), edits.removeHiddenChannels)
    }

    @Test
    fun historyRoundTripsWithoutLosingTheResumePoint() {
        val item = HistoryItem("src", ContentKind.MOVIE, "9", "Peli", positionMs = 61_000, durationMs = 5_400_000, playedAt = 1_700_000_000_000)
        val record = KanalRecords.records("u1", state(history = listOf(item)), mapOf("src" to hash)).values.first { it.collection == KanalRecords.HISTORY }
        assertEquals(item.playedAt, record.updatedAt)
        val edits = SyncEdits()
        val stored = KanalRecords.applyRemote(KanalRecords.HISTORY, record.id, false, record.data, emptyMap(), mapOf(hash to listOf("src")), settings, edits)
        assertEquals(item, edits.upsertHistory.single())
        // What the shadow remembers matches what the device will produce: no echo.
        assertEquals(KanalRecords.hashOf(record.data), KanalRecords.hashOf(stored!!))
    }

    @Test
    fun remoteSettingsKeepWhatTheyDoNotMention() {
        val edits = SyncEdits()
        val partial = buildJsonObject { put("channelSort", "NAME"); put("bogus", 1) }
        KanalRecords.applyRemote(KanalRecords.SETTINGS, "u1:settings", false, partial, emptyMap(), emptyMap(), settings, edits)
        assertEquals(ChannelSort.NAME, edits.settings!!.channelSort)
        assertEquals(settings.subtitleSize, edits.settings!!.subtitleSize)
    }

    @Test
    fun hashIgnoresKeyOrder() {
        val a = buildJsonObject { put("a", 1); put("b", "x") }
        val b = buildJsonObject { put("b", "x"); put("a", 1) }
        assertEquals(KanalRecords.hashOf(a), KanalRecords.hashOf(b))
        assertFalse(KanalRecords.hashOf(a) == KanalRecords.hashOf(buildJsonObject { put("a", "1"); put("b", "x") }))
    }
}
