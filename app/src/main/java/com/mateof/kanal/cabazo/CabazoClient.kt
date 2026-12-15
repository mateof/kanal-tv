package com.mateof.kanal.cabazo

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Minimal client for a Cabazo server: pairing a device, declaring the schema and
 * syncing. [token] is the device token from [pollDeviceToken]; it goes in the
 * Authorization header only and is never part of a url or an exception message.
 */
class CabazoClient(
    baseUrl: String,
    private val token: String? = null,
    private val http: OkHttpClient = defaultHttp()
) {
    val baseUrl: String = normalizeBaseUrl(baseUrl)

    private val json = Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true }

    fun withToken(token: String) = CabazoClient(baseUrl, token, http)

    /** Starts pairing: show [DeviceCode.userCode] and [DeviceCode.verificationUriComplete] to the person. */
    suspend fun requestDeviceCode(
        clientName: String,
        app: String? = null,
        scopes: List<String>? = null
    ): DeviceCode {
        val body = buildJsonObject {
            put("clientName", clientName)
            app?.let { put("app", it) }
            scopes?.let { list -> put("scopes", kotlinx.serialization.json.JsonArray(list.map { kotlinx.serialization.json.JsonPrimitive(it) })) }
        }
        return json.decodeFromString(post("/api/v1/device/code", body.toString()))
    }

    /**
     * Polls until the person approves (or denies) in the console. Honours the
     * server's interval and slows down when told to. Throws [CabazoException] with
     * code `expired_token` or `access_denied` when it will never succeed.
     */
    suspend fun pollDeviceToken(code: DeviceCode): DevicePairing {
        var interval = code.interval.coerceAtLeast(1) * 1000L
        val deadline = System.currentTimeMillis() + code.expiresIn * 1000L
        val body = buildJsonObject { put("deviceCode", code.deviceCode) }.toString()
        while (true) {
            delay(interval)
            try {
                return json.decodeFromString(post("/api/v1/device/token", body))
            } catch (e: CabazoException) {
                when (e.code) {
                    "authorization_pending" -> Unit
                    "slow_down" -> interval += 5_000
                    else -> throw e
                }
            }
            if (System.currentTimeMillis() > deadline) throw CabazoException(400, "expired_token", "The code expired")
        }
    }

    /** Sends the app's manifest; the server creates or migrates the database to match. */
    suspend fun ensureSchema(databaseId: String, manifest: JsonObject): SchemaResult {
        val body = buildJsonObject { put("manifest", manifest) }.toString()
        return json.decodeFromString(post("/api/v1/databases/${seg(databaseId)}/schema", body))
    }

    /** Pushes local changes and pulls everything after [since]. */
    suspend fun sync(
        databaseId: String,
        since: Long,
        push: List<PushItem> = emptyList(),
        limit: Int = 500,
        collections: List<String>? = null
    ): SyncResponse {
        val body = json.encodeToString(SyncRequest(since, push, limit, collections))
        return json.decodeFromString(post("/api/v1/db/${seg(databaseId)}/sync", body))
    }

    /** @return the document, or null when it does not exist (or is not visible). */
    suspend fun getDocument(databaseId: String, collection: String, id: String): RemoteDoc? = try {
        json.decodeFromString<RemoteDoc>(get("/api/v1/db/${seg(databaseId)}/collections/${seg(collection)}/docs/${seg(id)}"))
    } catch (e: CabazoException) {
        if (e.status == 404) null else throw e
    }

    private suspend fun get(path: String): String = execute(Request.Builder().url(baseUrl + path).get())

    private suspend fun post(path: String, body: String): String =
        execute(Request.Builder().url(baseUrl + path).post(body.toRequestBody(JSON)))

    private suspend fun execute(builder: Request.Builder): String = withContext(Dispatchers.IO) {
        token?.let { builder.header("Authorization", "Bearer $it") }
        builder.header("Accept", "application/json")
        http.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (response.isSuccessful) return@withContext text
            val error = runCatching { json.decodeFromString<ErrorBody>(text) }.getOrNull()
            throw CabazoException(
                response.code,
                error?.error ?: "http_${response.code}",
                error?.message?.takeIf { it.isNotBlank() } ?: "HTTP ${response.code}"
            )
        }
    }

    companion object {
        private val JSON = "application/json; charset=utf-8".toMediaType()

        fun defaultHttp(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()

        /** Accepts "nas.local:8090" as well as "https://nas.local/cabazo/". */
        fun normalizeBaseUrl(raw: String): String {
            var url = raw.trim().trimEnd('/')
            if (url.isEmpty()) throw IllegalArgumentException("Empty server address")
            if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) url = "http://$url"
            return url
        }

        private fun seg(value: String) = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

        /** True for failures worth retrying later (no network, server down). */
        fun isTransient(error: Throwable) = error is IOException || (error is CabazoException && error.status >= 500)
    }
}
