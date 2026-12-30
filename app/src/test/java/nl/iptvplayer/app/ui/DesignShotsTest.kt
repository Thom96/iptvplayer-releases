package nl.iptvplayer.app.ui

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.activity.compose.setContent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.lifecycle.ViewModelProvider
import coil.Coil
import coil.ImageLoader
import coil.intercept.Interceptor
import coil.request.ImageResult
import coil.request.SuccessResult
import coil.decode.DataSource
import nl.iptvplayer.app.AppState
import nl.iptvplayer.app.AppViewModel
import nl.iptvplayer.app.MainActivity
import nl.iptvplayer.app.data.Kind
import nl.iptvplayer.app.data.MediaItem
import nl.iptvplayer.app.data.Progress
import nl.iptvplayer.app.i18n.AppLanguage
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import java.io.File

/**
 * Screenshots of the main screens in demo mode at the TV's real size (1920×1080), for design reviews.
 * Images are synthetic gradients drawn locally, so no network is needed.
 *
 * Run: ./gradlew testDebugUnitTest --tests '*DesignShotsTest*' -Pshots=/path/to/dir
 * Without -Pshots the test is skipped.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
class DesignShotsTest {
    @get:Rule
    val rule = createAndroidComposeRule<MainActivity>()

    private val shotDir = System.getProperty("designShots")?.takeIf { it.isNotBlank() }?.let(::File)

    /** Serves every image request with a gradient whose colours follow from the URL, like a real poster would. */
    private object FakeImages : Interceptor {
        private val hues = listOf(
            0xFF2D5D7B, 0xFFB5823C, 0xFF5C4A8C, 0xFF3F7A68, 0xFFC0667A, 0xFF8A8A4A, 0xFF365A9A, 0xFF9A4A2E,
        )

        override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
            val key = chain.request.data.toString()
            val wide = "/1280/" in key || "/480/" in key || "backdrop" in key
            val w = if (wide) 640 else 300
            val h = if (wide) 360 else 450
            val c = hues[(key.hashCode() and 0x7fffffff) % hues.size].toInt()
            val dark = android.graphics.Color.argb(255, (android.graphics.Color.red(c) * 0.25).toInt(), (android.graphics.Color.green(c) * 0.25).toInt(), (android.graphics.Color.blue(c) * 0.25).toInt())
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val paint = Paint().apply { shader = LinearGradient(0f, 0f, w * 0.6f, h.toFloat(), c, dark, Shader.TileMode.CLAMP) }
            Canvas(bmp).drawRect(0f, 0f, w.toFloat(), h.toFloat(), paint)
            return SuccessResult(BitmapDrawable(chain.request.context.resources, bmp), chain.request, DataSource.MEMORY)
        }
    }

    private fun shot(name: String) {
        val dir = shotDir ?: return
        rule.mainClock.advanceTimeBy(1_500)
        rule.waitForIdle()
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    private fun press(key: Key, times: Int = 1) {
        repeat(times) {
            rule.onRoot().performKeyInput { pressKey(key) }
            rule.mainClock.advanceTimeBy(400)
        }
    }

    @Test
    fun mainScreens() {
        assumeTrue("Pass -Pshots=<dir> to capture design screenshots", shotDir != null)
        shadowOf(rule.activity.packageManager).setSystemFeature(android.content.pm.PackageManager.FEATURE_LEANBACK, true)
        Coil.setImageLoader(ImageLoader.Builder(rule.activity).components { add(FakeImages) }.build())
        val vm = ViewModelProvider(rule.activity)[AppViewModel::class.java]
        rule.runOnUiThread { vm.setAppLanguage(AppLanguage.NL) }
        rule.waitForIdle()
        shot("00-login")
        rule.runOnUiThread { vm.login("demo", "demo", "demo") }
        rule.waitUntil(20_000) {
            shadowOf(android.os.Looper.getMainLooper()).idle()
            vm.state == AppState.Ready
        }
        // Something to continue and a few recent channels, as after an evening of watching.
        rule.runOnUiThread {
            val lib = vm.library!!
            val now = System.currentTimeMillis()
            vm.saveProfile(nl.iptvplayer.app.data.Profile("pA", "Anna", 1)) // two profiles: the profile shows in the menu
            lib.byKey.values.filter { it.kind == Kind.LIVE }.take(5).reversed().forEach { vm.storage.addRecentLive(it.key) }
            vm.storage.saveProgress(
                Progress(MediaItem.keyOf(Kind.MOVIE, 107), "Dune: Part Two", null, lib.byKey[MediaItem.keyOf(Kind.MOVIE, 107)]?.image, "mp4", null, 50 * 60_000L, 166 * 60_000L, now - 3_600_000),
            )
            vm.storage.saveProgress(
                Progress(MediaItem.keyOf(Kind.EPISODE, 90203), "Breaking Bad", "S2 E3", "https://picsum.photos/seed/ep90203/480/270", "mp4", 200, 23 * 60_000L, 47 * 60_000L, now),
            )
        }
        rule.waitForIdle()
        shot("01-home") // starts on the big button, menu folded in
        shot("02-home-hero-focus")
        press(Key.DirectionDown)
        shot("03-home-continue")
        press(Key.DirectionDown, 2)
        shot("04-home-new")
        press(Key.DirectionLeft)
        shot("05-rail-open")
        // Back to one profile: the stored profile would otherwise show "Who's watching?" in later test classes.
        rule.runOnUiThread { vm.deleteProfile("pA") }
        rule.waitForIdle()
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        shot("06-live")
        press(Key.DirectionLeft, 3)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        shot("07-series")
        press(Key.Enter)
        shot("07b-series-detail")
        press(Key.Back)
        press(Key.DirectionLeft, 3)
        press(Key.DirectionDown)
        press(Key.DirectionRight)
        shot("08-movies")
        press(Key.Enter)
        shot("09-movie-detail")
        // A film on offer in three languages: a chip per language next to the buttons.
        rule.runOnUiThread { vm.nav.add(nl.iptvplayer.app.Screen.Movie(vm.library!!.byKey.getValue(MediaItem.keyOf(Kind.MOVIE, 100)))) }
        shot("10-movie-versions")
        // Screens that are hard to reach with keys from here: shown on their own.
        val lib = vm.library!!
        fun alone(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
            rule.runOnUiThread {
                rule.activity.setContent {
                    AppTheme {
                        androidx.compose.foundation.layout.Box(
                            androidx.compose.ui.Modifier.fillMaxSize().background(Palette.background).padding(start = 64.dp, top = 16.dp),
                        ) { content() }
                    }
                }
            }
            shot(name)
        }
        alone("11-settings") { SettingsTab(vm, lib) }
        alone("12-catchup") { CatchupTab(vm, lib) }
    }
}
