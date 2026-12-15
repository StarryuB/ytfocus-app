package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Topic editor: the syntax note is folded by default; one tap on the row opens it, a second tap folds it. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TopicSyntaxFoldTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var index = 0
    private val harness = ScreenHarness(rule) { _ -> TopicEditPage(index = index, back = {}) }

    private fun count(t: String) = rule.onAllNodes(hasText(t)).fetchSemanticsNodes().size

    @Test
    fun syntaxNoteIsFoldedUntilTapped() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        index = runBlocking { Settings.addTopic(app, Topic("Programming")) }
        harness.start()
        harness.show(Case("topic-editor", "en", 1.0f, false))
        val act = rule.activity
        val title = act.getString(R.string.topic_syntax_title)
        val syntax = act.getString(R.string.topic_syntax_hint)
        assertEquals("short hint is visible", 1, count(act.getString(R.string.topic_hint)))
        assertEquals("syntax note folded by default", 0, count(syntax))
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("tap opens the note", 1, count(syntax))
        rule.onNodeWithText(title).performScrollTo().performClick()
        rule.waitForIdle()
        assertEquals("second tap folds it", 0, count(syntax))
    }
}
