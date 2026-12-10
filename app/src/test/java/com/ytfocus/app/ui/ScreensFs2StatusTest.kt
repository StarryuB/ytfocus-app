package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.ytfocus.app.R
import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.vpn.YtVpnService
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Coverage added after the one-line Home notice: (1) the Status page with NO_PAGES + CANARY + QUIC all on, (2) the three
 * certificate-card notes (missing, paused, expiring in 29 days) as Home draws them, EN and VI at font 1.3 and 2.0, light and
 * dark. Nothing may be clipped. Private DNS is not covered here: PrivateDns.read reads the real system setting.
 * Written without a gradle run; whether it is RED on first run is unknown (see report).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ScreensFs2StatusTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "status" -> StatusPage(back = {})
            "cert" -> PageScaffold("YTFocus") {
                Card {
                    Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.home_cert_missing), value = "›")
                    RuleLine()
                    Entry(stringResource(R.string.setup_cert), note = stringResource(R.string.home_cert_paused), value = "›")
                    RuleLine()
                    Entry(stringResource(R.string.setup_cert), note = pluralStringResource(R.plurals.home_cert_expiring, 29, 29), value = "›")
                }
            }
        }
    }

    @After fun stop() { YtVpnService.isRunning.value = false; InjectEvidence.tracker.reset() }

    @Test fun statusAndCertNotesAreNotClipped() {
        InjectEvidence.tracker.reset()
        repeat(3) { InjectEvidence.tracker.youtubeConnect(0L) }
        InjectEvidence.tracker.quicDropped(1); InjectEvidence.tracker.canaryFired(1L)
        YtVpnService.isRunning.value = true
        harness.start()
        val failures = mutableListOf<String>()
        for (name in listOf("status", "cert")) for (lang in listOf("vi", "en")) for (scale in listOf(1.3f, 2.0f)) for (night in listOf(false, true)) {
            val c = Case(name, lang, scale, night)
            harness.show(c)
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(rule.onRoot().fetchSemanticsNode())
            val root = rule.onRoot().fetchSemanticsNode()
            val px = 2f // xhdpi, as ScreensFs2Test
            for (n in all) {
                if (harness.clipped(n)) failures += "${c.tag}: text clipped in $n"
                if (n.config.contains(SemanticsActions.OnClick)) {
                    val b = n.boundsInRoot
                    if (b.height > 0f && b.height < 48 * px - 1 && b.bottom < root.size.height - 1) failures += "${c.tag}: touch target ${b.height / px} dp high (< 48 dp)"
                    if (b.width > 0f && b.width < 48 * px - 1) failures += "${c.tag}: touch target ${b.width / px} dp wide (< 48 dp)"
                    if (b.right > root.size.width + 1) failures += "${c.tag}: clickable wider than screen"
                }
            }
        }
        assertTrue("clipped:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
