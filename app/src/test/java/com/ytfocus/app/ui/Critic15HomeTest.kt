package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/critic15-home. (6) filtersBadAfter was always called with refreshOk = false: the refresh result (Filters.lastOutcome) now feeds it,
 * the success is recorded before the outcome, and the 2 s poll stops after FILTERS_POLL_MAX tries. (10) HomeScreen does not read the
 * watchdog prefs while composing: the first values are defaults and ON_RESUME (and a replayed resume) fills them.
 * RED: filtersRefreshOk and FILTERS_POLL_MAX do not exist (compile error); the scans fail on the old code. NOT RUN (no gradle).
 */
class Critic15HomeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun src(p: String) = file("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").readText()
    private fun flat(s: String) = s.replace(Regex("\\s+"), " ")

    @Test fun onlyUpdatedOrUnchangedCountAsRefreshOk() {
        assertTrue(filtersRefreshOk(com.ytfocus.app.inject.FilterUpdater.Outcome.UPDATED)); assertTrue(filtersRefreshOk(com.ytfocus.app.inject.FilterUpdater.Outcome.UNCHANGED))
        assertFalse(filtersRefreshOk(com.ytfocus.app.inject.FilterUpdater.Outcome.REJECTED)); assertFalse(filtersRefreshOk(com.ytfocus.app.inject.FilterUpdater.Outcome.STALE)); assertFalse(filtersRefreshOk(com.ytfocus.app.inject.FilterUpdater.Outcome.OFFLINE)); assertFalse(filtersRefreshOk(com.ytfocus.app.inject.FilterUpdater.Outcome.SKIPPED)); assertFalse(filtersRefreshOk(null))
    }
    @Test fun pollIsBounded() { assertTrue(FILTERS_POLL_MAX in 5..30) }
    @Test fun pollStopSourcePin() {
        val h = flat(src("ui/HomeScreen.kt"))
        assertFalse("refreshOk must not be the constant false", h.contains("refreshOk = false"))
        assertFalse("refreshOk must not be hardcoded either way", h.contains("refreshOk = true"))
        assertTrue(h.contains("filtersBadAfter(refreshOk = filtersRefreshOk(com.ytfocus.app.inject.Filters.lastOutcome)"))
        assertTrue(h.contains("tries < FILTERS_POLL_MAX"))
    }
    @Test fun successIsRecordedBeforeTheOutcome() {
        val f = flat(src("inject/FilterList.kt"))
        val mark = f.indexOf("s.markSuccess(System.currentTimeMillis())")
        val out = f.indexOf("lastOutcome = o")
        assertTrue(mark in 0 until out)
    }
    @Test fun homeDoesNotReadWatchdogPrefsWhileComposing() {
        val h = flat(src("ui/HomeScreen.kt"))
        assertFalse(h.contains("mutableStateOf(com.ytfocus.app.vpn.Watchdog.isArmed(ctx))"))
        assertFalse(h.contains("mutableStateOf(com.ytfocus.app.vpn.Watchdog.consecutiveDown(ctx))"))
        assertFalse(h.contains("mutableStateOf(filtersProblem(ctx))"))
        assertTrue(src("ui/HomeReads.kt").replace(Regex("\\s+"), "").contains("armed=com.ytfocus.app.vpn.Watchdog.isArmed(ctx)"))   /* the read moved to HomeReads.read (IO); flat() keeps single spaces */
    }
}
