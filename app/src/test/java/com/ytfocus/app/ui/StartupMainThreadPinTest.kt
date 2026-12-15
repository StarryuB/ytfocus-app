package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.*
import org.junit.Test

/** lane/perf: cold-start structure pin, from the machine-Y measurement on 2026-12-13 (RC19 tip + temporary marks):
 *  process start -> first frame 69-94 ms, ActivityTaskManager Displayed 154-241 ms, and the one main-thread wait in onCreate is
 *  Filters.init at 5-10 ms. Nothing here is a timing assertion (a JVM test cannot time a phone); it pins the SHAPE that keeps those
 *  numbers: no disk I/O, no JSON parse, no runBlocking and no second blocking wait on the startup path, the filter list load stays
 *  bounded at 3 s and runs before composition, and the CA store scan stays off Main. Source-text test like SetupDoneOffMainTest. */
class StartupMainThreadPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val main = SrcPin.flatOf("src/main/java/com/ytfocus/app/MainActivity.kt")
    /** onCreate runs to the end of the file today; a function added after it is covered too, which only makes the pin stricter. */
    private val onCreate = main.substring(main.indexOf("overridefunonCreate(savedInstanceState:Bundle?){").also {
        if (it < 0) throw AssertionError("onCreate not found (renamed? update the pin)")
    })

    @Test fun noBlockingWaitOnTheStartupPath() {
        assertFalse("runBlocking on the startup path", onCreate.contains("runBlocking"))
        assertFalse("Thread.sleep on the startup path", onCreate.contains("Thread.sleep"))
        assertFalse("a latch wait on the startup path", onCreate.contains("CountDownLatch") || onCreate.contains(".await("))
        assertFalse("joining a worker thread on the startup path", onCreate.contains(".join()"))
    }

    @Test fun noFileOrJsonWorkOnMainDirectly() {
        /* Filters.init is the one allowed wait: it moves the reads to a daemon thread and caps the wait (FilterList.kt initFrom). */
        val allowed = onCreate.replace("com.ytfocus.app.inject.Filters.init(applicationContext)", "")
        for (bad in listOf("File(", "assets.open(", "FileInputStream", "FileOutputStream", "openFileInput(", "openFileOutput(",
                           "JSONObject(", "JSONArray(", "readText(", "readBytes(")) {
            assertFalse("direct $bad on the startup path: move it to Dispatchers.IO or behind Filters.init", allowed.contains(bad))
        }
    }

    @Test fun filterListIsTheOneBoundedWaitAndItRunsBeforeComposition() {
        /* Before setContent, not after: Home reads the list while composing (HomeAttention.filtersProblem -> Filters.emptyAfterInit(),
           Filters.lastSuccessMs), and with no store yet lastSuccessMs would open the stamp file on Main. The wait is capped at 3 s. */
        val at = onCreate.indexOf("com.ytfocus.app.inject.Filters.init(applicationContext)")
        assertTrue("Filters.init must stay on the startup path", at >= 0)
        val setContent = onCreate.indexOf("setContent{")
        assertTrue("setContent must still be there", setContent >= 0)
        assertTrue("Filters.init must run before setContent", at < setContent)
        assertFalse("the UI path must not pass its own budget (the 3 s default is the ceiling)", onCreate.contains("budgetMs="))
        val list = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/FilterList.kt")
        assertTrue("the filter-list init budget must stay at or under 3 s", list.contains("budgetMs:Long=3_000L"))
    }

    @Test fun caStoreScanStaysOffMain() {
        val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
        var i = home.indexOf("isCaInstalledOrNull(")
        var seen = 0
        while (i >= 0) {
            seen++
            val before = home.substring(maxOf(0, i - 200), i)
            assertTrue("isCaInstalledOrNull near $i must run on Dispatchers.Default or IO, never on Main",
                before.contains("Dispatchers.Default)") || before.contains("Dispatchers.IO)"))
            i = home.indexOf("isCaInstalledOrNull(", i + 1)
        }
        assertTrue("the deferred CA scan is expected to still exist", seen >= 1)
    }
}

