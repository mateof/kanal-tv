package com.mateof.kanal.data.sync

import android.content.Context
import com.mateof.kanal.cabazo.CabazoClient
import com.mateof.kanal.cabazo.CabazoException
import com.mateof.kanal.cabazo.DeviceCode
import com.mateof.kanal.cabazo.PushItem
import com.mateof.kanal.cabazo.RemoteDoc
import com.mateof.kanal.core.log.Klog
import com.mateof.kanal.data.prefs.AppPreferences
import com.mateof.kanal.link.DeviceIdentity
import com.mateof.kanal.link.LinkReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

sealed interface Pairing {
    data object Idle : Pairing
    data object Requesting : Pairing
    data class Waiting(val code: DeviceCode) : Pairing
    data class Failed(val error: String) : Pairing
}

data class SyncStatus(
    val snapshot: SyncSnapshot? = null,
    val pairing: Pairing = Pairing.Idle,
    val syncing: Boolean = false,
    val pending: Int = 0
)

/**
 * Optional sync of favourites, history, hidden channels and personal settings with a
 * Cabazo server. The preferences stay the source of truth: the engine compares
 * them with what was last agreed with the server (the shadow), pushes the
 * difference, pulls what changed elsewhere and writes it back. Nothing in the app
 * calls it when a favourite changes; it watches the preferences instead.
 *
 * Without a link it does nothing at all.
 */
