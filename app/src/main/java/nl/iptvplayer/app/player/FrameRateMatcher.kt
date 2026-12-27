package nl.iptvplayer.app.player

import android.app.Activity
import android.media.MediaFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.video.VideoFrameMetadataListener
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Switches the TV to a refresh rate that suits the video, and back afterwards. European TV is 25 or 50 frames a
 * second, but a Chromecast usually runs at 60 Hz, which makes camera pans judder a little; at 50 Hz they run smooth.
 *
 * The frame rate comes from the stream when it says so, otherwise it is measured from the first frames. Only
 * modes with the current resolution are used, and only while [active]; [restore] goes back to the TV's own choice.
 */
@UnstableApi
class FrameRateMatcher(private val activity: Activity) : VideoFrameMetadataListener {
    private val main = Handler(Looper.getMainLooper())
    private val deltas = LongArray(SAMPLES)
    private var count = 0
    private var lastTimeUs = -1L
    /** Frames per second of the current video, once known (main thread). */
    private var fps = 0f
    @Volatile private var measured = false
    private var switched = false

    /** Only switch while this is true (for example only in full screen). */
    var active = true
        set(value) {
            field = value
            if (value) apply() else restore()
        }

    /** A new video: measure again. */
    fun reset() {
        main.post {
            count = 0
            lastTimeUs = -1L
            measured = false
        }
    }

    /** Called on the playback thread for every frame. */
    override fun onVideoFrameAboutToBeRendered(presentationTimeUs: Long, releaseTimeNs: Long, format: Format, mediaFormat: MediaFormat?) {
        if (measured) return
        val rate = if (format.frameRate > 0f) format.frameRate else estimate(presentationTimeUs) ?: return
        measured = true
        main.post {
            if (abs(rate - fps) > 0.5f) {
                fps = rate
                apply()
            }
        }
    }

    private fun estimate(timeUs: Long): Float? {
        val previous = lastTimeUs
        lastTimeUs = timeUs
        if (previous < 0) return null
        val delta = timeUs - previous
        if (delta !in 5_000..100_000) return null // a jump or a repeated frame
        deltas[count++] = delta
        if (count < SAMPLES) return null
        val median = deltas.sorted()[SAMPLES / 2]
        return 1_000_000f / median
    }

    private fun apply() {
        if (!active || fps <= 0f || Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return
        val display = display() ?: return
        val current = display.mode
        val best = bestMode(fps, current, display.supportedModes.toList()) ?: return
        if (best.modeId == current.modeId && !switched) return
        setMode(best.modeId)
        switched = true
    }

    fun restore() {
        if (!switched) return
        switched = false
        setMode(0)
    }

    private fun setMode(id: Int) {
        val window = activity.window ?: return
        val attrs = window.attributes
        if (attrs.preferredDisplayModeId == id) return
        attrs.preferredDisplayModeId = id
        window.attributes = attrs
    }

    @Suppress("DEPRECATION")
    private fun display(): Display? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display else activity.windowManager.defaultDisplay

    companion object {
        private const val SAMPLES = 24

        /**
         * The mode with [current]'s resolution whose refresh rate is a whole multiple of [fps]; of those the fastest
         * up to 61 Hz (50 Hz for 25 fps). Null when the TV has none.
         */
        internal fun bestMode(fps: Float, current: Display.Mode, modes: List<Display.Mode>): Display.Mode? =
            modes.filter { it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight }
                .filter { it.refreshRate <= 61f && isMultiple(it.refreshRate, fps) }
                .maxByOrNull { it.refreshRate }

        internal fun isMultiple(refreshRate: Float, fps: Float): Boolean {
            val ratio = refreshRate / fps
            val whole = ratio.roundToInt()
            return whole >= 1 && abs(ratio - whole) < 0.01f
        }
    }
}
