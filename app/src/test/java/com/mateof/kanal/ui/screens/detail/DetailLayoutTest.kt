package com.mateof.kanal.ui.screens.detail

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.captureRoboImage
import com.mateof.kanal.R
import com.mateof.kanal.data.db.MovieEntity
import com.mateof.kanal.data.model.ContentKind
import com.mateof.kanal.data.tmdb.SimilarItem
import com.mateof.kanal.data.tmdb.TmdbDetails
import com.mateof.kanal.data.tmdb.TmdbExtras
import com.mateof.kanal.data.tmdb.TmdbKind
import com.mateof.kanal.data.tmdb.TmdbPerson
import com.mateof.kanal.ui.theme.KanalTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = Application::class, sdk = [34], qualifiers = "w960dp-h540dp-land-xhdpi")
class DetailLayoutTest {

    @get:Rule
    val compose = createComposeRule()

    private val context get() = ApplicationProvider.getApplicationContext<Application>()

    private val movie = MovieEntity(
        sourceId = "s",
        streamId = "1",
        name = "ES| Una película con un título bastante largo para comprobar el ajuste (2024) [MULTI-SUB]",
        sortName = "una pelicula"
    )

    private val extras = TmdbExtras(
        details = TmdbDetails(
            id = 1, kind = TmdbKind.MOVIE, title = "Una película", overview = "", backdrop = "", poster = "",
            rating = 7.4, year = 2024, genres = listOf("Drama"), runtimeMinutes = 128, trailerKey = "abc",
            cast = (1..10).map { TmdbPerson("Actor $it", "Papel $it", "") },
            recommendations = emptyList()
        ),
        similar = (1..8).map { SimilarItem(ContentKind.MOVIE, "$it", "Parecida $it", "") }
    )

    private val state = MovieDetailState(
        movie = movie,
        plot = "Argumento ".repeat(80),
        cast = "Actor 1, Actor 2, Actor 3, Actor 4",
        director = "Alguien",
        genre = "Drama, Thriller, Ciencia ficción",
        releaseDate = "2024-01-01",
        durationSecs = 7680,
        rating = 7.4,
        isFavorite = false,
        resumeMs = 3_600_000,
        tmdb = extras,
        loading = false
    )

    @Test
    fun movieActionsAreReachableOnATelevision() {
        compose.setContent {
            KanalTheme {
                MovieDetailContent(
                    state = state,
                    compact = false,
                    downloadLabel = context.getString(R.string.download_action),
                    message = null,
                    onPlay = {}, onToggleFavorite = {}, onBack = {}, onCast = {}, onDownload = {},
                    onTrailer = {},
                    onOpenSimilar = { _, _ -> }
                )
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/movie_detail_tv.png")
        val labels = listOf(
            R.string.detail_add_favorite,
            R.string.detail_trailer,
            R.string.cast_send,
            R.string.download_action,
            R.string.common_back
        ).map(context::getString)
        labels.forEach { assertReachable(it, widthDp = 960) }
    }

    @Test
    fun seriesActionsWrapInsideTheirColumn() {
        compose.setContent {
            KanalTheme {
                Box(Modifier.width(400.dp).fillMaxHeight()) {
                    DetailActions(
                        compact = false,
                        playLabel = null,
                        playFocus = null,
                        onPlay = {},
                        isFavorite = true,
                        onToggleFavorite = {},
                        onBack = {},
                        onTrailer = {},
                        downloadLabel = context.getString(R.string.download_action_season),
                        onDownload = {}
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/series_actions_column.png")
        listOf(R.string.detail_in_favorites, R.string.detail_trailer, R.string.download_action_season, R.string.common_back)
            .map(context::getString)
            .forEach { assertReachable(it, widthDp = 400) }
    }

    private fun assertReachable(label: String, widthDp: Int) {
        val nodes = compose.onAllNodesWithText(label, useUnmergedTree = true).fetchSemanticsNodes()
        assertTrue("«$label» is not on screen at all", nodes.isNotEmpty())
        val node = nodes.first()
        val density = context.resources.displayMetrics.density
        val right = node.boundsInRoot.right / density
        val left = node.boundsInRoot.left / density
        assertTrue("«$label» starts off the left edge ($left dp)", left >= 0f)
        assertTrue("«$label» runs past the right edge ($right dp > $widthDp dp)", right <= widthDp + 0.5f)
        assertTrue("«$label» is not inside anything focusable", focusableAncestor(node))
    }

    private fun focusableAncestor(node: SemanticsNode): Boolean {
        var current: SemanticsNode? = node
        while (current != null) {
            if (current.config.getOrNull(SemanticsProperties.Focused) != null) return true
            current = current.parent
        }
        return false
    }
}
