package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test

class BgNoteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun homeReadsWatchdogArmedOnResumeNotInComposition() {
        val s = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
        val r = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeReads.kt")
        /* the only read is in HomeReads.read (Dispatchers.IO at resume); the screens assign it from the result and start from HomeReads.last */
        assertTrue(!s.contains("Watchdog.isArmed(") && r.split("Watchdog.isArmed(ctx)").size - 1 == 1)
        assertTrue(s.contains("armed=r.armed") && s.contains("vararmedbyremember{mutableStateOf(HomeReads.last.armed)}") && !s.contains("valarmed="))
    }
}
