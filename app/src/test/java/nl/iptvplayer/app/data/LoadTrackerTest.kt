package nl.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LoadTrackerTest {
    private val seen = ArrayList<LoadProgress>()
    private val tracker = LoadTracker(downloading = true) { seen += it }

    @Test
    fun barKeepsMovingWhileBytesComeInButNeverFillsByItself() {
        repeat(400) { tracker.addBytes(256 * 1024) } // 100 MB, no list finished yet
        val fractions = seen.map { it.fraction }
        assertTrue("reported along the way", fractions.size > 100)
        assertTrue("only goes up", fractions.zipWithNext().all { (a, b) -> b >= a })
        assertTrue("not full: ${fractions.last()}", fractions.last() < 0.85f)
        assertEquals(100L * 1024 * 1024, seen.last().bytes)
    }

    @Test
    fun stepIsDoneWhenBothItsListsAre() {
        tracker.downloaded("get_live_categories")
        assertTrue(LoadStep.CHANNELS !in seen.last().done)
        tracker.downloaded("get_live_streams")
        assertEquals(setOf(LoadStep.CHANNELS), seen.last().done)
        listOf("get_vod_categories", "get_vod_streams", "get_series_categories", "get_series").forEach(tracker::downloaded)
        assertEquals(0.85f, seen.last().fraction, 0.001f)
        repeat(6) { tracker.indexed() }
        assertEquals(LoadStep.entries.toSet(), seen.last().done)
        assertEquals(1f, seen.last().fraction, 0.001f)
    }
}
