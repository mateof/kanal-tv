package com.mateof.kanal.launcher

import android.app.Application
import com.mateof.kanal.data.model.ContentKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [34])
class DeepLinkTest {

    @Test
    fun detailLinksRoundTrip() {
        val parsed = DeepLink.parse(DeepLink.detail(ContentKind.SERIES, "src 1", "42:a"))
        assertEquals(ParsedLink(LinkTarget.Detail(ContentKind.SERIES, "42:a"), "src 1"), parsed)
    }

    @Test
    fun playLinksRoundTrip() {
        val parsed = DeepLink.parse(DeepLink.play(ContentKind.MOVIE, "s", "77"))
        assertEquals(ParsedLink(LinkTarget.Play(ContentKind.MOVIE, "77"), "s"), parsed)
    }

    @Test
    fun ignoresOtherSchemesAndJunk() {
        assertNull(DeepLink.parse(android.net.Uri.parse("https://example.com/movie/1")))
        assertNull(DeepLink.parse(android.net.Uri.parse("kanal://play/NOPE/1")))
        assertEquals(LinkTarget.Favorites, DeepLink.parse(android.net.Uri.parse("kanal://open/favorites"))?.target)
    }
}
