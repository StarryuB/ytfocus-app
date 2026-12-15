package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TopicEditPage state (typed text) after a save/restore, as after rotation or a font change.
 *  StateRestorationTester only saves and restores the composition state: it does not rebuild the Activity, the IME or
 *  the view tree. A green run here is a net for the state, not proof that a device rotation keeps the cursor (queue A
 *  on RC9 saw the Keywords box come back unfocused on a device while this file was green). Check a rotation on a
 *  device for the focus itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TopicRestoreTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    private fun seed(): Int = runBlocking {
        Settings.addTopic(app, Topic(name = "Mưa", keywords = listOf("bão"), channels = listOf("@vtv")))
    }
    private fun waitFields() = rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

    @Test fun deleteIsOneTapAndKeepsAnUndo() {
        val i = seed()
        TopicUndo.clear()
        var closed = false
        rule.setContent { YTFocusTheme { TopicEditPage(i, back = { closed = true }) } }
        waitFields()
        rule.onNodeWithText(app.getString(R.string.topic_delete)).performScrollTo().performClick()
        rule.waitUntil(5_000) { closed }
        val d = TopicUndo.peek(System.currentTimeMillis())
        org.junit.Assert.assertEquals("Mưa", d?.topic?.name)
    }

    @Test fun typedNameSurvivesRestore() {
        val i = seed()
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { TopicEditPage(i, back = {}) } }
        waitFields()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("xyz")
        tester.emulateSavedInstanceStateRestore()
        waitFields()
        rule.onAllNodes(hasSetTextAction())[0].assertTextContains("xyz", substring = true)
    }

    /** Rotation: the keywords box that had focus keeps its text AND gets its focus back (queue A on RC8: typing after a rotation went nowhere). */
    @Test fun focusedKeywordsFieldIsFocusedAgainAfterRestore() {
        val i = seed()
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { TopicEditPage(i, back = {}) } }
        waitFields()
        rule.onAllNodes(hasSetTextAction())[1].performScrollTo().performClick()
        rule.onAllNodes(hasSetTextAction())[1].performTextInput("lũ")
        rule.onAllNodes(hasSetTextAction())[1].assertIsFocused()
        tester.emulateSavedInstanceStateRestore()
        waitFields()
        rule.onAllNodes(hasSetTextAction())[1].assertTextContains("lũ", substring = true)
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[1].assertIsFocused()
    }

    /** A box that never had focus is not given focus by a restore. */
    @Test fun unfocusedFieldsStayUnfocusedAfterRestore() {
        val i = seed()
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { TopicEditPage(i, back = {}) } }
        waitFields()
        tester.emulateSavedInstanceStateRestore()
        waitFields()
        rule.waitForIdle()
        for (k in 0 until rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size)
            org.junit.Assert.assertFalse("field $k must not hold focus", rule.onAllNodes(hasSetTextAction())[k].fetchSemanticsNode().config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Focused) == true)
    }
}
