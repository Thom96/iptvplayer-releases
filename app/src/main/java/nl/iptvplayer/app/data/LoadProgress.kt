package nl.iptvplayer.app.data

import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** The steps of the first load, as the loading screen shows them. */
enum class LoadStep { CHANNELS, MOVIES, SERIES, PREPARE }

/**
 * How far loading the lists is. [fraction] (0..1) drives the bar, [done] the ticks per step, [bytes] the
 * "18.4 MB fetched" counter; [downloading] is false when the lists come from the device itself.
 */
data class LoadProgress(
    val message: String,
    val fraction: Float,
    val done: Set<LoadStep>,
    val bytes: Long,
    val downloading: Boolean,
)

/**
 * Keeps count for [XtreamClient.loadLibrary]. Servers rarely say how big a list is, so while downloading the
 * bar follows the bytes on a curve that keeps moving but never reaches the end by itself (half way at
 * [HALF_WAY_BYTES]); every finished list moves it at least to its share. Downloading takes the bar to
 * [DOWNLOAD_SHARE], processing the lists does the rest.
 */
internal class LoadTracker(private val downloading: Boolean, private val onProgress: (LoadProgress) -> Unit) {
    private val bytes = AtomicLong()
    private val reportedBytes = AtomicLong()
    private val listsDone = AtomicInteger()
    private val indexDone = AtomicInteger()
    private val doneSteps = java.util.Collections.synchronizedSet(HashSet<LoadStep>())
    private val actionsDone = java.util.Collections.synchronizedSet(HashSet<String>())
    @Volatile private var message = ""

    fun addBytes(n: Int) {
        val total = bytes.addAndGet(n.toLong())
        // Not for every chunk: about every half megabyte is enough for the counter to keep moving.
        val last = reportedBytes.get()
        if (total - last >= REPORT_EVERY_BYTES && reportedBytes.compareAndSet(last, total)) report()
    }

    fun downloaded(action: String) {
        actionsDone += action
        listsDone.incrementAndGet()
        for ((step, actions) in STEP_ACTIONS) if (actionsDone.containsAll(actions)) doneSteps += step
        report()
    }

    fun indexed() {
        if (indexDone.incrementAndGet() == LISTS) doneSteps += LoadStep.PREPARE
        report()
    }

    fun report(message: String = this.message) {
        this.message = message
        onProgress(LoadProgress(message, fraction(), HashSet(doneSteps), bytes.get(), downloading))
    }

    private fun fraction(): Float {
        val index = indexDone.get().toFloat() / LISTS
        if (!downloading) return index
        val b = bytes.get().toFloat()
        val download = maxOf(listsDone.get().toFloat() / LISTS, b / (b + HALF_WAY_BYTES))
        return DOWNLOAD_SHARE * download + (1 - DOWNLOAD_SHARE) * index
    }

    companion object {
        private const val LISTS = 6
        private const val DOWNLOAD_SHARE = 0.85f
        private const val HALF_WAY_BYTES = 25f * 1024 * 1024
        private const val REPORT_EVERY_BYTES = 512L * 1024
        private val STEP_ACTIONS = mapOf(
            LoadStep.CHANNELS to setOf("get_live_categories", "get_live_streams"),
            LoadStep.MOVIES to setOf("get_vod_categories", "get_vod_streams"),
            LoadStep.SERIES to setOf("get_series_categories", "get_series"),
        )
    }
}
