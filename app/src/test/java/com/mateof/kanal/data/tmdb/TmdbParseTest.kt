package com.mateof.kanal.data.tmdb

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TmdbParseTest {

    private val movie = """
        {
          "id": 603, "title": "Matrix", "overview": "Neo.", "backdrop_path": "/bd.jpg", "poster_path": "/p.jpg",
          "vote_average": 8.2, "release_date": "1999-03-30", "runtime": 136,
          "genres": [{"id": 28, "name": "Acción"}, {"id": 878, "name": "Ciencia ficción"}],
          "videos": {"results": [
            {"site": "YouTube", "type": "Featurette", "key": "feat"},
            {"site": "Vimeo", "type": "Trailer", "key": "vimeo"},
            {"site": "YouTube", "type": "Teaser", "key": "teaser", "official": true},
            {"site": "YouTube", "type": "Trailer", "key": "trailer", "official": true}
          ]},
          "credits": {"cast": [
            {"name": "Keanu Reeves", "character": "Neo", "profile_path": "/k.jpg"},
            {"name": "", "character": "Nobody"},
            {"name": "Carrie-Anne Moss", "character": "Trinity", "profile_path": null}
          ]},
          "recommendations": {"results": [
            {"id": 604, "title": "Matrix Reloaded", "release_date": "2003-05-15", "poster_path": "/r.jpg"},
            {"id": 0, "title": "broken"}
          ]}
        }
    """.trimIndent()

    @Test
    fun readsWhatTheDetailPageNeeds() {
        val details = TmdbClient.parseDetails(Json.parseToJsonElement(movie).jsonObject, TmdbKind.MOVIE)
        assertEquals("Matrix", details.title)
        assertEquals(1999, details.year)
        assertEquals(136, details.runtimeMinutes)
        assertEquals(listOf("Acción", "Ciencia ficción"), details.genres)
        assertEquals("trailer", details.trailerKey)
        assertEquals(listOf("Keanu Reeves", "Carrie-Anne Moss"), details.cast.map { it.name })
        assertTrue(details.cast[0].photo.endsWith("/w185/k.jpg"))
        assertEquals("", details.cast[1].photo)
        assertTrue(details.backdrop.endsWith("/w1280/bd.jpg"))
        assertEquals(listOf(604), details.recommendations.map { it.id })
        assertEquals(2003, details.recommendations[0].year)
    }

    @Test
    fun seriesRuntimeComesFromEpisodeRunTime() {
        val tv = """{"id": 1, "name": "Serie", "first_air_date": "2019-01-01", "episode_run_time": [42]}"""
        val details = TmdbClient.parseDetails(Json.parseToJsonElement(tv).jsonObject, TmdbKind.TV)
        assertEquals("Serie", details.title)
        assertEquals(2019, details.year)
        assertEquals(42, details.runtimeMinutes)
        assertEquals(null, details.trailerKey)
    }

    @Test
    fun tellsBearerTokensFromApiKeys() {
        assertEquals(false, TmdbClient.isBearer("0123456789abcdef0123456789abcdef"))
        assertEquals(true, TmdbClient.isBearer("eyJ" + "a".repeat(200)))
    }
}
