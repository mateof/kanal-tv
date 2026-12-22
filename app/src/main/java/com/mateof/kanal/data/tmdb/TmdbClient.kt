package com.mateof.kanal.data.tmdb

import com.mateof.kanal.BuildConfig
import com.mateof.kanal.core.array
import com.mateof.kanal.core.asObject
import com.mateof.kanal.core.double
import com.mateof.kanal.core.firstStr
import com.mateof.kanal.core.int
import com.mateof.kanal.core.str
import com.mateof.kanal.data.net.HttpProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.Request
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class TmdbKind(val path: String) { MOVIE("movie"), TV("tv") }

data class TmdbPerson(val name: String, val role: String, val photo: String)

data class TmdbTitle(val id: Int, val kind: TmdbKind, val title: String, val year: Int?, val poster: String)

data class TmdbDetails(
    val id: Int,
    val kind: TmdbKind,
    val title: String,
    val overview: String,
    val backdrop: String,
    val poster: String,
    val rating: Double,
    val year: Int?,
    val genres: List<String>,
    val runtimeMinutes: Int,
    val trailerKey: String?,
    val cast: List<TmdbPerson>,
    val recommendations: List<TmdbTitle>
)

class TmdbException(message: String) : IOException(message)

@Singleton
class TmdbClient @Inject constructor(private val http: HttpProvider) {
    private val json = Json { ignoreUnknownKeys = true }

    suspend fun search(key: String, kind: TmdbKind, query: String, year: Int?, language: String): List<TmdbTitle> {
        val url = base(key, "search/${kind.path}", language)
            .addQueryParameter("query", query)
            .addQueryParameter("include_adult", "false")
            .apply {
                if (year != null) addQueryParameter(if (kind == TmdbKind.MOVIE) "year" else "first_air_date_year", "$year")
            }
            .build()
        return get(key, url).array("results").mapNotNull { it.asObject()?.let { obj -> titleOf(obj, kind) } }
    }

    suspend fun details(key: String, kind: TmdbKind, id: Int, language: String): TmdbDetails {
        val url = base(key, "${kind.path}/$id", language)
            .addQueryParameter("append_to_response", "videos,credits,recommendations")
            .addQueryParameter("include_video_language", "${language.substringBefore('-')},en,null")
            .build()
        return parseDetails(get(key, url), kind)
    }

    private fun base(key: String, path: String, language: String): HttpUrl.Builder {
        val builder = (BuildConfig.TMDB_API.trimEnd('/') + "/" + path).toHttpUrl().newBuilder()
            .addQueryParameter("language", language)
        if (!isBearer(key)) builder.addQueryParameter("api_key", key)
        return builder
    }

    private suspend fun get(key: String, url: HttpUrl): JsonObject = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).apply {
            if (isBearer(key)) header("Authorization", "Bearer $key")
            header("Accept", "application/json")
        }.build()
        http.client.newCall(request).execute().use { response ->
            if (response.code == 401) throw TmdbException("401")
            if (!response.isSuccessful) throw TmdbException("HTTP ${response.code}")
            json.parseToJsonElement(response.body?.string().orEmpty()).asObject() ?: throw TmdbException("json")
        }
    }

    companion object {
        fun isBearer(key: String) = key.length > 60

        fun image(path: String, size: String): String =
            if (path.isBlank()) "" else BuildConfig.TMDB_IMAGES.trimEnd('/') + "/" + size + "/" + path.trimStart('/')

        fun titleOf(obj: JsonObject, kind: TmdbKind): TmdbTitle? {
            val id = obj.int("id").takeIf { it > 0 } ?: return null
            return TmdbTitle(
                id = id,
                kind = kind,
                title = obj.firstStr("title", "name", "original_title", "original_name"),
                year = obj.firstStr("release_date", "first_air_date").take(4).toIntOrNull(),
                poster = image(obj.str("poster_path"), "w342")
            )
        }

        fun parseDetails(obj: JsonObject, kind: TmdbKind): TmdbDetails {
            val videos = obj["videos"].asObject()?.array("results").orEmpty().mapNotNull { it.asObject() }
                .filter { it.str("site").equals("YouTube", true) && it.str("key").isNotBlank() }
            val trailer = videos.sortedWith(
                compareByDescending<JsonObject> { it.str("type") == "Trailer" }
                    .thenByDescending { it.str("official") == "true" }
                    .thenByDescending { it.str("type") == "Teaser" }
            ).firstOrNull { it.str("type") in setOf("Trailer", "Teaser") }
            val cast = obj["credits"].asObject()?.array("cast").orEmpty().mapNotNull { it.asObject() }
                .take(16)
                .map { TmdbPerson(it.str("name"), it.str("character"), image(it.str("profile_path"), "w185")) }
                .filter { it.name.isNotBlank() }
            val recommendations = obj["recommendations"].asObject()?.array("results").orEmpty()
                .mapNotNull { it.asObject()?.let { item -> titleOf(item, kind) } }
            val runtime = obj.int("runtime").takeIf { it > 0 }
                ?: obj.array("episode_run_time").firstOrNull()?.toString()?.toIntOrNull()
                ?: 0
            return TmdbDetails(
                id = obj.int("id"),
                kind = kind,
                title = obj.firstStr("title", "name"),
                overview = obj.str("overview"),
                backdrop = image(obj.str("backdrop_path"), "w1280"),
                poster = image(obj.str("poster_path"), "w500"),
                rating = obj.double("vote_average"),
                year = obj.firstStr("release_date", "first_air_date").take(4).toIntOrNull(),
                genres = obj.array("genres").mapNotNull { it.asObject()?.str("name") }.filter { it.isNotBlank() },
                runtimeMinutes = runtime,
                trailerKey = trailer?.str("key"),
                cast = cast,
                recommendations = recommendations
            )
        }
    }
}
