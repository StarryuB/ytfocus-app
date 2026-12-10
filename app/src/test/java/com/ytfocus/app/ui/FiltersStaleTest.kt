package com.ytfocus.app.ui

import com.ytfocus.app.inject.FilterStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.io.File as F

/** Offline for a long time is reported (Status only) after 14 days without a successful refresh. */
class FiltersStaleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val day = 24L * 60 * 60 * 1000
    private val now = 100 * day

    @Test fun thresholdIsFourteenDays() = assertEquals(14 * day, FILTERS_STALE_MS)

    @Test fun staleOnlyAfterFourteenDaysSinceTheLastSuccess() {
        assertFalse(filtersStale(lastSuccessMs = now - 14 * day, installedMs = 0L, now = now))
        assertTrue(filtersStale(lastSuccessMs = now - 14 * day - 1, installedMs = 0L, now = now))
        assertFalse(filtersStale(now - 2 * day, 0L, now))
    }

    @Test fun neverSucceededCountsFromTheInstall() {
        assertFalse(filtersStale(0L, now - 3 * day, now))
        assertTrue(filtersStale(0L, now - 30 * day, now))
    }

    @Test fun unknownTimesAreNotAnAccusation() {
        assertFalse(filtersStale(0L, 0L, now))
        assertFalse(filtersStale(now + day, 0L, now))   /* a clock that went backwards */
    }

    @Test fun successIsKeptInTheCacheFolder() {
        val dir = File(Files.createTempDirectory("stale").toFile(), "filters")
        val s = FilterStore(dir)
        assertEquals(0L, s.lastSuccess())
        s.markSuccess(12345L)
        assertEquals(12345L, FilterStore(dir).lastSuccess())
        s.clear()
        assertEquals(0L, FilterStore(dir).lastSuccess())
    }

    private fun src(p: String) = listOf(F("src/main/java/com/ytfocus/app/$p"), F("app/src/main/java/com/ytfocus/app/$p")).first { it.exists() }.readText()

    @Test fun refreshRecordsSuccessAndStatusReadsIt() {
        val fl = src("inject/FilterList.kt")
        assertTrue(fl.contains("markSuccess("))
        assertTrue(src("ui/HomeAttention.kt").let { it.contains("filtersStale(") && it.contains("Filters.lastSuccessMs(") })
        assertTrue(src("ui/HomeReads.kt").contains("filtersProblem("))
    }
}
