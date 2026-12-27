package nl.iptvplayer.app.player

import androidx.media3.common.util.UnstableApi
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@UnstableApi
class FrameRateMatcherTest {
    @Test
    fun europeanTvFitsFiftyHertzButNotSixty() {
        assertTrue(FrameRateMatcher.isMultiple(50f, 25f))
        assertTrue(FrameRateMatcher.isMultiple(50f, 50f))
        assertFalse(FrameRateMatcher.isMultiple(60f, 25f))
        assertFalse(FrameRateMatcher.isMultiple(60f, 50f))
    }

    @Test
    fun filmAndAmericanRates() {
        assertTrue(FrameRateMatcher.isMultiple(23.976f, 23.976f))
        assertTrue(FrameRateMatcher.isMultiple(59.94f, 29.97f))
        assertFalse(FrameRateMatcher.isMultiple(50f, 29.97f))
    }
}
