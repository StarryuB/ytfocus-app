package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTextReplacement
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Keywords page after pasting 5000 lines: the "only the first 2000 lines are kept" note must (1) not be clipped at font 2.0
 * in EN and VI (its text needs 4 lines at 2.0, the Label allowed 3) and (2) be a polite live region so TalkBack says it when
 * it appears. Written without a gradle run; both asserts are expected RED against a0f9784.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class KeywordsOverLimitTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c -> if (c.name == "kw") KeywordsPage(back = {}) }

    @Test fun overLimitNoteIsFullyShownAndAnnounced() {
        harness.start()
        val failures = mutableListOf<String>()
        for (lang in listOf("en", "vi")) for (scale in listOf(1.3f, 2.0f)) {
            val c = Case("kw", lang, scale, false)
            harness.show(c)
            rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
            rule.onAllNodes(hasSetTextAction())[0].performTextReplacement((0 until 5000).joinToString("\n") { "k$it" })
            rule.waitForIdle()
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(rule.onRoot().fetchSemanticsNode())
            val note = all.firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text.contains("2000") } == true }
            if (note == null) { failures += "${c.tag}: no over-limit note"; continue }
            if (harness.clipped(note)) failures += "${c.tag}: note clipped"
            if (note.config.getOrNull(SemanticsProperties.LiveRegion) == null) failures += "${c.tag}: note is not a live region"
        }
        assertTrue("over-limit note problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }
}
