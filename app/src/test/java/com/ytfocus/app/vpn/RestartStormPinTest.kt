package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 60 s rebuild ceiling rests on two source facts: lastRebuildAt lives in the companion (a service restart must not reset the gap) and both rebuild checks share one single-flight flag. Source pins. The timeline numbers are in tools/restart-storm-model.js (my reading, not the code). NOT COMPILED, NOT RUN. */
class RestartStormPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc = SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")

    @Test fun lastRebuildAtIsStaticSoARestartKeepsTheGap() {
        val companion = SrcPin.between(svc, "companionobject{", "lastRebuildAt:Long?=null}")
        assertFalse("an instance field here would reset the 60 s gap on every service restart", companion.contains("overridefun"))
        assertEquals(1, SrcPin.count(svc, "varlastRebuildAt:Long?=null"))
    }

    @Test fun bothRebuildChecksShareTheGateAndTheSingleFlightFlag() {
        assertEquals(2, SrcPin.count(svc, "RebuildGate.waitMs(lastRebuildAt,android.os.SystemClock.elapsedRealtime())"))
        assertEquals(2, SrcPin.count(svc, "if(!rebuildPending.compareAndSet(false,true))return"))
        assertTrue(SrcPin.count(svc, "privatevalrebuildPending") == 1)
    }
}
