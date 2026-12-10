package com.ytfocus.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * SettingsStore.open runs on the main thread the first time Settings is used (YtVpnService.onCreate, before startForeground), under a lock.
 * The good-copy step (read, copy, rename) is blocking, so it gets a time budget: open returns when it is over, and the step may finish later.
 * NOT COMPILED, NOT RUN.
 */
class SettingsOpenBudgetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    @Before fun up() { dir = Files.createTempDirectory("ytf-open-budget").toFile() }
    @After fun down() { scope.cancel(); dir.deleteRecursively() }

    @Test fun aStalledGoodCopyStepDoesNotHoldOpenPastTheBudget() {
        val gate = java.util.concurrent.CountDownLatch(1)
        val t0 = System.currentTimeMillis()
        try {
            SettingsStore.open(File(dir, "ytfocus_prefs.preferences_pb"), scope, { gate.await(com.ytfocus.app.Slow.ms(5_000), java.util.concurrent.TimeUnit.MILLISECONDS) }, 300)
        } finally { gate.countDown() }
        val ms = System.currentTimeMillis() - t0
        assertTrue("open gave up on the good-copy step at the 300 ms budget, not after the 5 s stall: $ms ms", ms < com.ytfocus.app.Slow.ms(2_000))
    }

    @Test fun aFastGoodCopyStepRunsToTheEndBeforeOpenReturns() {
        val ran = java.util.concurrent.atomic.AtomicBoolean(false)
        SettingsStore.open(File(dir, "ytfocus_prefs.preferences_pb"), scope, { ran.set(true) }, 2_000)
        assertTrue("the step finished inside the budget, so open waited for it", ran.get())
    }

    @Test fun aGoodCopyStepThatThrowsDoesNotBreakOpen() {
        assertNotNull(SettingsStore.open(File(dir, "ytfocus_prefs.preferences_pb"), scope, { throw java.io.IOException("boom") }, 2_000))
    }
}
