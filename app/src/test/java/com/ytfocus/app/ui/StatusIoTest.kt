package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/status-io. filtersProblem(ctx) reads PackageManager and a file; the Status page called it on the main thread (first composition, resume,
 * and the retry poll). It must run on Dispatchers.IO, and the page must not say "nothing to report" before that first read is back.
 * RED: three direct calls on main, no filtersKnown gate. NOT RUN (no gradle by instruction).
 */
class StatusIoTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = listOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt", "app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt").map(::File).first { it.exists() }.readText()

    @Test fun everyFiltersProblemCallRunsOnIo() {
        /* the reads moved into HomeReads: HomeScreen no longer calls filtersProblem(ctx) itself, it goes through HomeReads.filtersNow (IO) or HomeReads.read (run on IO) */
        assertFalse("HomeScreen must not call filtersProblem(ctx) directly", Regex("""filtersProblem\(ctx\)""").containsMatchIn(src))
        val reads = listOf("src/main/java/com/ytfocus/app/ui/HomeReads.kt", "app/src/main/java/com/ytfocus/app/ui/HomeReads.kt").map(::File).first { it.exists() }.readText()
        assertTrue(reads.contains("withContext(kotlinx.coroutines.Dispatchers.IO) { filtersProblem(ctx) }"))
        assertTrue("Status page and Home read through HomeReads.filtersNow / HomeReads.read", Regex("""HomeReads\.(filtersNow|read)\(ctx""").findAll(src).count() >= 3)
        assertTrue("HomeReads.read runs inside scope.launch(Dispatchers.IO)", Regex("""launch\(Dispatchers\.IO\) \{ val r = HomeReads\.read\(""").findAll(src).count() >= 2)
    }
    @Test fun firstReadIsAwaitedBeforeNone() {
        assertTrue(src.contains("var filtersKnown by remember { mutableStateOf(false) }"))
        assertTrue(src.contains("statusNone(list, if (filtersKnown) certInstalled else null)"))
    }
    @Test fun retryPollStillRereadsThroughFiltersBadAfter() {
        assertTrue(src.contains("filtersBadAfter(refreshOk = filtersRefreshOk(com.ytfocus.app.inject.Filters.lastOutcome), stillProblem = "))
    }
}
