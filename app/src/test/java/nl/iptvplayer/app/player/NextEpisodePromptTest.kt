package nl.iptvplayer.app.player

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import nl.iptvplayer.app.data.Kind
import nl.iptvplayer.app.ui.AppTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** The next episode starts once, when the countdown is over; paused playback holds the countdown. */
@RunWith(RobolectricTestRunner::class)
class NextEpisodePromptTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val episode = PlayItem("e2", Kind.EPISODE, "", "Breaking Bad", subtitle = "S2 E4")

    @Test
    fun plainCountdown() {
        rule.mainClock.autoAdvance = false
        var plays = 0
        rule.setContent { AppTheme { NextEpisodePrompt(episode, counting = true, countdownMs = 4_000, onPlay = { plays++ }, onDismiss = {}) } }
        rule.mainClock.advanceTimeBy(4_500)
        assertEquals("plain", 1, plays)
    }

    @Test
    fun startsOnceAfterTheCountdownAndPauseHoldsIt() {
        rule.mainClock.autoAdvance = false
        var counting by mutableStateOf(true)
        var plays = 0
        fun set(value: Boolean) {
            rule.runOnUiThread {
                counting = value
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            }
            rule.mainClock.advanceTimeByFrame()
        }
        rule.setContent { AppTheme { NextEpisodePrompt(episode, counting = counting, countdownMs = 4_000, onPlay = { plays++ }, onDismiss = {}) } }
        rule.mainClock.advanceTimeBy(2_000)
        set(false) // paused halfway
        rule.mainClock.advanceTimeBy(5_000)
        assertEquals("held while paused", 0, plays)
        set(true)
        rule.mainClock.advanceTimeBy(2_500)
        assertEquals("started after the rest of the countdown", 1, plays)
        set(false); rule.mainClock.advanceTimeBy(100); set(true)
        rule.mainClock.advanceTimeBy(1_000)
        assertEquals("never twice", 1, plays)
    }
}
