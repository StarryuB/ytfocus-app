package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* lane battery-wakeups: the healthy watchdog tick clears two episode flags every 5 minutes (WatchdogReceiver: the lockdown flag and the alert flag through WatchdogRestart.onTickRunning). A SharedPreferences commit is a synchronous file write, so a set to the value already stored must not write: 2 commits per tick is 576 a day for nothing (docs/BATTERY_WAKEUPS.md). */
class WatchdogFlagWriteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun aSetToTheStoredValueNeedsNoWrite() {
        assertFalse("already false: nothing to write", flagWriteNeeded(false, false))
        assertTrue("false -> true", flagWriteNeeded(false, true))
        assertTrue("true -> false", flagWriteNeeded(true, false))
        assertFalse("already true: nothing to write", flagWriteNeeded(true, true))
    }

    @Test fun everyEpisodeFlagSetterGoesThroughTheGuard() {
        val wd = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt")
        assertEquals("all five episode flags write through flagWrite", 5, Regex("set\\(v\\)\\{flagWrite\\(p,[A-Z0-9_]+,v\\)\\}").findAll(wd).count())
        assertFalse("no episode flag setter commits directly any more", wd.contains("set(v){p.edit().putBoolean("))
    }
}