@OptIn(FlowPreview::class)
@Singleton
class CabazoSync @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: AppPreferences,
    private val store: SyncStore,
    private val identity: DeviceIdentity
) {
    private enum class Reason { APP, LOCAL, MANUAL, PERIODIC }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutex = Mutex()
    private val http = CabazoClient.defaultHttp()
    private val json = Json { ignoreUnknownKeys = true }

    private val pairing = MutableStateFlow<Pairing>(Pairing.Idle)
    private val syncing = MutableStateFlow(false)
    private val pending = MutableStateFlow(0)
    private var pairingJob: Job? = null
    private var attached = false

    val status: StateFlow<SyncStatus> = combine(store.snapshot, pairing, syncing, pending) { snap, pair, busy, count ->
        SyncStatus(snap, pair, busy, if (snap.link == null) 0 else count)
    }.stateIn(scope, SharingStarted.Eagerly, SyncStatus())

    private val localState = combine(
        prefs.mainFavorites,
        prefs.mainHistory,
        prefs.hiddenChannels,
        prefs.hiddenCategories,
        prefs.settings.map { SyncedSettings.of(it) }
    ) { fav, hist, ch, cat, set -> LocalState(fav, hist, ch, cat, set) }

    /** Called once by the application with whether any screen is showing. */
    fun attach(foreground: StateFlow<Boolean>) {
        if (attached) return
        attached = true
        scope.launch {
            combine(localState, prefs.sources, store.snapshot) { state, sources, snap -> Triple(state, sources, snap) }
                .collect { (state, sources, snap) ->
                    val link = snap.link ?: return@collect
                    val hashes = sources.associate { it.id to KanalRecords.sourceHash(LinkReceiver.keyOf(it)) }
                    val (changed, removed) = KanalRecords.diff(KanalRecords.records(link.userId, state, hashes), snap.shadow)
                    pending.value = changed.size + removed.size
                }
        }
        scope.launch {
            combine(localState, prefs.sources) { a, b -> a to b }
                .debounce(LOCAL_DEBOUNCE_MS)
                .collect { if (foreground.value) request(Reason.LOCAL) }
        }
        scope.launch {
            foreground.collectLatest { shown ->
                if (!shown) return@collectLatest
                request(Reason.APP)
                while (true) {
                    delay(PERIOD_MS)
                    request(Reason.PERIODIC)
                }
            }
        }
    }

    fun syncNow() = request(Reason.MANUAL)

    private fun request(reason: Reason) {
        scope.launch { run(reason) }
    }

    // ----------------------------------------------------------------- pairing

    fun startPairing(serverInput: String) {
        pairingJob?.cancel()
        pairingJob = scope.launch {
            val url = runCatching { CabazoClient.normalizeBaseUrl(serverInput) }.getOrNull()
            if (url == null) {
                pairing.value = Pairing.Failed("invalid_url")
                return@launch
            }
            store.setServer(url)
            pairing.value = Pairing.Requesting
            try {
                val client = CabazoClient(url, null, http)
                val code = client.requestDeviceCode(identity.name(), APP_ID)
                pairing.value = Pairing.Waiting(code)
                val result = client.pollDeviceToken(code)
                store.saveLink(
                    SyncLink(
                        server = url,
                        token = result.token,
                        databaseId = result.database.id,
                        databaseName = result.database.name,
                        projectName = result.database.projectName,
                        userId = result.user.id,
                        userName = result.user.name.ifBlank { result.user.username }
                    )
                )
                pairing.value = Pairing.Idle
                Klog.i(TAG, "Vinculado con $url como ${result.user.username}, base de datos «${result.database.name}»")
                run(Reason.MANUAL)
            } catch (e: CancellationException) {
                pairing.value = Pairing.Idle
                throw e
            } catch (e: CabazoException) {
                Klog.w(TAG, "No se pudo vincular: ${e.code}")
                pairing.value = Pairing.Failed(e.code)
            } catch (e: IOException) {
                Klog.w(TAG, "No se pudo vincular: sin conexión con $url", e)
                pairing.value = Pairing.Failed("offline")
            }
        }
    }

    fun cancelPairing() {
        pairingJob?.cancel()
        pairingJob = null
        pairing.value = Pairing.Idle
    }

    /** Stops syncing. What is on the device stays; what is on the server too. */
    fun unlink() {
        scope.launch {
            mutex.withLock { store.clearLink() }
            pending.value = 0
            Klog.i(TAG, "Desvinculado")
        }
    }

    // -------------------------------------------------------------------- sync

    private fun manifest(): JsonObject =
        context.assets.open(MANIFEST).bufferedReader().use { json.parseToJsonElement(it.readText()).jsonObject }

    private suspend fun readLocal() = localState.first()

    private suspend fun run(reason: Reason) = mutex.withLock {
        val snap = store.now()
        val link = snap.link ?: return@withLock
        syncing.value = true
        var warning: String? = null
        try {
            val client = CabazoClient(link.server, link.token, http)
            val db = link.databaseId

            val manifest = manifest()
            val version = manifest["version"]!!.jsonPrimitive.int
            if (snap.schemaVersion < version) {
                val result = client.ensureSchema(db, manifest)
                if (result.isPending) warning = "schema_pending"
                else store.setSchemaVersion(version)
                Klog.i(TAG, "Esquema v$version: ${result.status}")
            }

            val sources = prefs.sources.first()
            val hashes = sources.associate { it.id to KanalRecords.sourceHash(LinkReceiver.keyOf(it)) }
            val byHash = hashes.entries.groupBy({ it.value }, { it.key })
            val mark = KanalRecords.sha256(byHash.keys.sorted().joinToString(","))
            // A new account on the device may have records waiting on the server.
            var cursor = if (mark != snap.sourcesMark) 0L else snap.cursor
            val shadow = snap.shadow.toMutableMap()
            var rejected = 0
            var pulled = 0

            suspend fun apply(changes: List<RemoteDoc>) {
                if (changes.isEmpty()) return
                val current = KanalRecords.records(link.userId, readLocal(), hashes)
                val settingsNow = SyncedSettings.of(prefs.settings.first())
                val edits = SyncEdits()
                for (doc in changes) {
                    // Rules may let other people's documents through; they are not ours to mirror.
                    if (doc.owner != link.userId) continue
                    val key = recordKey(doc.collection, doc.id)
                    val stored = KanalRecords.applyRemote(doc.collection, doc.id, doc.deleted, doc.data, current, byHash, settingsNow, edits)
                    when {
                        stored != null -> shadow[key] = KanalRecords.hashOf(stored)
                        doc.deleted -> shadow.remove(key)
                    }
                    pulled++
                }
                prefs.applySyncEdits(edits)
            }

            if (shadow.isEmpty() && cursor == 0L) {
                // First contact: take what the server has before offering anything,
                // so a new device's defaults do not overwrite the person's settings.
                do {
                    val response = client.sync(db, cursor)
                    apply(response.changes)
                    cursor = response.cursor
                } while (response.hasMore)
                store.saveProgress(cursor, shadow, mark)
            }

            for (round in 0 until MAX_ROUNDS) {
                val (changed, removed) = KanalRecords.diff(KanalRecords.records(link.userId, readLocal(), hashes), shadow)
                if (reason == Reason.LOCAL && round == 0 && changed.isEmpty() && removed.isEmpty()) return@withLock
                val now = System.currentTimeMillis()
                val upserts = changed.take(PUSH_BATCH)
                val deletes = removed.take(PUSH_BATCH - upserts.size)
                val push = upserts.map { PushItem(it.collection, it.id, "upsert", it.data, it.updatedAt ?: now) } +
                    deletes.map { key ->
                        PushItem(key.substringBefore('/'), key.substringAfter('/'), "delete", null, now)
                    }
                val response = client.sync(db, cursor, push)
                if (response.reset) {
                    cursor = 0L
                    continue
                }
                val sent = push.associateBy { recordKey(it.collection, it.id) }
                for (result in response.applied) {
                    val key = recordKey(result.collection, result.id)
                    val item = sent[key] ?: continue
                    when (result.status) {
                        "ok" -> if (item.op == "delete") shadow.remove(key) else shadow[key] = KanalRecords.hashOf(item.data!!)
                        "stale" -> {
                            // Someone wrote it later elsewhere: take theirs.
                            val remote = client.getDocument(db, result.collection, result.id)
                            if (remote != null) apply(listOf(remote.copy(collection = result.collection)))
                            else shadow.remove(key)
                        }
                        else -> {
                            // The server will keep refusing it; agree to disagree instead of retrying forever.
                            rejected++
                            Klog.w(TAG, "Cambio rechazado en ${result.collection}: ${result.reason}")
                            if (item.op == "delete") shadow.remove(key) else shadow[key] = KanalRecords.hashOf(item.data!!)
                        }
                    }
                }
                apply(response.changes)
                cursor = response.cursor
                store.saveProgress(cursor, shadow, mark)
                if (!response.hasMore && push.size == changed.size + removed.size) break
            }
            if (rejected > 0 && warning == null) warning = "rejected:$rejected"
            Klog.d(TAG, "Sincronizado (${reason.name.lowercase()}): $pulled cambios recibidos")
            store.finished(System.currentTimeMillis(), warning)
        } catch (e: CancellationException) {
            throw e
        } catch (e: CabazoException) {
            Klog.w(TAG, "La sincronización falló: ${e.code} (${e.status})")
            store.finished(0, if (e.isUnauthorized) "unauthorized" else "server:${e.message}")
        } catch (e: IOException) {
            Klog.w(TAG, "La sincronización falló: sin conexión con el servidor")
            store.finished(0, "offline")
        } catch (e: Exception) {
            Klog.e(TAG, "La sincronización falló", e)
            store.finished(0, "error:${e.message}")
        } finally {
            syncing.value = false
        }
    }

    companion object {
        const val APP_ID = "kanal"
        private const val TAG = "Cabazo"
        private const val MANIFEST = "cabazo/kanal.manifest.json"
        private const val LOCAL_DEBOUNCE_MS = 3_000L
        private const val PERIOD_MS = 5 * 60_000L
        private const val PUSH_BATCH = 400
        private const val MAX_ROUNDS = 20
    }
}
