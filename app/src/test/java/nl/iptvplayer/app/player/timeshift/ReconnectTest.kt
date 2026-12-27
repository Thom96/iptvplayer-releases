package nl.iptvplayer.app.player.timeshift

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.test.core.app.ApplicationProvider
import okhttp3.OkHttpClient
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.net.ServerSocket
import kotlin.concurrent.thread

/** A channel that drops out once: the recording reconnects and playback starts afresh after the gap. */
@UnstableApi
@RunWith(RobolectricTestRunner::class)
class ReconnectTest {
    private lateinit var server: ServerSocket
    private lateinit var timeshift: LiveTimeshift
    @Volatile private var connections = 0

    @Before
    fun setUp() {
        server = ServerSocket(0)
        thread(isDaemon = true) {
            runCatching {
                // First connection: 12 s of the channel, then the server hangs up.
                server.accept().use { socket ->
                    connections++
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\n\r\n".toByteArray())
                    out.write(TsTestStream.build(seconds = 12))
                    out.flush()
                }
                // Second connection: the channel again, with its clock somewhere else.
                server.accept().use { socket ->
                    connections++
                    val out = socket.getOutputStream()
                    out.write("HTTP/1.1 200 OK\r\nContent-Type: video/mp2t\r\n\r\n".toByteArray())
                    out.write(TsTestStream.build(seconds = 12, firstPcrMs = 500_000))
                    out.flush()
                    Thread.sleep(30_000)
                }
            }
        }
        timeshift = LiveTimeshift(ApplicationProvider.getApplicationContext(), OkHttpClient(), "test", maxDurationMs = 600_000)
    }

    @After
    fun tearDown() {
        timeshift.release()
        server.close()
    }

    private val url get() = "http://127.0.0.1:${server.localPort}/live/u/p/1.ts"

    private fun waitFor(condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + 15_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "timed out" }
            Thread.sleep(20)
        }
    }

    @Test
    fun aDroppedStreamIsPickedUpAgainAndPlaybackRestartsAfterTheGap() {
        val (rec, _) = timeshift.openForPlayback(timeshift.uriFor(url)!!, fromStart = true)
        waitFor { connections == 2 && rec.newest()?.gap == false && (rec.newest()?.seq ?: 0) > 0 && rec.liveEdgeMs() > 18_000 }
        assertTrue("still recording", rec.isHealthy)
        val gap = (0..rec.newest()!!.seq).mapNotNull { rec.segment(it) }.single { it.gap }
        assertTrue("the recording from before the dropout is kept", rec.segment(0) != null)

        // Reading from the start runs into the gap.
        val ds = timeshift.dataSourceFactory(androidx.media3.datasource.FileDataSource.Factory()).createDataSource()
        ds.open(DataSpec(timeshift.uriFor(url)!!.buildUpon().authority("seg").appendQueryParameter("s", "0").build()))
        val buf = ByteArray(64 * 1024)
        try {
            while (true) ds.read(buf, 0, buf.size)
        } catch (e: TimeshiftGapException) {
            assertEquals(gap.seq, e.seq)
        } catch (e: Exception) {
            fail("expected the gap, got $e")
        } finally {
            ds.close()
        }

        // Starting at the gap plays on.
        val after = timeshift.dataSourceFactory(androidx.media3.datasource.FileDataSource.Factory()).createDataSource()
        after.open(DataSpec(timeshift.uriFor(url)!!.buildUpon().authority("seg").appendQueryParameter("s", gap.seq.toString()).build()))
        var read = 0
        while (read < 188) read += after.read(buf, read, 188 - read)
        assertEquals(0x47, buf[0].toInt())
        after.close()
    }
}
