package com.ytfocus.app.ui

import com.ytfocus.app.vpn.AutoStart
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The first open after a fresh install: the wizard marks setup done inside that same session, so the session state must
 * follow it, or the auto-start branch (want_on never chosen -> setup done -> the filter comes up without a tap) cannot run
 * until the next app open. The rig measured exactly that: tun0 down at 15 s on the first open, up in 1.7 s from the second.
 */
class FirstOpenSessionTest {
    @get:org.junit.Rule
    val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun src(p: String): String =
        listOf(File("app/src/main/java/com/ytfocus/app/$p"), File("src/main/java/com/ytfocus/app/$p")).first { it.isFile }.readText()

    private val main = src("MainActivity.kt")

    /** The wizard's own mark has to reach the state the auto-start effect reads. */
    @Test fun theWizardFinishTellsTheSessionSetupIsDone() {
        assertTrue(
            "MainActivity's setup branch must set setupState to true when the wizard finishes (SetupScreen already called markSetupDone)",
            Regex("""SetupScreen\(finish = \{ setupState\.value = true; screen = "home" \}\)""").containsMatchIn(main)
        )
    }

    /** Coming back to the app in the same process must re-read the cheap flag, so a wizard that finished in this session counts. */
    @Test fun aResumeRereadsSetupDoneUntilItIsTrue() {
        assertTrue(
            "MainActivity must re-read setupDoneFast on ON_RESUME while setupState is not true",
            Regex("""Lifecycle\.Event\.ON_RESUME[^\n]*\n?[^\n]*setupState\.value == true""").containsMatchIn(main) ||
                Regex("""setupState\.value == true\) return@LifecycleEventObserver""").containsMatchIn(main)
        )
        assertTrue(
            "the resume re-read must use setupDoneFast",
            Regex("""ON_RESUME[\s\S]{0,400}setupDoneFast\(""").containsMatchIn(main)
        )
    }

    /** The pure rule behind the re-read: true is sticky, a finished wizard wins over the stale false read at onCreate. */
    @Test fun setupStateAfterResumeIsStickyAndAdoptsAFinishedWizard() {
        assertEquals(true, com.ytfocus.app.vpn.setupStateAfterResume(true, false))
        assertEquals(true, com.ytfocus.app.vpn.setupStateAfterResume(true, null))
        assertEquals(true, com.ytfocus.app.vpn.setupStateAfterResume(false, true))
        assertEquals(false, com.ytfocus.app.vpn.setupStateAfterResume(false, false))
        assertEquals(null, com.ytfocus.app.vpn.setupStateAfterResume(null, null))
    }

    /** The decision itself, in the order the first open happens: setup finishes, the filter is not up, want_on is null. */
    @Test fun aFirstOpenThatJustFinishedSetupStartsTheFilter() {
        assertTrue("setup done + not running + want_on null must start", AutoStart.shouldStart(null, running = false, setupDone = true))
        assertTrue("a finished wizard after the stale false read still starts",
            AutoStart.shouldStart(null, running = false, setupDone = com.ytfocus.app.vpn.setupStateAfterResume(false, true)!!))
    }
}
