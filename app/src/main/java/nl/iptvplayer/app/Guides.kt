package nl.iptvplayer.app

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import nl.iptvplayer.app.data.CatchupEntry
import nl.iptvplayer.app.data.EpgEntry
import nl.iptvplayer.app.data.XtreamClient

/**
 * The TV guide as the screens see it: now and next per channel ([epg], for channel lists and cards) and the full
 * table per channel ([guide], for the TV guide in the Live tab). Fetches are limited and remembered, so scrolling
 * through hundreds of channels doesn't flood the server.
 */
class Guides(private val client: () -> XtreamClient?) {
    /** Guide per channel id; filled by [loadEpg]. */
    val epg = mutableStateMapOf<Int, List<EpgEntry>>()
    private val epgFetchedAt = HashMap<Int, Long>()
    private val epgLimiter = Semaphore(4)

    /** Fetches the guide of a channel (at most once per 15 minutes, max. 4 at a time). */
    suspend fun loadEpg(streamId: Int) {
        val c = client() ?: return
        val last = epgFetchedAt[streamId]
        if (last != null && System.currentTimeMillis() - last < 15 * 60_000) return
        epgLimiter.withPermit {
            epgFetchedAt[streamId] = System.currentTimeMillis()
            runCatching { c.shortEpg(streamId) }
                .onSuccess { epg[streamId] = it }
                // Network error: try again after a minute instead of only after a quarter of an hour.
                .onFailure { epgFetchedAt[streamId] = System.currentTimeMillis() - 14 * 60_000 }
        }
    }

    /** Guide per channel id for the TV guide; only the most recently viewed channels are kept. */
    val guide = mutableStateMapOf<Int, List<CatchupEntry>>()
    private val guideFetchedAt = LinkedHashMap<Int, Long>(16, 0.75f, true)
    /** Rows on screen load two at a time; the selected channel has its own lane, so it never waits for them. */
    private val guideLimiter = Semaphore(2)
    private val guidePriorityLimiter = Semaphore(1)

    /**
     * Fetches the guide of a channel (at most once per 30 minutes). If the full table fails, now and next are
     * shown meanwhile and the full table is tried again after a minute, so past programmes still appear.
     */
    suspend fun loadGuide(streamId: Int, priority: Boolean = false) {
        val c = client() ?: return
        fun fresh() = guideFetchedAt[streamId]?.let { System.currentTimeMillis() - it < 30 * 60_000 } == true
        if (fresh()) return
        (if (priority) guidePriorityLimiter else guideLimiter).withPermit {
            if (fresh()) return
            guideFetchedAt[streamId] = System.currentTimeMillis()
            try {
                guide[streamId] = c.guideEpg(streamId)
            } catch (e: kotlinx.coroutines.CancellationException) {
                guideFetchedAt.remove(streamId) // scrolled away: load again when it comes back into view
                throw e
            } catch (e: Exception) {
                android.util.Log.w("IPTV", "Guide for $streamId failed: ${e.message}")
                if (guide[streamId].isNullOrEmpty()) runCatching { c.shortGuide(streamId) }.onSuccess { guide[streamId] = it }
                guideFetchedAt[streamId] = System.currentTimeMillis() - 29 * 60_000
            }
            // Large lists: keep memory small by forgetting the channels that were viewed longest ago.
            while (guideFetchedAt.size > GUIDE_CACHE_SIZE) {
                val oldest = guideFetchedAt.keys.first()
                guideFetchedAt.remove(oldest)
                guide.remove(oldest)
            }
        }
    }

    companion object {
        const val GUIDE_CACHE_SIZE = 150
    }
}
