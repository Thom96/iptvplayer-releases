package nl.iptvplayer.app.player.timeshift

import androidx.media3.common.util.UnstableApi
import nl.iptvplayer.app.player.timeshift.LiveTimeshift.CatchUp
import org.junit.Assert.assertEquals
import org.junit.Test

@UnstableApi
class CatchUpTest {
    private fun decide(behindS: Int, byUser: Boolean = false, catchingUp: Boolean = false, ready: Boolean = true) =
        LiveTimeshift.decide(behindS * 1_000L, byUser, catchingUp, ready)

    @Test
    fun aFewSecondsBehindIsLeftAlone() {
        assertEquals(CatchUp.NONE, decide(5))
        assertEquals(CatchUp.NONE, decide(14))
    }

    @Test
    fun fallingBehindByItselfSpeedsUpUntilCloseToLive() {
        assertEquals(CatchUp.SPEED_UP, decide(29))
        assertEquals(CatchUp.NONE, decide(20, catchingUp = true))
        assertEquals(CatchUp.NORMAL_SPEED, decide(6, catchingUp = true))
    }

    @Test
    fun notWhileBuffering() {
        assertEquals(CatchUp.NONE, decide(29, ready = false))
    }

    @Test
    fun farBehindJumpsToLive() {
        assertEquals(CatchUp.JUMP_TO_LIVE, decide(90))
        assertEquals(CatchUp.JUMP_TO_LIVE, decide(90, catchingUp = true))
    }

    @Test
    fun pausedOrRewoundByTheViewerStaysBehind() {
        assertEquals(CatchUp.NONE, decide(29, byUser = true))
        assertEquals(CatchUp.NONE, decide(600, byUser = true))
        assertEquals(CatchUp.NORMAL_SPEED, decide(29, byUser = true, catchingUp = true))
    }
}
