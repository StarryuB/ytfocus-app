package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Pure. RED before this lane: downWriteNeeded did not exist and resetDown committed on every running tick. */
class WatchdogIoTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun wd() = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }.first { it.exists() }.readText()

    @Test fun noWriteWhenTheCounterIsAlreadyZero() = assertFalse(downWriteNeeded(0, 0))
    @Test fun writeWhenTheCounterIsNotZero() { assertTrue(downWriteNeeded(1, 0)); assertTrue(downWriteNeeded(7, 0)) }

    @Test fun resetDownReadsBeforeItCommits() {
        val line = wd().lines().first { it.contains("fun resetDown") }
        assertTrue(line, line.contains("downWriteNeeded(SafePrefs.int(p, DOWN, 0), 0)"))
        assertTrue(line, line.contains(".commit()"))   /* a needed reset stays synchronous: the process can die right after the tick */
    }

    @Test fun runningTickStillResetsTheCounter() {
        val line = wd().lines().first { it.contains("YtVpnService.isRunning.value) {") }
        assertTrue(line, line.contains("Watchdog.resetDown(ctx)"))
    }
}
