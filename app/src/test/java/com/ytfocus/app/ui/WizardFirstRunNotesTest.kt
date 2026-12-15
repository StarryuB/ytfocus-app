package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * The two things the first real-device run of 2026-12-14 added to the wizard, both about what happens around the
 * certificate rather than about the step order:
 * 1. a browser reads the Android trust store when its process starts, so the first page opened right after the CA
 *    install is not filtered (rig: css=0, then css=1 after a force-stop and reopen). Step 2 now says to close and
 *    reopen the browser; the app does not kill other apps' processes for it (that would add a permission).
 * 2. Not now on the battery exemption leaves the app off the deviceidle whitelist, so Doze may pause the filter.
 *    The skip on step 1 says so before it is tapped.
 */
class WizardFirstRunNotesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = listOf(File("src/main/$p"), File("app/src/main/$p")).first { it.isFile }.readText()
    private fun flat(p: String) = src(p).replace(Regex("\\s+"), "")
    private fun block(step: Int): String {
        val body = src("java/com/ytfocus/app/ui/SetupScreen.kt").substringAfter("internal fun SetupBody(")
        val a = body.indexOf("\n            " + step + " -> {")
        val b = body.indexOf("\n            " + (step + 1) + " -> {")
        return body.substring(a, if (b > 0) b else body.indexOf("\n            else -> BigButton("))
    }

    @Test fun theCertificateStepSaysTheBrowserMustBeReopened() {
        val s2 = block(2)
        assertTrue("step 2 draws the note", s2.contains("Label(stringResource(R.string.setup_browser_restart_note)"))
        assertTrue("and it comes after the CA steps, so it reads as the last instruction",
            s2.indexOf("setup_browser_restart_note") > s2.indexOf("caStepsRes"))
    }

    @Test fun skippingTheBatteryExemptionSaysWhatItCosts() {
        val s1 = block(1)
        assertTrue("step 1 draws the note only when the battery exemption is what is left", s1.contains("if (!needNotif) Label(stringResource(R.string.setup_skip_battery_note)"))
        assertTrue("after the skip action", s1.indexOf("setup_skip_battery_note") > s1.indexOf("R.string.setup_skip)"))
    }

    @Test fun bothNotesExistInEnglishAndVietnamese() {
        for (v in listOf("res/values/strings.xml", "res/values-vi/strings.xml")) {
            val x = src(v)
            for (k in listOf("setup_browser_restart_note", "setup_skip_battery_note"))
                assertTrue("$v/$k", Regex("name=\"" + k + "\">[^<]{10,}</string>").containsMatchIn(x))
        }
    }

    @Test fun theWizardDoesNotKillOtherApps() {
        val s = flat("java/com/ytfocus/app/ui/SetupScreen.kt")
        assertFalse("no killBackgroundProcesses in the wizard", s.contains("killBackgroundProcesses"))
        val m = flat("AndroidManifest.xml")
        assertFalse("and no permission to kill other apps' processes", m.contains("KILL_BACKGROUND_PROCESSES"))
    }

    @Test fun theNotesAreNotLiveRegionsSoTheWizardKeepsItsSix() {
        /* the live-region count is a pin in tools/setup-flow-test.js (6): informational notes are read on focus, not announced */
        val body = src("java/com/ytfocus/app/ui/SetupScreen.kt").substringAfter("internal fun SetupBody(")
        assertEquals(6, Regex("liveRegion = LiveRegionMode\\.Polite").findAll(body).count())
    }
}
