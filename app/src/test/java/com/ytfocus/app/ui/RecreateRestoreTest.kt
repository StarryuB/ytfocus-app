package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Rotation, font-size and language changes recreate the Activity. StateRestorationTester saves and restores the
 * rememberSaveable state the way the system does, without a real Activity: typed text and wizard progress must survive.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class RecreateRestoreTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app: Context get() = ApplicationProvider.getApplicationContext()

    private fun waitForField() = rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }

    @Test fun keywordTextSurvivesRecreate() {
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { KeywordsPage(back = {}) } }
        waitForField()
        rule.onNode(hasSetTextAction()).performTextInput("tiếng")
        rule.waitForIdle()
        tester.emulateSavedInstanceStateRestore()
        waitForField()
        rule.onNode(hasSetTextAction()).assertTextContains("tiếng", substring = true)
    }

    @Test fun setupProgressSurvivesRecreate() {
        val tester = StateRestorationTester(rule)
        tester.setContent { YTFocusTheme { SetupScreen(finish = {}) } }
        /* the first frame waits for the IO read of the system state; Compose idling does not track Dispatchers.IO */
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount(app.getString(R.string.setup_t1)) > 0 }
        rule.onNodeWithText(app.getString(R.string.setup_t1)).assertExists()
        rule.onNodeWithText(app.getString(R.string.setup_skip)).performScrollTo().performClick()
        rule.waitForIdle()
        /* screen 1 holds both permissions: on a device whose battery is still optimised, skipping notifications asks for the
           exemption on the same step; where it is already unrestricted the wizard goes straight on to the certificate */
        rule.waitUntil(5_000) {
            rule.onAllNodesWithTextCount(app.getString(R.string.setup_t4)) > 0 ||
                rule.onAllNodesWithTextCount(app.getString(R.string.setup_t2)) > 0
        }
        if (rule.onAllNodesWithTextCount(app.getString(R.string.setup_t4)) > 0) {
            rule.onNodeWithText(app.getString(R.string.setup_skip)).performScrollTo().performClick()
            rule.waitForIdle()
        }
        rule.onNodeWithText(app.getString(R.string.setup_t2)).assertExists()
        tester.emulateSavedInstanceStateRestore()
        rule.waitForIdle()
        rule.waitUntil(5_000) { rule.onAllNodesWithTextCount(app.getString(R.string.setup_t2)) > 0 }
        assertTrue("after recreate the wizard went back to step 1",
            rule.onAllNodesWithTextCount(app.getString(R.string.setup_t1)) == 0)
        rule.onNodeWithText(app.getString(R.string.setup_t2)).assertExists()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesWithTextCount(t: String) =
        onAllNodes(androidx.compose.ui.test.hasText(t)).fetchSemanticsNodes().size
}
