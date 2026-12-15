package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Setup wizard step 3 uses the same ConsentPolicy as Home; a refusal shows vpn_denied (polite live region) and keeps Start for a retry. Source scans. */
class A11ySweep16Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val dir = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val setup = File(dir, "SetupScreen.kt").readText()

    @Test fun launcherUsesTheSharedPolicy() {
        val cb = setup.substringAfter("val vpnLauncher").substringBefore("// step:")
        assertTrue("ConsentPolicy.of(res.resultCode) in the wizard", cb.contains("ConsentPolicy.of(res.resultCode)"))
        assertTrue("no raw RESULT_OK compare left in the VPN callback", !cb.contains("Activity.RESULT_OK"))
        assertTrue("denied state is saved across rotation", setup.contains("var vpnDenied by rememberSaveable"))
    }

    @Test fun deniedKeepsStartAndAnnouncesNote() {
        val s3 = setup.substringAfter("            3 -> {").substringBefore("            else -> ")
        assertTrue("Start button stays", s3.contains("BigButton(stringResource(R.string.setup_start)) { onVpn() }"))
        assertTrue("note uses the same string as Home", s3.contains("R.string.vpn_denied"))
        assertTrue("note is a polite live region", s3.contains("liveRegion = LiveRegionMode.Polite"))
        assertTrue("note is not shown without a refusal", s3.contains("if (vpnDenied)"))
        assertEquals("the dialog is only opened from the button", 1, Regex("vpnLauncher\\.launch\\(").findAll(setup).count())
    }
}
