package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/home-cold-start-check. Home and Status read no prefs, Settings.Global/Secure, PackageManager or system services while composing or on
 * Main: HomeReads.read does them on Dispatchers.IO at resume, and the first frame uses HomeReads.last (the previous result), so the filter-list
 * row does not start hidden and then appear. RED: HomeReads does not exist (compile error); the scans fail on the old code. NOT RUN (no gradle).
 */
class HomeColdStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun src(p: String) = file("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").readText()
    private fun flat(s: String) = s.replace(Regex("\\s+"), "")

    @Test fun firstFrameDefaultsNeedNoIo() {
        val d = HomeReads.Snapshot()
        assertFalse(d.armed); assertEquals(0, d.down); assertTrue(d.notifOn); assertFalse(d.filtersBad); assertFalse(d.bgRestricted)
    }
    @Test fun homeScreenHasNoDirectSystemReads() {
        val h = src("ui/HomeScreen.kt")
        val bad = listOf("Watchdog.isArmed(", "Watchdog.consecutiveDown(", "PrivateDns.read(", "AlwaysOn.status(", "NotifNote.enabled(", "filtersProblem(",
            "isBackgroundRestricted", "getSharedPreferences", "packageManager")
        val found = bad.filter { h.contains(it) }
        assertEquals("direct reads left in HomeScreen.kt: $found", 0, found.size)
    }
    @Test fun readsHappenOnIoAndSeedFromTheLastResult() {
        val r = flat(src("ui/HomeReads.kt"))
        assertTrue(r.contains("Watchdog.isArmed(ctx)")); assertTrue(r.contains("filtersProblem(ctx)")); assertTrue(r.contains("@Volatilevarlast"))
        val h = flat(src("ui/HomeScreen.kt"))
        assertTrue(h.contains("scope.launch(Dispatchers.IO){valr=HomeReads.read("))
        assertTrue(h.contains("mutableStateOf(HomeReads.last.filtersBad)"))
        assertTrue(h.contains("mutableStateOf(HomeReads.last.notifOn)"))
    }
    @Test fun pollReadsOffMainAndKeepsTheCache() {
        val h = flat(src("ui/HomeScreen.kt"))
        assertTrue(h.contains("HomeReads.filtersNow(ctx)"))
        assertTrue(h.contains("HomeReads.last=HomeReads.last.copy(filtersBad="))
    }
}
