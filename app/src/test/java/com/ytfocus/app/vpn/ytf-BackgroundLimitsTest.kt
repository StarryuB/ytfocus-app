package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test
import com.ytfocus.app.vpn.BackgroundLimits.Note

class BackgroundLimitsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val home by lazy { read("src/main/java/com/ytfocus/app/ui/HomeScreen.kt", "app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt") }
    private val OK = 1; private val WHITE = 2; private val ON = BackgroundLimits.DATA_SAVER_ENABLED

    @Test fun restrictedBatteryShowsWhileTheFilterIsOnOrTheWatchdogIsArmed() {
        assertEquals(Note.BATTERY, BackgroundLimits.pick(true, OK, running = true, watchdogArmed = false))
        assertEquals(Note.BATTERY, BackgroundLimits.pick(true, OK, running = false, watchdogArmed = true))
        assertEquals("filter off and not armed: nothing to protect", Note.NONE, BackgroundLimits.pick(true, OK, running = false, watchdogArmed = false))
    }
    @Test fun dataSaverShowsOnlyWhileRunningAndNotWhitelisted() {
        assertEquals(Note.DATA_SAVER, BackgroundLimits.pick(false, ON, running = true, watchdogArmed = true))
        assertEquals(Note.NONE, BackgroundLimits.pick(false, WHITE, running = true, watchdogArmed = true))
        assertEquals(Note.NONE, BackgroundLimits.pick(false, OK, running = true, watchdogArmed = true))
        assertEquals("off: no connections to block", Note.NONE, BackgroundLimits.pick(false, ON, running = false, watchdogArmed = true))
    }
    @Test fun batteryWinsOverDataSaver() {
        assertEquals(Note.BATTERY, BackgroundLimits.pick(true, ON, running = true, watchdogArmed = true))
    }
    @Test fun nothingWhenAllIsWell() { assertEquals(Note.NONE, BackgroundLimits.pick(false, OK, true, true)) }

    @Test fun homeReadsTheStatesAndOpensTheRightSettings() {
        for (s in listOf("isBackgroundRestricted", "restrictBackgroundStatus", "BackgroundLimits.pick(", "ACTION_APPLICATION_DETAILS_SETTINGS", "ACTION_IGNORE_BACKGROUND_DATA_RESTRICTIONS_SETTINGS"))
            assertTrue(s, (home + read("src/main/java/com/ytfocus/app/ui/HomeReads.kt", "app/src/main/java/com/ytfocus/app/ui/HomeReads.kt")).contains(s))
    }
}
