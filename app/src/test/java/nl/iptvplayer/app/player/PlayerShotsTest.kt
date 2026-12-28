package nl.iptvplayer.app.player

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import nl.iptvplayer.app.data.Kind
import nl.iptvplayer.app.ui.AppTheme
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

/**
 * Screenshots of the player's overlays over a stand-in picture, for design reviews.
 * Run: ./gradlew testDebugUnitTest --tests '*PlayerShotsTest*' -Pshots=/path/to/dir (skipped without -Pshots).
 */
@RunWith(RobolectricTestRunner::class)
class PlayerShotsTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val shotDir = System.getProperty("designShots")?.takeIf { it.isNotBlank() }?.let(::File)

    private val episode = PlayItem("e1", Kind.EPISODE, "", "Breaking Bad", subtitle = "S2 E4 · Down")
    private val channel = PlayItem("l1", Kind.LIVE, "", "NPO 1")

    /** A bright, busy stand-in for the video, so readability over real pictures shows. */
    @Composable
    private fun Picture(content: @Composable () -> Unit) = AppTheme {
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(Color(0xFFD9B37A), Color(0xFF8AA6B8), Color(0xFF3C5A4A), Color(0xFFE6E0D0))),
            ),
        ) { content() }
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        val dir = shotDir ?: return
        rule.setContent { Picture(content) }
        rule.mainClock.advanceTimeBy(1_200)
        rule.waitForIdle()
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp))
            dir.mkdirs()
            File(dir, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    @Test fun skipIdle() { assumeTrue(shotDir != null); shot("p1-skip") { Box(Modifier.fillMaxSize()) { SkipButton("Intro overslaan", progress = { 0f }, onClick = {}, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = 56.dp)) } } }
    @Test fun skipCountingDown() { assumeTrue(shotDir != null); shot("p1b-skip-half") { Box(Modifier.fillMaxSize()) { SkipButton("Intro overslaan", progress = { 0.5f }, onClick = {}, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = 56.dp)) } } }

    @Test fun nextEpisode() {
        assumeTrue(shotDir != null)
        rule.mainClock.autoAdvance = false // halfway through the countdown: 1.2 s of 2.4 s
        shot("p2-next") {
            Box(Modifier.fillMaxSize()) {
                NextEpisodePrompt(episode, counting = true, countdownMs = 2_400, onPlay = {}, onDismiss = {}, modifier = Modifier.align(Alignment.BottomEnd).padding(end = 56.dp, bottom = 56.dp))
            }
        }
    }

    @Test fun seriesIntro() {
        assumeTrue(shotDir != null)
        val intro = SeriesIntro("s", "Breaking Bad", "2008 · 5 seizoenen · Drama · ★ 9.5", "Een scheikundeleraar met kanker begint drugs te maken om zijn gezin na zijn dood te verzorgen.", "Bryan Cranston, Aaron Paul", "Kijk verder: S2 E4")
        shot("p3-series-intro") { SeriesIntroOverlay(intro, isFavorite = false, onPlay = {}, onEpisodes = {}, onTracks = {}, onFavorite = {}) }
    }

    @Test fun controls() {
        assumeTrue(shotDir != null)
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(rule.activity).build()
        val queue = PlaybackQueue(listOf(episode, PlayItem("e2", Kind.EPISODE, "", "Breaking Bad", subtitle = "S2 E5 · Breakage")))
        shot("p5-controls") { PlayerControls(player, queue, onExit = {}, onControlsVisible = {}, onNextEpisode = {}) }
    }

    @Test fun controlsLive() {
        assumeTrue(shotDir != null)
        val player = androidx.media3.exoplayer.ExoPlayer.Builder(rule.activity).build()
        shot("p6-controls-live") { PlayerControls(player, PlaybackQueue(listOf(channel)), onExit = {}, onControlsVisible = {}, onNextEpisode = {}) }
    }

    @Test fun speed() { assumeTrue(shotDir != null); shot("p7-speed") { SpeedPanel(1f, onSelect = {}) } }

    @Test fun zapInfo() { assumeTrue(shotDir != null); shot("p4-zap") { Box(Modifier.fillMaxSize()) { ZapInfo(channel, 1, Modifier.align(Alignment.BottomStart)) } } }
}
