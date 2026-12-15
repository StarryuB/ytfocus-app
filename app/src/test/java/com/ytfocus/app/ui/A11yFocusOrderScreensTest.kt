package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.ytfocus.app.inject.InjectEvidence
import com.ytfocus.app.vpn.YtVpnService
import java.io.File
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * a11y reading order, focus order and keyboard reach on the three screens that had no test of their own:
 * Topics, Certificate and Status.
 * A11ySemanticsTest already reads every screen's merged tree for names, roles and states; ScreensFs2Test and
 * ScreensFs2StatusTest measure clipping and 48 dp targets. What was not pinned per screen is the order a keyboard
 * or TalkBack walks those pages in, and that every tap target on them can take focus at all. Rendered semantics tree
 * under Robolectric plus a text scan of the sources; no hardware keyboard and no TalkBack run.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class A11yFocusOrderScreensTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val screens = listOf("topics", "cert", "status")

    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "topics" -> TopicsPage(back = {}, edit = {})
            "cert" -> CertScreen(back = {})
            "status" -> StatusPage(back = {})
            else -> {}
        }
    }

    @After fun stop() { YtVpnService.isRunning.value = false; InjectEvidence.tracker.reset() }

    private fun ui(n: String) = listOf(File("src/main/java/com/ytfocus/app/ui/$n"), File("app/src/main/java/com/ytfocus/app/ui/$n")).first { it.exists() }.readText()

    private fun walk(n: SemanticsNode, out: MutableList<SemanticsNode>) { out += n; n.children.forEach { walk(it, out) } }

    /* the tap targets, in the order the semantics tree holds them: the order TalkBack swipes and Tab presses follow */
    private fun tapTargets(): List<SemanticsNode> {
        val all = mutableListOf<SemanticsNode>()
        walk(rule.onRoot().fetchSemanticsNode(), all)
        return all.filter { it.config.contains(SemanticsActions.OnClick) || it.config.getOrNull(SemanticsProperties.ToggleableState) != null }
    }

    private fun spokenName(n: SemanticsNode): String {
        val d = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
        return (d + " " + t).trim()
    }

    private fun seedStatus() {
        InjectEvidence.tracker.reset()
        repeat(3) { InjectEvidence.tracker.youtubeConnect(0L) }
        InjectEvidence.tracker.canaryFired(1L)
        YtVpnService.isRunning.value = true
    }

    /* The layout is one column and nothing carries a traversal index, so the walk order is the drawing order:
       a tap target may share its top with the one before it, it may not start above it. A page that composes a
       control out of visual order makes Tab and TalkBack jump up the page. */
    @Test fun tapTargetsAreWalkedDownThePage() {
        seedStatus()
        harness.start()
        val problems = mutableListOf<String>()
        for (name in screens) for (lang in listOf("en", "vi")) {
            val c = Case(name, lang, 1.0f, false)
            harness.show(c)
            val targets = tapTargets()
            if (targets.isEmpty()) problems += "${c.tag}: no tap target at all (nothing to walk)"
            for (i in 1 until targets.size) {
                val prev = targets[i - 1].boundsInRoot
                val cur = targets[i].boundsInRoot
                if (cur.top + 1f < prev.top) problems += "${c.tag}: '${spokenName(targets[i]).take(24)}' starts ${prev.top - cur.top} px above '${spokenName(targets[i - 1]).take(24)}', so the walk goes up the page"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /* Tab reaches every tap target: each one offers the focus action, has a role, and has a name to read.
       A target with no name is a control a screen-reader user cannot identify; one with no focus action cannot be
       reached from a keyboard at all. */
    @Test fun everyTapTargetCanTakeFocusAndIsNamed() {
        seedStatus()
        harness.start()
        val problems = mutableListOf<String>()
        for (name in screens) for (lang in listOf("en", "vi")) {
            val c = Case(name, lang, 1.0f, false)
            harness.show(c)
            val targets = tapTargets()
            if (targets.isEmpty()) problems += "${c.tag}: no tap target at all (nothing to reach)"
            for (n in targets) {
                val label = spokenName(n).take(30)
                if (n.config.getOrNull(SemanticsActions.RequestFocus) == null) problems += "${c.tag}: '$label' offers no focus action (Tab skips it)"
                if (n.config.getOrNull(SemanticsProperties.Role) == null) problems += "${c.tag}: '$label' has no role"
                if (label.isBlank()) problems += "${c.tag}: tap target with no name at ${n.boundsInRoot}"
            }
        }
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }

    /* Source side of the same rule: the three pages keep the frame's order (no traversal index, no focus override,
       nothing removed from the Tab order), none of them captures Tab, and each passes a back so Esc and system Back
       work. A page that stops passing back loses its only way out for a keyboard user. */
    @Test fun theThreeScreensKeepTheFramesOrderAndTheirBack() {
        val problems = mutableListOf<String>()
        for (f in listOf("TopicsUi.kt", "CertScreen.kt", "HomeScreen.kt")) {
            val s = ui(f)
            for (bad in listOf("traversalIndex", "isTraversalGroup", "focusProperties", "focusOrder", "canFocus = false", "focusable(false)"))
                if (s.contains(bad)) problems += "$f contains $bad"
        }
        if (!ui("TopicsUi.kt").contains("PageScaffold(stringResource(R.string.topics_title), back)")) problems += "TopicsPage no longer passes back to PageScaffold"
        if (!ui("CertScreen.kt").contains("PageScaffold(stringResource(R.string.cert_title), back)")) problems += "CertScreen no longer passes back to PageScaffold"
        if (!ui("HomeScreen.kt").contains("PageScaffold(stringResource(R.string.status_title), back, backFocus)")) problems += "StatusPage no longer passes back to PageScaffold"
        for (f in listOf("TopicsUi.kt", "CertScreen.kt", "HomeScreen.kt")) if (ui(f).contains("Key.Tab")) problems += "$f captures Tab"
        assertTrue(problems.joinToString("\n"), problems.isEmpty())
    }
}
