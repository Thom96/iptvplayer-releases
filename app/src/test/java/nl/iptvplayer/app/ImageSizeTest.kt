package nl.iptvplayer.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ImageSizeTest {
    private val base = "https://image.tmdb.org/t/p/"

    @Test
    fun picksSmallestWidthThatFits() {
        assertEquals("${base}w342/abc.jpg", ImageSize.tmdbForWidth("${base}w500/abc.jpg", 256))
        assertEquals("${base}w185/abc.jpg", ImageSize.tmdbForWidth("${base}original/abc.jpg", 180))
        assertEquals("${base}w780/abc.jpg", ImageSize.tmdbForWidth("${base}original/abc.jpg", 682))
    }

    @Test
    fun understandsCombinedSizes() {
        assertEquals("${base}w342/abc.jpg", ImageSize.tmdbForWidth("${base}w600_and_h900_bestv2/abc.jpg", 300))
    }

    @Test
    fun fetchesSmallImagesLargerSoTheyAreSharp() {
        // An episode still of 300 px on a card of 520 px would be blurred.
        assertEquals("${base}w780/abc.jpg", ImageSize.tmdbForWidth("${base}w300/abc.jpg", 520))
        assertEquals("${base}w1280/abc.jpg", ImageSize.tmdbForWidth("${base}w500/abc.jpg", 1200))
        assertEquals("${base}w1280/abc.jpg", ImageSize.tmdbForWidth("${base}w780/abc.jpg", 1536))
        assertNull(ImageSize.tmdbForWidth("${base}w342/abc.jpg", 300))
        assertNull(ImageSize.tmdbForWidth("${base}original/abc.jpg", 1536))
    }

    @Test
    fun leavesOtherUrlsAlone() {
        assertNull(ImageSize.tmdbForWidth("https://picsum.photos/seed/p1/300/450", 200))
        assertNull(ImageSize.tmdbForWidth("http://provider.example/logo.png", 200))
        assertNull(ImageSize.tmdbForWidth("${base}w500/abc.jpg", 0))
    }
}
