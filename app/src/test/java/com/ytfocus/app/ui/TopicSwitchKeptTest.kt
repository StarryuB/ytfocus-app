package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasSetTextAction
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Rig bug (1.38): type a keyword, switch the topic Off, press Back: the topic came back On (stale copy flushed on leave). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class TopicSwitchKeptTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var index = 0
    private val harness = ScreenHarness(rule) { _ -> TopicEditPage(index = index, back = {}) }
    /* TopicEditPage draws only its frame until the topic list is read from the store (DataStore, its own IO dispatcher): wait until the name and keyword fields exist */
    private fun typeKeyword(s: String) {
        rule.waitUntil(5_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size >= 2 }
        rule.onAllNodes(hasSetTextAction())[1].performTextInput(s)
    }

    /* The stored topic at [index]. Settings.topicsFlow reads as an EMPTY list when one read of the store throws (SettingsStore.safe(), e.g. while DataStore swaps its file under load), so a bare list[index] crashed with IndexOutOfBounds (CI 48255768458). Retry until the topic shows up. */
    private fun stored(app: Context): Topic {
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() <= end) {
            runBlocking { Settings.topicsFlow(app).first() }.getOrNull(index)?.let { return it }
            Thread.sleep(20)
        }
        throw AssertionError("the stored topic list stayed empty for 5 s")
    }

    @Test
    fun offSwitchSurvivesBackAfterTyping() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        index = runBlocking { Settings.addTopic(app, Topic("Mine")) }
        harness.start()
        harness.show(Case("topic-editor", "en", 1.0f, false))
        val trail = StringBuilder()
        fun snap(step: String): Topic { val x = stored(app); trail.append(" | $step: enabled=${x.enabled} kw=${x.keywords}"); return x }
        typeKeyword("testword")
        rule.mainClock.advanceTimeBy(1000)          // the typing debounce has flushed
        /* GUESS (not proven): the DataStore write runs on its own IO dispatcher, which mainClock does not wait for; if the keyword is not stored yet the On switch is disabled and the click does nothing. Wait for the stored keyword first. */
        rule.waitUntil(5_000) { stored(app).keywords == listOf("testword") }
        snap("after typing")
        rule.onNodeWithText(rule.activity.getString(R.string.topic_on)).performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(100)           // Off written, nothing else pending
        /* the Off write runs on the DataStore IO dispatcher, which mainClock does not wait for: wait until Off is stored, THEN press Back (the 1.38 bug: Back flushes a stale On over the stored Off). If Back still turns it On after this wait, that is the app bug, not the test. */
        rule.waitUntil(5_000) { stored(app).enabled == false }
        snap("after click On")
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.back_label)).performScrollTo().performClick()
        rule.waitForIdle()
        val t = snap("after Back")
        assertFalse("topic must stay Off after Back;$trail", t.enabled)
        assertEquals(listOf("testword"), t.keywords)
    }

    /** Same stale-copy path for Show only / Hide: type, wait for the flush, change the mode, Back. */
    @Test
    fun modeSurvivesBackAfterTyping() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        index = runBlocking { Settings.addTopic(app, Topic("Mine", show = false)) }
        harness.start()
        harness.show(Case("topic-editor", "en", 1.0f, false))
        typeKeyword("testword")
        rule.mainClock.advanceTimeBy(1000)
        /* the DataStore writes run on their own IO dispatcher, which mainClock does not wait for: wait for the typed keyword, then for the mode write, before Back and before the final read (a read right after waitForIdle can beat the write on a busy machine) */
        rule.waitUntil(5_000) { stored(app).keywords == listOf("testword") }
        rule.onNodeWithText(rule.activity.getString(R.string.topic_mode_show)).performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(100)
        rule.waitUntil(5_000) { stored(app).show }
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.back_label)).performScrollTo().performClick()
        rule.waitForIdle()
        val t = stored(app)
        assertTrue("Show only must stay after Back", t.show)
        assertEquals(listOf("testword"), t.keywords)
    }

    /** Typing and leaving at once (no debounce flush) still keeps a switch that was set before the typing. */
    @Test
    fun switchSetBeforeTypingSurvivesAnImmediateBack() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        index = runBlocking { Settings.addTopic(app, Topic("Mine", keywords = listOf("seed"), enabled = true, show = true)) }
        harness.start()
        harness.show(Case("topic-editor", "en", 1.0f, false))
        rule.onNodeWithText(rule.activity.getString(R.string.topic_on)).performScrollTo().performClick()
        rule.mainClock.advanceTimeBy(100)
        typeKeyword("more")
        rule.onNodeWithContentDescription(rule.activity.getString(R.string.back_label)).performScrollTo().performClick()
        rule.waitForIdle()
        /* the flush on Back is a DataStore write on its own IO dispatcher: Compose idling does not track it, so read until it lands (5 s at most) */
        val end = System.currentTimeMillis() + com.ytfocus.app.Slow.ms(5_000)
        var t = stored(app)
        while (!t.keywords.joinToString(" ").contains("more") && System.currentTimeMillis() < end) { Thread.sleep(50); t = stored(app) }
        assertFalse("Off stays Off", t.enabled); assertTrue(t.show)
        assertTrue(t.keywords.joinToString(" ").contains("more"))
    }
}
