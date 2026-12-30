package nl.iptvplayer.app.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Going down to the next row lands on its first card (or the card you last had there), not on whichever card is
 * straight below the focus.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class RowEntryFocusTest {
    @get:Rule
    val rule = createComposeRule()

    private fun focusedText(): String =
        rule.onNode(isFocused()).fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
            ?: rule.onNode(isFocused()).fetchSemanticsNode().children.firstNotNullOfOrNull {
                it.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
            }.orEmpty()

    private fun press(key: Key) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    @Test
    fun downLandsOnTheFirstCardThenOnTheRememberedOne() {
        val start = androidx.compose.ui.focus.FocusRequester()
        rule.setContent {
            AppTheme {
                LazyColumn {
                    // Wide cards above, narrow ones below: the second card on top sits above the third one below.
                    section("Top", listOf("a1", "a2", "a3"), { it }) { _, k ->
                        Surface(
                            onClick = {},
                            modifier = Modifier.size(260.dp, 120.dp)
                                .then(if (k == "a2") Modifier.focusRequester(start) else Modifier),
                        ) { Text(k) }
                    }
                    section("Bottom", listOf("b1", "b2", "b3", "b4"), { it }) { _, k ->
                        Surface(onClick = {}, modifier = Modifier.size(140.dp, 80.dp)) { Text(k) }
                    }
                }
            }
        }
        rule.runOnIdle { start.requestFocus() }
        rule.waitForIdle()
        assertEquals("a2", focusedText())
        press(Key.DirectionDown)
        assertEquals("b1", focusedText())
        press(Key.DirectionRight)
        press(Key.DirectionRight)
        assertEquals("b3", focusedText())
        press(Key.DirectionUp)
        assertEquals("a2", focusedText())
        press(Key.DirectionDown)
        assertEquals("b3", focusedText())
    }

    @Test
    fun aRowWithTheSameTitleTwiceShowsItOnce() {
        // Searching "Friends": the provider lists the same series in two categories.
        rule.setContent {
            AppTheme {
                LazyColumn {
                    section("Series", listOf("friends", "friends", "joey"), { it }) { _, k ->
                        Surface(onClick = {}, modifier = Modifier.size(140.dp, 80.dp)) { Text(k) }
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.onAllNodesWithText("friends").assertCountEquals(1)
        rule.onNodeWithText("joey").assertExists()
    }
}
