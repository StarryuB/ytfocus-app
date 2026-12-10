package com.ytfocus.app.ui

import android.content.Context
import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.proxy.CaTrustState
import com.ytfocus.app.vpn.PrivateDnsMode
import com.ytfocus.app.vpn.YtVpnService
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Home on a 320 dp screen at font scale 2.0 (and 1.3): Attention card, the new status-line strings and the Topics row.
 *  Nothing ellipsized, the page scrolls, the Start/Stop button can be scrolled into view. Written without a gradle run. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class ScreensHomeAttentionFontTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            /* running, certificate missing: status line "needs the certificate" + Attention CERT_MISSING */
            "home-missing" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {},
                caInstalledOverride = false, caDaysOverride = 400, privateDnsOverride = PrivateDnsMode.STRICT)
            /* running, certificate fine, expiring: status "On" + Attention row with the plural */
            "home-expiring" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {},
                caInstalledOverride = true, caDaysOverride = 3, privateDnsOverride = PrivateDnsMode.STRICT)
            else -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {},
                caInstalledOverride = true, caDaysOverride = 400, privateDnsOverride = PrivateDnsMode.OFF)
        }
    }

    @Before fun reset() { CaTrustState.onFilterStopped() }
    @After fun stop() { YtVpnService.isRunning.value = false; CaTrustState.onFilterStopped() }

    private fun localized(lang: String, scale: Float): Context {
        val base = ApplicationProvider.getApplicationContext<Context>()
        return base.createConfigurationContext(Configuration(base.resources.configuration).apply { setLocale(Locale(lang)); fontScale = scale })
    }

    @Test fun homeFitsAt320dpAndFontScale2() {
        val failures = mutableListOf<String>()
        harness.start()
        for (running in listOf(true, false)) for (name in listOf("home-missing", "home-expiring", "home-plain")) for (lang in listOf("vi", "en")) for (scale in listOf(1.3f, 2.0f)) {
            YtVpnService.isRunning.value = running
            val c = Case(name, lang, scale, false)
            harness.show(c)
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(rule.onRoot().fetchSemanticsNode())
            for (n in all) if (harness.clipped(n)) failures += "${c.tag} running=$running: text clipped in $n"
            /* the main button is still reachable: scroll it into view */
            val label = localized(lang, scale).getString(if (running) R.string.stop_filter else R.string.start_filter)
            try { rule.onNode(hasText(label) and hasClickAction()).performScrollTo().assertIsDisplayed() }
            catch (e: AssertionError) { failures += "${c.tag} running=$running: main button not reachable: ${e.message?.take(80)}" }
        }
        assertTrue("home layout problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
