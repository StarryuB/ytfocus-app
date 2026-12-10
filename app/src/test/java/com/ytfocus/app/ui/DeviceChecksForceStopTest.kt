package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** device-checks.md section 1 must not say force-stop from Settings restarts the watchdog test: a force-stop clears the watchdog alarm (sections C and F, docs/RESTART_PATHS.md row 5), so the check kills the process with adb. */
class DeviceChecksForceStopTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun watchdogCheckKillsWithAdbNotForceStop() {
        val d = file("docs/device-checks.md")
        val line = d.lineSequence().first { it.startsWith("- Check (Android 12 or 12L): turn the filter on") }
        assertTrue(line.contains("`adb shell am kill com.ytfocus.app`") && line.contains("not force-stop from Settings, which clears the watchdog alarm"))
        assertTrue(!line.contains("(or force-stop from Settings)"))
        assertTrue(file("docs/RESTART_PATHS.md").contains("the system clears the alarms and does not restart a force-stopped app"))
    }
}
