package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.test.core.app.ApplicationProvider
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

/**
 * Leaving a box on purpose (IME Done, Esc) gives up the saved focus slot, so a recreate afterwards does not take the cursor back; a recreate
 * WHILE the cursor is in a box still puts it back where typing stopped. The Keywords page box has no slot and never takes the cursor back.
 * The last test is also what keeps the first two from passing on a restore that does nothing at all.
 *
 * StateRestorationTester drives only the saveable-state net (what an activity recreate restores), not a rotation on a phone: the on-device
 * measurement stays with the VPN agent.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TopicDoneSlotTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var index = 0

    /* TopicEditPage draws its frame until the topic list is read from the store (DataStore, its own IO dispatcher, which Compose idling does
       not track): wait until the 3 text boxes exist before touching one. */
    private fun start(): StateRestorationTester {
        val app = ApplicationProvider.getApplicationContext<Context>()
        index = runBlocking { Settings.addTopic(app, Topic("Mine")) }
        val restorer = StateRestorationTester(rule)
        restorer.setContent { YTFocusTheme { TopicEditPage(index = index, back = {}) } }
        rule.waitUntil(com.ytfocus.app.Slow.ms(5_000)) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size >= 3 }
        return restorer
    }

    private fun focused(): Int = rule.onAllNodes(isFocused()).fetchSemanticsNodes().size
    private fun box(i: Int) = rule.onAllNodes(hasSetTextAction())[i]

    /* the restore asks for the cursor again on up to 10 frames: let the clock run past that before reading "nowhere is focused" */
    private fun recreate(restorer: StateRestorationTester) {
        restorer.emulateSavedInstanceStateRestore()
        rule.mainClock.advanceTimeBy(1_000)
        rule.waitForIdle()
    }

    @Test
    fun doneThenRecreateTakesNoCursorBack() {
        val restorer = start()
        box(0).performScrollTo().performClick()
        rule.waitUntil(com.ytfocus.app.Slow.ms(5_000)) { focused() == 1 }
        box(0).performImeAction()
        rule.waitForIdle()
        assertEquals("Done must leave the cursor nowhere", 0, focused())
        recreate(restorer)
        assertEquals("a recreate after Done must not take the cursor back", 0, focused())
    }

    /* Guard, not RED-first: fieldKeys already gives the slot up on Escape (and on Tab), so this pins behaviour that was right before the change.
       The Done test above is the one that was red. */
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)   /* performKeyInput is experimental */
    @Test
    fun escThenRecreateTakesNoCursorBack() {
        val restorer = start()
        box(0).performScrollTo().performClick()
        rule.waitUntil(com.ytfocus.app.Slow.ms(5_000)) { focused() == 1 }
        box(0).performKeyInput { pressKey(Key.Escape) }
        rule.waitForIdle()
        assertEquals("Esc must leave the cursor nowhere", 0, focused())
        recreate(restorer)
        assertEquals("a recreate after Esc must not take the cursor back", 0, focused())
    }

    @Test
    fun aRecreateWithTheCursorInABoxStillPutsItBack() {
        val restorer = start()
        box(1).performScrollTo().performClick()
        rule.waitUntil(com.ytfocus.app.Slow.ms(5_000)) { focused() == 1 }
        recreate(restorer)
        rule.waitUntil(com.ytfocus.app.Slow.ms(5_000)) { focused() == 1 }
        assertEquals("the box that had the cursor takes it back after a recreate", 1, focused())
    }
}
