package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/status-ui-latency. Resume can fire many times in a row (system dialog, share sheet, app switch); each one starts reads on IO and the
 * slow first one could answer after the second and overwrite it. Every resume takes a generation (HomeReads.begin); a result is used and
 * cached only while its generation is still the latest (readIsCurrent). Also no binder read is left on Main in the Status resume block.
 * RED: begin/readIsCurrent do not exist (compile error); the scans fail on the old code. NOT RUN (no gradle).
 */
class ReadGenerationTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun src(p: String) = file("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").readText()
    private fun flat(s: String) = s.replace(Regex("\\s+"), "")

    @Test fun onlyTheLatestGenerationIsCurrent() {
        assertTrue(readIsCurrent(2, 2)); assertFalse(readIsCurrent(1, 2)); assertFalse(readIsCurrent(3, 2))
    }
    @Test fun beginGivesIncreasingGenerations() {
        val a = HomeReads.begin(); val b = HomeReads.begin()
        assertTrue(b > a); assertFalse(HomeReads.isCurrent(a)); assertTrue(HomeReads.isCurrent(b))
    }
    @Test fun aStaleReadNeverReplacesTheCache() {
        val old = HomeReads.last
        val g1 = HomeReads.begin(); HomeReads.begin()
        assertNull(HomeReads.publish(g1, HomeReads.Snapshot(armed = true, down = 9)))
        assertSame(old, HomeReads.last)
    }
    @Test fun screensTakeAGenerationPerResumeAndCheckIt() {
        val h = flat(src("ui/HomeScreen.kt"))
        assertEquals(2, h.split("valg=HomeReads.begin()").size - 1)
        assertEquals(2, h.split("HomeReads.read(ctx,").size - 1)
        assertTrue(h.split("HomeReads.isCurrent(g)").size - 1 >= 2)
        assertFalse(h.contains("restrictBg=runCatching"))
        assertFalse(h.contains("isBackgroundRestricted"))
    }
}
