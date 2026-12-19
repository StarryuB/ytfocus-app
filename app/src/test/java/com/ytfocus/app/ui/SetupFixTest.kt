package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupFixTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = File("src/main/$p").readText().replace(Regex("\\s+"), "")
    private val ui = "java/com/ytfocus/app/ui/"
    private fun res(v: String) = File("src/main/res/$v/strings.xml").readText()
    private fun text(v: String, k: String) = Regex("name=\"$k\">([^<]*)<").find(res(v))!!.groupValues[1]

    // (1) setup done
    @Test fun upgradeWithCaAndEarlierRunMigrates() = assertTrue(SetupFlow.shouldMigrate(false, true, true))
    @Test fun caAloneDoesNotMigrate() = assertFalse(SetupFlow.shouldMigrate(false, true, false))
    @Test fun earlierRunWithoutCaDoesNotMigrate() = assertFalse(SetupFlow.shouldMigrate(false, false, true))
    @Test fun alreadyDoneNeedsNoMigration() = assertFalse(SetupFlow.shouldMigrate(true, true, true))
    @Test fun setupDoneNoLongerTrustsTheCaAlone() =
        assertFalse(flat(ui + "SetupScreen.kt").contains("getBoolean(DONE,false)||isCaInstalled"))
    @Test fun serviceRemembersThatItRan() =
        assertTrue(flat("java/com/ytfocus/app/vpn/YtVpnService.kt").contains("SetupFlow.markVpnRan(this)"))

    // (2) VPN refused
    @Test fun vpnStepHasTryAgainFailureAndSettingsAfterSecondRefusal() {
        val s = flat(ui + "SetupScreen.kt")
        for (k in listOf("vpnDeniedCountbyrememberSaveable", "R.string.vpn_try_again", "R.string.vpn_failed",
            "R.string.setup_vpn_settings", "onVpnSettings={openVpnSettings{", "vpnFailed=true", "vpnDeniedCount>=2"))
            assertTrue("missing $k", s.contains(k))
    }
    @Test fun newStringsExistInBothLanguages() {
        for (v in listOf("values", "values-vi")) for (k in listOf("vpn_try_again", "setup_vpn_settings", "setup_allow_unrestricted"))
            assertTrue("$v/$k", res(v).contains("name=\"$k\""))
    }

    // (4) back
    @Test fun backFromASubPageGoesHome() {
        val s = flat("java/com/ytfocus/app/MainActivity.kt")
        assertTrue(s.contains("BackHandler(enabled=screen!=\"home\"&&screen!=\"setup\")"))
        assertTrue(s.contains("NavBack.target(screen,certFrom,topicsFrom)"))
    }

    // (5) wizard text
    @Test fun screenOneAsksForWhicheverPermissionIsMissing() {
        val s = flat(ui + "SetupScreen.kt")
        val step1 = s.substringAfter("1->{").substringBefore("2->{")
        assertTrue("screen 1 asks for notifications when they are missing", step1.contains("if(needNotif)BigButton(stringResource(R.string.setup_allow)){onAllow()}"))
        assertTrue("and for the battery exemption when they are not", step1.contains("elseBigButton(stringResource(R.string.setup_allow_unrestricted)){onBattery()}"))
    }
    @Test fun stepCountIsOneLineInTheHeader() {
        /* The counter sits at the right end of the header, as Hex's own setup does (owner, 19/12: three 4 dp bars out,
           "Step 1 of 3" in), and it is still spoken: one use of the resource, one label, its own stateDescription.
           It is never a second block under the title. */
        val setup = flat(ui + "SetupScreen.kt"); assertEquals(1, Regex("setup_step_of").findAll(setup).count())
        assertTrue(setup.contains("valprogressLabel=stringResource(R.string.setup_step_of,"))
        assertTrue(setup.contains("trailing={"))
        assertTrue(setup.contains("stateDescription=progressLabel"))
        assertFalse(setup.contains("R.color.rule)))"))
    }
    /* The body Label wraps (lines = Int.MAX_VALUE) so a step can say what to choose; it stays short enough for two lines in the 288 dp column. */
    @Test fun wizardBodiesAreShortAndWrapFreely() {
        for (v in listOf("values", "values-vi")) for (k in (1..5).map { "setup_b$it" })
            assertTrue("$v/$k ${text(v, k).length}", text(v, k).length <= 60)
        assertTrue(flat(ui + "SetupScreen.kt").contains("Label(stringResource(bodyRes),size=HexTokens.BodySp,muted=true,lines=Int.MAX_VALUE)"))
    }
}
