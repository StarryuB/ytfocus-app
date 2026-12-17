package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Pin: the Topics page says, in one line, why adding a topic did not work. Adding used to do nothing at
 * all when the stored list could not be read (Settings.addTopic answers -1 and the page only opened the
 * editor when it answered >= 0), and at the cap the row simply was not there. Both cases now show a line
 * and nothing else: no dialog, no toast, no new screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TopicsAddNotesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun atTheCapTheLineSaysTheLimit() {
        compose.setContent { TopicsAddNotes(full = "You already have the maximum of 100 topics.", failed = null) }
        compose.onNodeWithText("You already have the maximum of 100 topics.").assertIsDisplayed()
    }

    @Test fun aRefusedAddSaysTheTopicWasNotSaved() {
        compose.setContent { TopicsAddNotes(full = null, failed = "Could not save the topic.") }
        compose.onNodeWithText("Could not save the topic.").assertIsDisplayed()
    }

    @Test fun aNormalAddShowsNoLineAtAll() {
        compose.setContent { TopicsAddNotes(full = null, failed = null) }
        compose.onNodeWithText("Could not save the topic.").assertDoesNotExist()
        compose.onNodeWithText("You already have the maximum of 100 topics.").assertDoesNotExist()
    }

    @Test fun thePageRaisesTheLineOnlyWhenTheAddFails() {
        val ui = File("src/main/java/com/ytfocus/app/ui/TopicsUi.kt").readText()
        assertTrue("the cap line names the limit from Topics.MAX_TOPICS",
            ui.contains("stringResource(R.string.topics_full, Topics.MAX_TOPICS)"))
        assertTrue("the flag is raised only when addTopic answers -1",
            ui.contains("if (i >= 0) { addFailed = false; open(i) } else addFailed = true"))
        assertTrue("both lines sit in one polite live region, so a screen reader says them",
            ui.contains("liveRegion = LiveRegionMode.Polite") && ui.contains("TopicsAddNotes(fullNote, failNote)"))
    }
}
