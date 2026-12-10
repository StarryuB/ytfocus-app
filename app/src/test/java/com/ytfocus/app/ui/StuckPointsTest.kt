package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.ytfocus.app.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * "Where can a new user get stuck, and is there a one-tap way out" fixes. Written without a gradle run; expected RED (compile) on eeffede.
 *  - VPN consent refused inside the wizard: the wizard must say so (Home already does).
 *  - Always-on VPN with "block connections without VPN": when the filter is stopped the phone has no network; the Always-on row on Home
 *    must say that and still be the one-tap way to VPN settings.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class StuckPointsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c ->
        SetupBody(3, "YTFocus-CA-2b7c2793.pem", showCaSteps = true, caStepsRes = R.string.setup_cert_steps_14,
            onAllow = {}, onCert = {}, onVpn = {}, onBattery = {}, onSkip = {}, onFinish = {}, vpnDenied = c.name == "denied")
    }

    private fun texts(): List<String> {
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
        walk(rule.onRoot().fetchSemanticsNode())
        return all.flatMap { n -> n.config.getOrNull(SemanticsProperties.Text)?.map { it.text } ?: emptyList() }
    }

    @Test fun wizardSaysWhenVpnPermissionWasRefused() {
        harness.start()
        harness.show(Case("plain", "en", 1.0f, false)); rule.waitForIdle()
        assertTrue("no denial note before a refusal", texts().none { it.contains("VPN permission denied") })
        harness.show(Case("denied", "en", 1.0f, false)); rule.waitForIdle()
        assertTrue("denial note shown after a refusal", texts().any { it.contains("VPN permission denied") })
    }
}
