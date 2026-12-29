package nl.iptvplayer.app.ui

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import nl.iptvplayer.app.AppState
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.MainActivity
import nl.iptvplayer.app.i18n.AppLanguage
import nl.iptvplayer.app.i18n.S
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

/** Settings: Left from a setting goes to the group list, and coming in from the menu lands on the chosen group. */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class SettingsFocusTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private fun focusedText(): String {
        val node = rule.onNode(isFocused()).fetchSemanticsNode()
        return node.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ")
            ?: node.children.firstNotNullOfOrNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") }.orEmpty()
    }

    private fun press(key: Key, times: Int = 1) = repeat(times) {
        rule.onRoot().performKeyInput { pressKey(key) }
        rule.mainClock.advanceTimeBy(400)
        rule.waitForIdle()
    }

    @Test
    fun leftGoesToTheGroupsAndEnteringLandsOnTheChosenGroup() {
        val vm = ViewModelProvider(rule.activity)[AppViewModel::class.java]
        rule.runOnUiThread { vm.setAppLanguage(AppLanguage.NL) }
        rule.runOnUiThread { vm.login("demo", "demo", "demo") }
        rule.waitUntil(20_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            vm.state == AppState.Ready
        }
        val menu = FocusRequester()
        rule.runOnUiThread {
            rule.activity.setContent {
                AppTheme {
                    Row {
                        // Like the side menu: a column of buttons down the whole height.
                        androidx.compose.foundation.layout.Column {
                            repeat(9) { i ->
                                Surface(
                                    onClick = {},
                                    modifier = Modifier.size(60.dp).then(if (i == 0) Modifier.focusRequester(menu) else Modifier),
                                ) { Text("menu") }
                            }
                        }
                        SettingsTab(vm, vm.library!!)
                    }
                }
            }
        }
        rule.waitForIdle()
        rule.runOnIdle { menu.requestFocus() }
        press(Key.DirectionRight)
        assertEquals(S.settingsGeneral, focusedText())
        // Into the settings, then far to the right along the first row of buttons, then back Left past them all.
        press(Key.DirectionRight)
        press(Key.DirectionRight, 2)
        press(Key.DirectionLeft, 4)
        assertEquals(S.settingsGeneral, focusedText())
        // Down to "Playback", into its settings, Left again, back to the menu and in again: on "Playback".
        press(Key.DirectionDown)
        assertEquals(S.playback, focusedText())
        press(Key.DirectionRight)
        press(Key.DirectionLeft)
        assertEquals(S.playback, focusedText())
        press(Key.DirectionLeft)
        assertEquals("menu", focusedText())
        press(Key.DirectionRight)
        assertEquals(S.playback, focusedText())
    }
}
