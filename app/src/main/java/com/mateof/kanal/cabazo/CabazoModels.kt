package com.mateof.kanal.cabazo

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/**
 * Wire types of a Cabazo server (self-hosted document database). Nothing here knows
 * about the app using it: the same files make up the standalone Kotlin SDK.
 */

@Serializable
data class DeviceCode(
    val deviceCode: String,
    val userCode: String,
    val verificationUri: String,
    val verificationUriComplete: String,
    val expiresIn: Int,
    val interval: Int
)

@Serializable
data class CabazoUser(val id: String, val username: String, val name: String)

@Serializable
data class CabazoDatabase(
    val id: String,
    val name: String,
    val slug: String = "",
    val schemaVersion: Int = 0,
    val projectId: String = "",
    val projectName: String = ""
)

/** What the device keeps after pairing. [token] is a credential: never log it. */
@Serializable
data class DevicePairing(
    val token: String,
    val tokenId: String,
    val scopes: List<String> = emptyList(),
    val user: CabazoUser,
    val database: CabazoDatabase
) {
    override fun toString() = "DevicePairing(user=${user.username}, database=${database.name}, token=***)"
}

@Serializable
data class SchemaResult(
    /** created, applied, unchanged, outdated, pending or preview. */
    val status: String,
    val version: Int,
    val changeId: String? = null,
    val signed: Boolean = false
) {
    val isPending get() = status == "pending"
}

@Serializable
data class PushItem(
    val collection: String,
    val id: String,
    /** upsert, merge or delete. */
    val op: String,
    val data: JsonObject? = null,
    val updatedAt: Long
)

@Serializable
data class PushResult(
    val collection: String,
    val id: String,
    /** ok, stale (the server has a newer write) or rejected. */
    val status: String,
    val version: Int? = null,
    val reason: String? = null
)

@Serializable
data class RemoteDoc(
    val id: String,
    val owner: String,
    val version: Int,
    val createdAt: Long,
    val updatedAt: Long,
    val deleted: Boolean = false,
    val data: JsonObject = JsonObject(emptyMap()),
    /** Only in sync responses. */
    val collection: String = "",
    val seq: Long = 0
)

@Serializable
data class SyncResponse(
    val cursor: Long,
    /** The server dropped history older than [SyncRequest.since]: start again from 0. */
    val reset: Boolean = false,
    val hasMore: Boolean = false,
    val applied: List<PushResult> = emptyList(),
    val changes: List<RemoteDoc> = emptyList(),
    val schemaVersion: Int = 0
)

@Serializable
internal data class SyncRequest(
    val since: Long,
    val push: List<PushItem>,
    val limit: Int,
    val collections: List<String>? = null
)

@Serializable
internal data class ErrorBody(
    val error: String = "error",
    val message: String = "",
    @SerialName("details") val details: kotlinx.serialization.json.JsonElement? = null
)

/** A refusal from the server, with its machine code ("authorization_pending", "invalid_token"…). */
class CabazoException(val status: Int, val code: String, message: String) : Exception(message.ifBlank { code }) {
    /** The device token no longer works (revoked, expired or user disabled). */
    val isUnauthorized get() = status == 401
}
