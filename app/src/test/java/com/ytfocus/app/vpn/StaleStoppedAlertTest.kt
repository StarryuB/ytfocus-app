package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StaleStoppedAlertTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun successfulStartClearsAnyOldStoppedAlert() {
        val s = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "")
        val i = s.indexOf("isRunning.value=true")
        assertTrue("start block has no isRunning = true", i >= 0)
        /* the clear follows within the same block (other start bookkeeping may sit between them) */
        val gap = SrcPin.between(s, "isRunning.value=true", "StopAlert.clear(this)")
        assertFalse("a block ends between the start flag and the clear", gap.contains("}"))
    }
}
