package nl.iptvplayer.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CrashLogTest {
    @Test
    fun theLoginIsBlankedOutOfTheReport() {
        val error = IllegalStateException("could not open http://line.example.com:8080/live/thom/geheim123/42.ts")
        val secrets = listOf(CrashLog.hostOf("http://line.example.com:8080"), "thom", "geheim123")
        val report = CrashLog.report("main", error, "3.13", secrets)
        assertFalse(report, report.contains("line.example.com"))
        assertFalse(report, report.contains("thom"))
        assertFalse(report, report.contains("geheim123"))
        assertTrue(report, report.contains("IllegalStateException"))
        assertTrue(report, report.contains("version: 3.13"))
    }

    @Test
    fun theLongestSecretGoesFirst() {
        assertEquals("id *** en ***", CrashLog.scrub("id thom123 en thom", listOf("thom", "thom123")))
    }
}
