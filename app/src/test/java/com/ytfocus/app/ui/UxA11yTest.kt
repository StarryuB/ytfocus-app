package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** TalkBack view of the ux-review patch: the "Not now" button on setup step 1 and the two-tap topic delete. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class UxA11yTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var topicIndex = 0

    private val harness = ScreenHarness(rule) { c ->
        if (c.name == "topic-editor") TopicEditPage(index = topicIndex, back = {})
        else if (c.name == "home") HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {})
        else SetupBody(1, "YTFocus-CA-2b7c2793.pem", showCaSteps = true, caStepsRes = R.string.setup_cert_steps_14,
            onAllow = {}, onCert = {}, onVpn = {}, onBattery = {}, onSkip = {}, onFinish = {})
    }

    private fun nodes(): List<SemanticsNode> {
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
        walk(rule.onRoot().fetchSemanticsNode()); return all
    }
    private fun nameOf(n: SemanticsNode) =
        (n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty() + " " +
            n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()).trim()

    @Test
    fun notNowButtonOnSetupStep1() {
        harness.start()
        val app = ApplicationProvider.getApplicationContext<Context>()
        val bad = mutableListOf<String>()
        for (lang in listOf("en", "vi")) for (scale in listOf(1.0f, 2.0f)) {
            harness.show(Case("setup-1", lang, scale, false))
            val skip = app.createConfigurationContext(android.content.res.Configuration().apply { setLocale(java.util.Locale(lang)) })
                .getString(R.string.setup_skip)
            val n = nodes().firstOrNull { it.config.contains(SemanticsActions.OnClick) && nameOf(it) == skip }
            if (n == null) { bad += "$lang fs$scale: no clickable '$skip'"; continue }
            if (n.config.getOrNull(SemanticsProperties.Role) != Role.Button) bad += "$lang fs$scale: '$skip' has no Button role"
            val h = n.boundsInRoot.height / 2f; val w = n.boundsInRoot.width / 2f
            println("UX-A11Y skip $lang fs$scale: ${w}x${h} dp")
            if (h < 48f || w < 48f) bad += "$lang fs$scale: '$skip' ${w}x${h} dp < 48"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test
    fun deleteIsOneTapAndLeavesAnUndo() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        topicIndex = runBlocking { Settings.addTopic(app, Topic("Ten").copy(keywords = listOf("a"))) }
        TopicUndo.clear()
        harness.start()
        harness.show(Case("topic-editor", "en", 1.0f, false))
        val del = nodes().first { nameOf(it) == app.getString(R.string.topic_delete) }
        assertEquals(Role.Button, del.config.getOrNull(SemanticsProperties.Role))
        del.config[SemanticsActions.OnClick].action!!.invoke()
        rule.waitUntil(5_000) { TopicUndo.peek(System.currentTimeMillis()) != null }
        assertEquals("Ten", TopicUndo.peek(System.currentTimeMillis())!!.topic.name)
    }

    @Test
    fun homeStatusLineIsAPoliteLiveRegion() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        harness.start()
        harness.show(Case("home", "en", 1.0f, false))
        val stopped = app.getString(R.string.vpn_stopped)
        val n = nodes().firstOrNull { nameOf(it) == stopped }
        assertNotNull("no node with the status text '$stopped'", n)
        var live = false; var p: SemanticsNode? = n
        while (p != null) { if (p.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite) live = true; p = p.parent }
        println("UX-A11Y home status line liveRegion=$live")
        assertTrue("Running/Stopped changes are not announced (no live region)", live)
    }

    @Test
    fun setupStepIsAnnounced() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        harness.start()
        harness.show(Case("setup-1", "en", 1.0f, false))
        val body = nodes().firstOrNull { nameOf(it) == app.getString(R.string.setup_b1) }
        assertNotNull("setup step text not found", body)
        var live = false; var p: SemanticsNode? = body
        while (p != null) { if (p.config.getOrNull(SemanticsProperties.LiveRegion) == LiveRegionMode.Polite) live = true; p = p.parent }
        assertTrue("a new setup step is not announced (no live region around step text)", live)
    }

    @Test
    fun keyboardFocusRingIsInstalledByTheTheme() {
        var ind: Any? = null
        rule.setContent { YTFocusTheme { ind = androidx.compose.foundation.LocalIndication.current } }
        rule.waitForIdle()
        assertTrue("theme indication is $ind, not the focus ring", ind is FocusRingIndication)
    }
}
