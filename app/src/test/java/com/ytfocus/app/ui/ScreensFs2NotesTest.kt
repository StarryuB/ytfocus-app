package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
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

/** Home while the filter runs, with the no-page warning, the QUIC note and the canary note all on, in Vietnamese at font scale 1.0 and 2.0:
 *  none of the three notes may be clipped. (ScreensFs2Test shows Home stopped, where these lines do not exist.) */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ScreensFs2NotesTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c ->
        if (c.name == "home") HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {})
    }

    @After fun stop() { YtVpnService.isRunning.value = false; InjectEvidence.tracker.reset() }

    @Test fun runningHomeNotesAreNotClipped() {
        InjectEvidence.tracker.reset()
        repeat(3) { InjectEvidence.tracker.youtubeConnect(0L) }      /* 3 connects, first at t=0, no page: warn */
        InjectEvidence.tracker.quicDropped(1); InjectEvidence.tracker.canaryFired(1L)
        YtVpnService.isRunning.value = true
        harness.start()
        val failures = mutableListOf<String>()
        for (scale in listOf(1.0f, 2.0f)) for (night in listOf(false, true)) {
            val c = Case("home", "vi", scale, night)
            harness.show(c)
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(rule.onRoot().fetchSemanticsNode())
            for (n in all) if (harness.clipped(n)) failures += "${c.tag}: text clipped in $n"
        }
        assertTrue("clipped notes:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
