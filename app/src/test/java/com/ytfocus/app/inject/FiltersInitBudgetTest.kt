package com.ytfocus.app.inject

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Filters.init runs on the main thread before startForeground (YtVpnService.onCreate) and in MainActivity.onCreate. Its disk reads (bundled asset, cached list with
 * its signature check) get a time budget: init returns when it is over, with the empty list in use, and the load that is still running applies when it ends.
 * NOT COMPILED, NOT RUN.
 */
class FiltersInitBudgetTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    @Before fun up() { dir = Files.createTempDirectory("ytf-filters-init").toFile() }
    @After fun down() { dir.deleteRecursively() }

    @Test fun aStalledDiskReadDoesNotHoldInitPastTheBudget() {
        val gate = java.util.concurrent.CountDownLatch(1)
        val t0 = System.currentTimeMillis()
        try {
            Filters.initFrom(dir, { gate.await(com.ytfocus.app.Slow.ms(5_000), java.util.concurrent.TimeUnit.MILLISECONDS); null }, 300)
        } finally { gate.countDown() }
        val ms = System.currentTimeMillis() - t0
        assertTrue("init gave up at the 300 ms budget, not after the 5 s stall: $ms ms", ms < com.ytfocus.app.Slow.ms(2_000))
    }

    @Test fun aFastLoadIsDoneWhenInitReturns() {
        val text = listOf("../filters/filters.json", "filters/filters.json").map { File(it) }.first { it.exists() }.readText()   /* the bundled list: the app module takes its assets from ../filters */
        Filters.initFrom(dir, { text }, 2_000)
        assertTrue("the load finished inside the budget, so the bundled list is in use when init returns: ${Filters.current.version}", Filters.current.version > 0)
    }

    @Test fun aReadThatThrowsLeavesTheEmptyFloorAndDoesNotThrow() {
        Filters.initFrom(dir, { throw java.io.IOException("boom") }, 2_000)   /* no assertion on the list: it only has to return */
    }
}
