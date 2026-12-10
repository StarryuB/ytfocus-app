package com.ytfocus.app.inject

import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * A Filters.init load that is still running when the budget ends applies by itself later. A Reset that ran in between has deleted the cache that load already read:
 * the late apply must not bring that list back. Here the bundled list is version 1 and the cache holds the real list (a higher version).
 * NOT COMPILED, NOT RUN.
 */
class FiltersInitLateResetTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    @Before fun up() { dir = Files.createTempDirectory("ytf-late-reset").toFile() }
    @After fun down() { dir.deleteRecursively() }

    @Test fun aLateInitLoadDoesNotBringBackACacheThatAResetDeleted() {
        val text = listOf("../filters/filters.json", "filters/filters.json").map { File(it) }.first { it.exists() }.readText()
        val v1 = text.replaceFirst(Regex("\"version\"\\s*:\\s*\\d+"), "\"version\": 1")
        assertNotEquals("the test needs a bundled text with a lower version than the cache", text, v1)
        File(dir, "filters.json").writeText(text)
        val ok = { _: String, _: String? -> true }
        val tmp = Files.createTempDirectory("ytf-late-reset-empty").toFile()
        try {
            Filters.initFrom(tmp, { null }, 2_000)   /* known state: the empty floor */
            val gate = java.util.concurrent.CountDownLatch(1)
            Filters.initFrom(dir, { v1 }, 300, ok) { gate.await(com.ytfocus.app.Slow.ms(5_000), java.util.concurrent.TimeUnit.MILLISECONDS) }
            assertEquals("init gave up at the budget; the load has read the cache and waits", 0, Filters.current.version)
            assertTrue(synchronized(Filters) { Filters.resetOn(FilterStore(dir, ok)) })   /* the lock resetKeepingCopy holds */
            gate.countDown()
            val end = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(5_000)
            while (Filters.current.version == 0 && System.currentTimeMillis() < end) Thread.sleep(20)
            assertEquals("after the Reset the cache is gone: the bundled list applies, not the one the load read before", 1, Filters.current.version)
        } finally { tmp.deleteRecursively() }
    }
}
