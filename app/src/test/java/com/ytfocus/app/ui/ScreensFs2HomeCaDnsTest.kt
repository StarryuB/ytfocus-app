package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.ytfocus.app.vpn.PrivateDnsMode
import com.ytfocus.app.vpn.YtVpnService
import com.ytfocus.app.proxy.CaTrustState
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The real HomeScreen with the certificate EXPIRING (installed, 29 days left) and, in a second pass, a strict Private DNS
 *  note while running: EN and VI, font 1.3 and 2.0, light and dark, nothing clipped. Written without a gradle run. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ScreensFs2HomeCaDnsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "home-ca" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {},
                caInstalledOverride = true, caDaysOverride = 29, privateDnsOverride = PrivateDnsMode.OFF)
            "home-dns" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {},
                caInstalledOverride = true, caDaysOverride = 400, privateDnsOverride = PrivateDnsMode.STRICT)
        }
    }

    /* caNote gives PAUSED priority over EXPIRING; the global defaults to false but another test in the JVM may leave it true */
    @Before fun reset() { CaTrustState.onFilterStopped() }

    @After fun stop() { YtVpnService.isRunning.value = false; CaTrustState.onFilterStopped() }

    @Test fun expiringCertAndStrictDnsAreNotClipped() {
        YtVpnService.isRunning.value = true
        harness.start()
        val failures = mutableListOf<String>()
        for (name in listOf("home-ca", "home-dns")) for (lang in listOf("vi", "en")) for (scale in listOf(1.3f, 2.0f)) for (night in listOf(false, true)) {
            val c = Case(name, lang, scale, night)
            harness.show(c)
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(rule.onRoot().fetchSemanticsNode())
            for (n in all) if (harness.clipped(n)) failures += "${c.tag}: text clipped in $n"
        }
        assertTrue("clipped:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
