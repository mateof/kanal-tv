package com.mateof.kanal.data.sync

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.syncStore: DataStore<Preferences> by preferencesDataStore(name = "cabazo_sync")

/** The link to a Cabazo server. [token] is a credential: it never goes to the log. */
data class SyncLink(
    val server: String,
    val token: String,
    val databaseId: String,
    val databaseName: String,
    val projectName: String,
    val userId: String,
    val userName: String
)

data class SyncSnapshot(
    val server: String,
    val link: SyncLink?,
    val cursor: Long,
    /** Record key → content hash of what the server and this device last agreed on. */
    val shadow: Map<String, String>,
    val sourcesMark: String,
    val schemaVersion: Int,
    val lastSyncAt: Long,
    val lastError: String?
)

/**
 * Its own file, apart from the app's preferences: unlinking clears all of it in
 * one go and can never touch favourites or history.
 */
@Singleton
class SyncStore @Inject constructor(@ApplicationContext private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true }

    private object Keys {
        val SERVER = stringPreferencesKey("server")
        val TOKEN = stringPreferencesKey("token")
        val DATABASE_ID = stringPreferencesKey("database_id")
        val DATABASE_NAME = stringPreferencesKey("database_name")
        val PROJECT_NAME = stringPreferencesKey("project_name")
        val USER_ID = stringPreferencesKey("user_id")
        val USER_NAME = stringPreferencesKey("user_name")
        val CURSOR = longPreferencesKey("cursor")
        val SHADOW = stringPreferencesKey("shadow")
        val SOURCES_MARK = stringPreferencesKey("sources_mark")
        val SCHEMA_VERSION = longPreferencesKey("schema_version")
        val LAST_SYNC = longPreferencesKey("last_sync")
        val LAST_ERROR = stringPreferencesKey("last_error")
    }

    val snapshot: Flow<SyncSnapshot> = context.syncStore.data.map { p ->
        val token = p[Keys.TOKEN]
        val link = if (token.isNullOrBlank() || p[Keys.DATABASE_ID].isNullOrBlank()) null else SyncLink(
            server = p[Keys.SERVER].orEmpty(),
            token = token,
            databaseId = p[Keys.DATABASE_ID].orEmpty(),
            databaseName = p[Keys.DATABASE_NAME].orEmpty(),
            projectName = p[Keys.PROJECT_NAME].orEmpty(),
            userId = p[Keys.USER_ID].orEmpty(),
            userName = p[Keys.USER_NAME].orEmpty()
        )
        SyncSnapshot(
            server = p[Keys.SERVER].orEmpty(),
            link = link,
            cursor = p[Keys.CURSOR] ?: 0L,
            shadow = p[Keys.SHADOW]?.let { runCatching { json.decodeFromString<Map<String, String>>(it) }.getOrNull() } ?: emptyMap(),
            sourcesMark = p[Keys.SOURCES_MARK].orEmpty(),
            schemaVersion = (p[Keys.SCHEMA_VERSION] ?: 0L).toInt(),
            lastSyncAt = p[Keys.LAST_SYNC] ?: 0L,
            lastError = p[Keys.LAST_ERROR]
        )
    }

    suspend fun now(): SyncSnapshot = snapshot.first()

    suspend fun setServer(url: String) = context.syncStore.edit { it[Keys.SERVER] = url }

    suspend fun saveLink(link: SyncLink) = context.syncStore.edit { p ->
        p[Keys.SERVER] = link.server
        p[Keys.TOKEN] = link.token
        p[Keys.DATABASE_ID] = link.databaseId
        p[Keys.DATABASE_NAME] = link.databaseName
        p[Keys.PROJECT_NAME] = link.projectName
        p[Keys.USER_ID] = link.userId
        p[Keys.USER_NAME] = link.userName
        p[Keys.CURSOR] = 0L
        p[Keys.SHADOW] = "{}"
        p.remove(Keys.SOURCES_MARK)
        p.remove(Keys.SCHEMA_VERSION)
        p.remove(Keys.LAST_SYNC)
        p.remove(Keys.LAST_ERROR)
    }

    /** Forgets the server's link but keeps the address, for linking again. */
    suspend fun clearLink() = context.syncStore.edit { p ->
        val server = p[Keys.SERVER]
        p.clear()
        if (server != null) p[Keys.SERVER] = server
    }

    suspend fun saveProgress(cursor: Long, shadow: Map<String, String>, sourcesMark: String) = context.syncStore.edit { p ->
        p[Keys.CURSOR] = cursor
        p[Keys.SHADOW] = json.encodeToString(shadow)
        p[Keys.SOURCES_MARK] = sourcesMark
    }

    suspend fun setSchemaVersion(version: Int) = context.syncStore.edit { it[Keys.SCHEMA_VERSION] = version.toLong() }

    suspend fun finished(at: Long, error: String?) = context.syncStore.edit { p ->
        if (error == null) {
            p[Keys.LAST_SYNC] = at
            p.remove(Keys.LAST_ERROR)
        } else p[Keys.LAST_ERROR] = error
    }
}
