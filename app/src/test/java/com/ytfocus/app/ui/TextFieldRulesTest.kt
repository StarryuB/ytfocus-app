package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Keyword / channel / topic-name text boxes. Written without a gradle run; all three are expected RED on c447fc2.
 * (1) every BasicTextField call sets KeyboardOptions with capitalization None and autoCorrect off (source scan);
 * (2) no editable node carries a ContentDescription, which on Compose text fields can replace the typed text for TalkBack
 *     (the box is labelled by the visible heading above it);
 * (3) the over-limit and lint checks over the whole text sit inside remember(text) (source scan).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TextFieldRulesTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c -> if (c.name == "kw") KeywordsPage(back = {}) }
    private val ui = File("src/main/java/com/ytfocus/app/ui")

    @Test fun everyTextFieldTurnsOffAutocorrectAndCapitalization() {
        val bad = mutableListOf<String>()
        for (f in listOf("HomeScreen.kt", "TopicsUi.kt")) {
            val s = File(ui, f).readText()
            var i = s.indexOf("BasicTextField(")
            while (i >= 0) {
                val call = s.substring(i, minOf(s.length, i + 1400))
                if (!call.contains("autoCorrectEnabled = false") || !call.contains("KeyboardCapitalization.None"))
                    bad += "$f offset $i: BasicTextField without autocorrect off + capitalization None"
                i = s.indexOf("BasicTextField(", i + 10)
            }
        }
        assertTrue("no BasicTextField found in HomeScreen/TopicsUi (scan broken)", listOf("HomeScreen.kt", "TopicsUi.kt").all { File(ui, it).readText().contains("BasicTextField(") })
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun noEditableNodeHasContentDescription() {
        harness.start()
        harness.show(Case("kw", "en", 1.0f, false))
        rule.waitForIdle()
        rule.waitUntil(5_000) { rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
        walk(rule.onRoot().fetchSemanticsNode())
        val edit = all.filter { it.config.getOrNull(SemanticsProperties.EditableText) != null }
        assertTrue("no editable node found", edit.isNotEmpty())
        val bad = edit.filter { it.config.getOrNull(SemanticsProperties.ContentDescription) != null }
        assertTrue("editable nodes with a contentDescription: $bad", bad.isEmpty())
    }

    @Test fun wholeTextChecksAreRemembered() {
        val home = File(ui, "HomeScreen.kt").readText()
        val topics = File(ui, "TopicsUi.kt").readText()
        assertTrue("HomeScreen: overLimit not inside remember", Regex("remember\\([^)]*\\)\\s*\\{[^}]*overLimit").containsMatchIn(home))
        assertTrue("TopicsUi: overLimit not inside remember", Regex("remember\\([^)]*\\)\\s*\\{[^}]*overLimit").containsMatchIn(topics))
        assertTrue("TopicsUi: lintText not inside remember", Regex("remember\\([^)]*\\)\\s*\\{[^}]*lintText").containsMatchIn(topics))
    }
}
