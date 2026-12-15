package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The Home keyword box ("Chặn theo từ khóa") after a save/restore, as after a rotation.
 *  StateRestorationTester only saves and restores the composition state: it does not rebuild the Activity, the IME or
 *  the view tree. A green run here is a net for the state, not proof that a device rotation keeps the cursor (queue A
 *  on RC10 saw this box come back unfocused on a device). Check a rotation on a device for the focus itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class KeywordsRestoreTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    private fun waitBox() = rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

    /** Rotation: the box that had the cursor keeps its text AND gets the cursor back, so typing goes on where it stopped. */
    @Test fun focusedKeywordsBoxIsFocusedAgainAfterRestore() {
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { KeywordsPage(back = {}) } }
        waitBox()
        rule.onAllNodes(hasSetTextAction())[0].performScrollTo().performClick()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("abc")
        rule.onAllNodes(hasSetTextAction())[0].assertIsFocused()
        tester.emulateSavedInstanceStateRestore()
        waitBox()
        rule.waitForIdle()
        rule.onAllNodes(hasSetTextAction())[0].assertIsFocused()
    }

    /** A box that never had the cursor is not given it by a restore. */
    @Test fun unfocusedBoxStaysUnfocusedAfterRestore() {
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { KeywordsPage(back = {}) } }
        waitBox()
        tester.emulateSavedInstanceStateRestore()
        waitBox()
        rule.waitForIdle()
        org.junit.Assert.assertFalse("the box must not hold focus",
            rule.onAllNodes(hasSetTextAction())[0].fetchSemanticsNode().config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Focused) == true)
    }
}
