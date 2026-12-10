package com.ytfocus.app.proxy

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOT COMPILED, NOT RUN. clear() runs when the default network changed: the idle sockets are exactly the ones whose path just died. Closing a TLS socket writes a close alert, so a close can wait.
 * Every other path of the pool removes sockets under the lock and closes them outside it (borrow, sweepIdle, giveBack). clear() closed them INSIDE the lock (@Synchronized), so one slow close stalled borrow and giveBack of every host.
 */
class OriginPoolClearTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val raw = File("src/main/java/com/ytfocus/app/proxy/OriginPool.kt").readText()
    private fun src() = raw.replace(Regex("\\s+"), "")

    @Test fun clearIsNotASynchronizedMethod() {
        assertFalse("clear() holds the pool lock while it closes sockets", src().contains("@Synchronizedfunclear()"))
    }

    @Test fun clearTakesTheSocketsUnderTheLockAndClosesThemOutside() {
        val body = src().substringAfter("funclear(){").take(400)
        val locked = body.substringAfter("synchronized(this){").substringBefore("}gone")
        assertTrue(body.contains("generation++"))
        assertTrue(locked.contains("idle.clear()"))
        assertFalse("a close inside the lock", locked.contains(".close()"))
        assertTrue(body.substringAfter("idle.clear()").contains(".close()"))
    }

    @Test fun theGenerationStillAdvancesBeforeAnySocketIsClosed() {
        val body = src().substringAfter("funclear(){").take(400)
        assertTrue(body.indexOf("generation++") in 0 until body.indexOf(".close()"))
    }
}
