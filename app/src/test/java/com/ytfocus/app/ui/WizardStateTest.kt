package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Rotation, a language change (recreate()) and dark mode all recreate MainActivity (the manifest has no configChanges). The wizard step is
   derived from the real system state (permission, CA, VPN, battery), so it survives. What was lost with `remember`: the "skip" choices, the CA
   fallback flag and the current screen. After skipping notifications, one rotation sent the user back to step 1. */
class WizardStateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg c: String) = c.map(::File).first { it.exists() }.readText().filterNot { it.isWhitespace() }
    private fun setup() = read("src/main/java/com/ytfocus/app/ui/SetupScreen.kt", "app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt")
    private fun main() = read("src/main/java/com/ytfocus/app/MainActivity.kt", "app/src/main/java/com/ytfocus/app/MainActivity.kt")
    private val SAVEABLE = "importandroidx.compose.runtime.saveable.rememberSaveable"

    @Test fun skipChoicesSurviveRecreation() {
        val s = setup()
        assertTrue(s.contains(SAVEABLE))
        for (v in listOf("skippedNotif", "skippedBattery", "skippedCert", "certFallback"))
            assertTrue("$v", s.contains("var${v}byrememberSaveable{mutableStateOf(false)}"))
    }
    @Test fun currentScreenAndEditedTopicSurviveRecreation() {
        val m = main()
        assertTrue(m.contains(SAVEABLE))
        assertTrue(m.contains("varscreenbyrememberSaveable{mutableStateOf(NotifTargets.screenFor("))
        assertTrue(m.contains("vareditingbyrememberSaveable{mutableStateOf(-1)}"))
    }

    /** Pins. */
    @Test fun skippedNotificationsDoNotSendTheUserBackToStep1() {
        assertEquals(SetupFlow.CERT, SetupFlow.stepFor(false, false, false, true, false, skippedNotif = true))
        assertEquals(SetupFlow.NOTIF, SetupFlow.stepFor(false, false, false, false, false, skippedNotif = false))
    }
    @Test fun stepIsAPureFunctionOfSystemStateAndSkips() {
        for (bits in 0 until 64) {
            val n = bits and 1 != 0; val c = bits and 2 != 0; val r = bits and 4 != 0; val b = bits and 8 != 0; val sb = bits and 16 != 0; val sn = bits and 32 != 0
            val a = SetupFlow.stepFor(n, c, r, b, sb, sn)
            assertEquals(a, SetupFlow.stepFor(n, c, r, b, sb, sn))
            assertTrue(a in SetupFlow.NOTIF..SetupFlow.DONE)
            if (a == SetupFlow.DONE) assertTrue("done needs CA and VPN", c && r)
            /* screen 1 is passed only when notifications AND the battery exemption are handled */
            if (!c && (n || sn) && (b || sb)) assertEquals(SetupFlow.CERT, a)
        }
    }
    @Test fun theStepItselfIsNeverStoredOnlyDerived() {
        val s = setup()
        assertTrue(s.contains("valstep=SetupFlow.stepFor("))
        assertFalse(s.contains("varstepby"))
    }
    @Test fun activityIsReallyRecreatedSoTheStateMatters() {
        val m = listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").map(::File).first { it.exists() }.readText()
        assertFalse(m.contains("configChanges"))
    }
}
