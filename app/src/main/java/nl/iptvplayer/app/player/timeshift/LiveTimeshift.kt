package nl.iptvplayer.app.player.timeshift

import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import okhttp3.OkHttpClient
import java.io.File
import java.io.IOException
import java.util.UUID

/**
 * Pause and rewind for live TV, for one player.
 *
 * A live channel is played via an address like `timeshift://live?u=<stream url>`: opening it starts a
 * [TimeshiftRecorder] for that channel (or reuses the one that is running) and plays from its newest piece,
 * so live starts as fast as before. Rewinding replaces the item with an address for an older piece
 * (`timeshift://seg?u=…&s=<piece>`); "back to live" goes to the newest piece again.
 *
 * Only MPEG-TS streams are recorded; other formats play directly, without rewinding.
 */
@UnstableApi
class LiveTimeshift(
    context: Context,
    private val http: OkHttpClient,
    private val userAgent: String,
    private val maxDurationMs: Long,
) {
    /**
     * What the controls show: how far behind live, and where in the recorded window playback is.
     * [byUser]: the viewer paused or rewound; behind live for any other reason (the stream stalled) is
     * caught up by itself, see [keepUpWithLive].
     */
    data class State(val behindMs: Long, val windowMs: Long, val positionMs: Long, val byUser: Boolean = false) {
        val isLive: Boolean get() = behindMs < LIVE_MARGIN_MS
        /** Behind live because the viewer chose so: worth showing how far. */
        val shiftedByUser: Boolean get() = byUser && !isLive
    }

    /** What [keepUpWithLive] does next. */
    internal enum class CatchUp { NONE, SPEED_UP, NORMAL_SPEED, JUMP_TO_LIVE }

    private val root = File(context.cacheDir, "timeshift")
    @Volatile private var recorder: TimeshiftRecorder? = null
    /** Recording time at which the current playback started (start of the piece that was opened). */
    @Volatile private var originMs = 0L
    @Volatile private var originSeq = 0
    private var nonce = 0
    /** The viewer paused or rewound since the channel started or last went back to live. */
    @Volatile private var userShifted = false
    /** Playback runs slightly faster to catch up with live; only then is the speed ours to reset. */
    private var catchingUp = false

    init {
        // Leftovers from a previous session (app closed by the system); active recordings change every few seconds.
        val cutoff = System.currentTimeMillis() - 10 * 60_000
        root.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.deleteRecursively() }
    }

    /** Address to play [url] through the recording, or null if this format can't be recorded. */
    fun uriFor(url: String): Uri? =
        if (url.substringBefore('?').endsWith(".ts")) liveUri(url) else null

    fun dataSourceFactory(upstream: androidx.media3.datasource.DataSource.Factory) =
        TimeshiftDataSource.Factory(this, upstream)

    /** Called by [TimeshiftDataSource]: the recording to read and the piece to start at. */
    @Synchronized
    internal fun openForPlayback(uri: Uri, fromStart: Boolean): Pair<TimeshiftRecorder, Int> {
        val url = uri.getQueryParameter("u") ?: throw IOException("No stream address")
        var rec = recorder
        if (rec == null || rec.url != url || !rec.isHealthy) {
            rec?.stop()
            rec = TimeshiftRecorder(http, url, userAgent, File(root, UUID.randomUUID().toString()), maxDurationMs)
            rec.start()
            recorder = rec
        }
        if (!fromStart) return rec to originSeq
        if (uri.authority == LIVE) userShifted = false
        val requested = uri.getQueryParameter("s")?.toIntOrNull()
        val segment = if (uri.authority == SEGMENT && requested != null) rec.segment(requested) ?: rec.oldest() else rec.newest()
        originSeq = segment?.seq ?: 0
        originMs = segment?.startMs ?: 0L
        return rec to originSeq
    }

    /** Current state, or null if the current item isn't played through a recording. */
    fun state(player: Player): State? {
        val rec = recording(player) ?: return null
        val oldest = rec.oldest()?.startMs ?: return null
        val edge = rec.liveEdgeMs()
        val position = (originMs + player.currentPosition).coerceIn(oldest, edge)
        return State(behindMs = edge - position, windowMs = edge - oldest, positionMs = position - oldest, byUser = userShifted)
    }

    /**
     * Keeps live live. When the stream stalls the recording goes on, so playback falls behind without the viewer
     * asking for it. Then playback runs [CATCH_UP_SPEED] times as fast (pitch kept, so voices sound normal) until
     * it is close to live again, and far behind it jumps straight to live. Pausing or rewinding turns this off
     * until the viewer goes back to live or switches channel. Call it regularly on the main thread.
     */
    fun keepUpWithLive(player: Player) {
        val s = state(player)
        if (s == null) {
            if (catchingUp) setSpeed(player, normal = true)
            return
        }
        if (!player.playWhenReady) userShifted = true
        val ready = player.playbackState == Player.STATE_READY
        when (decide(s.behindMs, userShifted, catchingUp, ready)) {
            CatchUp.SPEED_UP -> setSpeed(player, normal = false)
            CatchUp.NORMAL_SPEED -> setSpeed(player, normal = true)
            CatchUp.JUMP_TO_LIVE -> {
                if (catchingUp) setSpeed(player, normal = true)
                goLive(player)
            }
            CatchUp.NONE -> Unit
        }
    }

    private fun setSpeed(player: Player, normal: Boolean) {
        catchingUp = !normal
        player.setPlaybackParameters(if (normal) PlaybackParameters.DEFAULT else PlaybackParameters(CATCH_UP_SPEED))
    }

    /** Rewinds (negative) or forwards; forwarding up to live goes back to live. */
    fun seekBy(player: Player, deltaMs: Long) {
        val rec = recording(player) ?: return
        val target = originMs + player.currentPosition + deltaMs
        if (target >= rec.liveEdgeMs() - LIVE_MARGIN_MS) {
            if (state(player)?.isLive == false) goLive(player)
            return
        }
        userShifted = true
        val segment = rec.segmentAt(target) ?: return
        replace(player, segmentUri(rec.url, segment.seq))
    }

    /**
     * Handles a playback error caused by the stream dropping out and coming back: plays on from the first piece
     * after the gap, keeping the recording and whether the viewer was behind live. True when handled; other
     * errors are left to the caller.
     */
    fun handleError(player: Player, error: Throwable): Boolean {
        var cause: Throwable? = error
        while (cause != null && cause !is TimeshiftGapException) cause = cause.cause
        val gap = cause as? TimeshiftGapException ?: return false
        val rec = recording(player) ?: return false
        replace(player, segmentUri(rec.url, gap.seq))
        player.play()
        return true
    }

    fun goLive(player: Player) {
        val rec = recording(player) ?: return
        userShifted = false
        replace(player, liveUri(rec.url))
    }

    /** Stops the recording (app in the background); playing again starts a new one. */
    fun stopRecording() {
        recorder?.stop()
        recorder = null
    }

    fun release() = stopRecording()

    private fun recording(player: Player): TimeshiftRecorder? {
        val uri = player.currentMediaItem?.localConfiguration?.uri ?: return null
        if (uri.scheme != SCHEME) return null
        val rec = recorder ?: return null
        return rec.takeIf { it.url == uri.getQueryParameter("u") }
    }

    private fun replace(player: Player, uri: Uri) {
        val item = player.currentMediaItem ?: return
        val index = player.currentMediaItemIndex
        player.replaceMediaItem(index, item.buildUpon().setUri(uri).build())
        player.seekToDefaultPosition(index)
        player.prepare()
    }

    private fun liveUri(url: String): Uri = Uri.Builder().scheme(SCHEME).authority(LIVE)
        .appendQueryParameter("u", url)
        .appendQueryParameter("n", (nonce++).toString()) // a new address forces a fresh start
        .build()

    private fun segmentUri(url: String, seq: Int): Uri = Uri.Builder().scheme(SCHEME).authority(SEGMENT)
        .appendQueryParameter("u", url)
        .appendQueryParameter("s", seq.toString())
        .appendQueryParameter("n", (nonce++).toString())
        .build()

    companion object {
        const val SCHEME = "timeshift"
        private const val LIVE = "live"
        private const val SEGMENT = "seg"
        /** Closer to live than this counts as live (the start of a channel is always a few seconds behind). */
        const val LIVE_MARGIN_MS = 12_000L
        const val STEP_MS = 10_000L
        /** Further behind than this without the viewer asking: catch up. */
        internal const val CATCH_UP_FROM_MS = 15_000L
        /** Catching up stops this close to live (a channel starts a few seconds behind anyway). */
        internal const val CATCH_UP_TO_MS = 7_000L
        /** Further behind than this: jump to live instead of catching up for minutes. */
        internal const val JUMP_FROM_MS = 60_000L
        internal const val CATCH_UP_SPEED = 1.1f

        /** What to do, [behindMs] behind live; [ready]: playing, not buffering. */
        internal fun decide(behindMs: Long, byUser: Boolean, catchingUp: Boolean, ready: Boolean): CatchUp = when {
            byUser -> if (catchingUp) CatchUp.NORMAL_SPEED else CatchUp.NONE
            behindMs > JUMP_FROM_MS -> CatchUp.JUMP_TO_LIVE
            catchingUp -> if (behindMs < CATCH_UP_TO_MS) CatchUp.NORMAL_SPEED else CatchUp.NONE
            ready && behindMs > CATCH_UP_FROM_MS -> CatchUp.SPEED_UP
            else -> CatchUp.NONE
        }

        fun isTimeshiftUri(uri: Uri?) = uri?.scheme == SCHEME
    }
}

/** Media item for a live channel: through the recording when possible (MPEG-TS), otherwise directly. */
@UnstableApi
fun LiveTimeshift?.liveMediaItem(builder: MediaItem.Builder, url: String): MediaItem.Builder {
    val uri = this?.uriFor(url) ?: return builder.setUri(url)
    return builder.setUri(uri).setMimeType(androidx.media3.common.MimeTypes.VIDEO_MP2T)
}
