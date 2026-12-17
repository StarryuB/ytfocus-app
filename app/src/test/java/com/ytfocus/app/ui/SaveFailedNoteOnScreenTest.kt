package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The one-line save-failure note must be on the FIRST screen. A user who flips a switch near the top of the Blocks
 * page, or edits a name in the topic editor, has to see the answer where they are: a note at the bottom of a page that
 * scrolls past every group is a note nobody reads. Measured as bounds inside the root at font 1.0 on a 320 dp screen.
 *
 * RED before the note moved to the top of the page body: the node existed but sat below the window (bottom > screen).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class SaveFailedNoteOnScreenTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var topicIndex = -1
    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "blocks" -> BlocksPage(back = {}, saveFailedNow = true)
            "editor" -> TopicEditPage(topicIndex, back = {}, saveFailedNow = true)
            else -> {}
        }
    }

    @Before fun seed() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        topicIndex = runBlocking { Settings.addTopic(app, Topic("Mine")) }
        harness.start()
    }

    private fun assertOnFirstScreen(name: String, text: String) {
        harness.show(Case(name, "en", 1.0f, false))
        val nodes = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes()
        assertTrue("$name: the save-failure line is not in the semantics tree at all", nodes.isNotEmpty())
        val screen = rule.onRoot().fetchSemanticsNode().boundsInRoot
        val b = nodes.first().boundsInRoot
        assertTrue(
            "$name: the line must be inside the first screen, not below the fold (top=${b.top}, bottom=${b.bottom}, height=${b.height}, screen height=${screen.height})",
            b.height > 0f && b.top >= 0f && b.bottom <= screen.height
        )
    }

    @Test fun blocksPageAnswersOnTheFirstScreen() =
        assertOnFirstScreen("blocks", ApplicationProvider.getApplicationContext<Context>().getString(R.string.toggle_save_failed))

    @Test fun topicEditorAnswersOnTheFirstScreen() =
        assertOnFirstScreen("editor", ApplicationProvider.getApplicationContext<Context>().getString(R.string.topic_save_failed))
}
