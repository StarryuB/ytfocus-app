package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.R
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The first-run hint on Home: with no keyword, no topic and no kept channel, Home says so in one row and the row opens
 * "Block by keyword"; as soon as any rule exists the row is gone. Measured on a real render in both palettes and both
 * languages, and the four combinations are written to build/homehint/ for the report.
 *
 * RED before the row existed: no node carries the sentence in the empty state.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h731dp-420dpi")
class HomeHintTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private var opened = 0
    private val harness = ScreenHarness(rule) { c ->
        if (c.name == "home") HomeScreen(
            openBlocks = {}, openKeywords = { opened++ }, openTopics = {}, openCert = {}, openSettings = {},
        )
    }
    private val app get() = ApplicationProvider.getApplicationContext<android.content.Context>()
    /* one folder per state: the same case tag is written by both tests, and the report needs both pictures */
    private fun outDir(state: String) = File("build/homehint/$state").apply { mkdirs() }

    private fun texts(): List<SemanticsNode> {
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
        walk(rule.onRoot().fetchSemanticsNode())
        return all
    }

    private fun hintNode(sentence: String): SemanticsNode? =
        texts().firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text == sentence } == true }

    private fun setRules(keywords: String = "", whitelist: String = "") = runBlocking {
        Settings.setKeywords(app, keywords)
        Settings.setWhitelist(app, whitelist)
    }

    private fun sentence(lang: String): String {
        val base = app.resources.configuration
        val cfg = android.content.res.Configuration(base).apply { setLocale(java.util.Locale(lang)) }
        return app.createConfigurationContext(cfg).getString(R.string.home_hint_no_rules)
    }

    @Test fun emptyStateShowsTheHintInEveryPaletteAndLanguage() {
        harness.start()
        val failures = mutableListOf<String>()
        for (lang in listOf("en", "vi")) for (night in listOf(false, true)) {
            setRules()
            val c = Case("home", lang, 1.0f, night)
            harness.show(c)
            harness.shot(outDir("empty"), c)
            val s = sentence(lang)
            val node = hintNode(s)
            if (node == null) { failures += "${c.tag}: hint missing"; continue }
            if (harness.clipped(node)) failures += "${c.tag}: hint clipped"
        }
        assertTrue("empty-state hint problems:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun anyRuleRemovesTheHint() {
        harness.start()
        val failures = mutableListOf<String>()
        for (lang in listOf("en", "vi")) for (night in listOf(false, true)) {
            setRules(keywords = "skibidi")
            val c = Case("home", lang, 1.0f, night)
            harness.show(c)
            harness.shot(outDir("rules"), c)
            if (hintNode(sentence(lang)) != null) failures += "${c.tag}: hint still shown with a keyword"
        }
        assertTrue("hint problems with rules:\n" + failures.joinToString("\n"), failures.isEmpty())
    }

    @Test fun aKeptChannelAloneAlsoRemovesTheHint() {
        harness.start()
        setRules(whitelist = "Nau an ngon Tv")
        harness.show(Case("home", "en", 1.0f, false))
        assertTrue("hint must go once a channel is kept", hintNode(sentence("en")) == null)
    }

    /* A topic with no keyword and no channel of its own is still a rule, so Home must stop saying there is none. The
       condition reads three flows (rawKw, topics, rawWhite); before this case the gate covered only two of them, so
       dropping topics from the condition left the suite green. */
    @Test fun aTopicAloneAlsoRemovesTheHint() {
        harness.start()
        runBlocking { Settings.addTopic(app, Topic("Mine")) }
        harness.show(Case("home", "en", 1.0f, false))
        assertTrue("hint must go once a topic exists", hintNode(sentence("en")) == null)
    }

    @Test fun tappingTheHintOpensTheKeywordsPage() {
        harness.start()
        setRules()
        val c = Case("home", "en", 1.0f, false)
        harness.show(c)
        val node = hintNode(sentence("en")) ?: throw AssertionError("no hint row to tap")
        node.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke() ?: throw AssertionError("hint row is not clickable")
        rule.waitForIdle()
        assertEquals("the hint opens Block by keyword", 1, opened)
    }
}
