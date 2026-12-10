package com.ytfocus.app.ui

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Topic
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * What TalkBack gets from the merged semantics tree of every screen, English and Vietnamese:
 * a name on every actionable node, a role on it, a state on every switch, a name on every text field,
 * a heading per page, and no bare glyph ("›", "+", "✓") read out as a word.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class A11ySemanticsTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var topicIndex = 0

    private val harness = ScreenHarness(rule) { c ->
        when (c.name) {
            "home" -> HomeScreen(openBlocks = {}, openKeywords = {}, openTopics = {}, openCert = {}, openSettings = {})
            "blocks" -> BlocksPage(back = {})
            "keywords" -> KeywordsPage(back = {})
            "topics" -> TopicsPage(back = {}, edit = {})
            "topic-editor" -> TopicEditPage(index = topicIndex, back = {})
            "cert" -> CertScreen(back = {})
            "settings" -> SettingsScreen(back = {}, pick = {})
            "setup" -> SetupScreen(finish = {})
            "status" -> StatusPage(back = {})
            else -> {}
        }
    }

    private fun nameOf(n: SemanticsNode): String {
        val d = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ").orEmpty()
        val t = n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
        return (d + " " + t).trim()
    }

    private fun texts(n: SemanticsNode): List<String> =
        n.config.getOrNull(SemanticsProperties.Text)?.map { it.text }.orEmpty()

    private fun count(n: SemanticsNode): Int = 1 + n.children.sumOf { count(it) }
    /* Every page reads its data from the store on Dispatchers.IO, which Compose idling does not track: the tree first holds only the frame. Wait until it has not changed for 300 ms (real time), 5 s at most. */
    private fun settle() {
        var last = -1; var since = System.nanoTime()
        val end = System.currentTimeMillis() + 5_000
        rule.waitUntil(6_000) {
            val n = count(rule.onRoot().fetchSemanticsNode())
            if (n != last) { last = n; since = System.nanoTime() }
            (System.nanoTime() - since) / 1_000_000 >= 300 || System.currentTimeMillis() > end
        }
    }

    private fun lang0(c: Context) = com.ytfocus.app.L10n.current(c)

    private val glyphOnly = Regex("""^\s*\d*\s*[›✓+−]\s*$""")

    @Test
    fun talkbackSemanticsOfEveryScreen() {
        val app = ApplicationProvider.getApplicationContext<Context>()
        topicIndex = runBlocking { Settings.addTopic(app, Topic("Ten").copy(keywords = listOf("a", "b"), channels = listOf("c"))) }
        harness.start()
        val bad = sortedMapOf<String, MutableList<String>>()
        fun fail(kind: String, msg: String) { bad.getOrPut(kind) { mutableListOf() } += msg }
        var actionable = 0; var switches = 0; var fields = 0
        for (lang in listOf("en", "vi")) for (name in listOf("home", "blocks", "keywords", "topics", "topic-editor", "cert", "settings", "setup", "status")) {
            val c = Case(name, lang, 1.0f, false)
            harness.show(c)
            /* Setup draws nothing until its first IO read ends (Compose idling does not track Dispatchers.IO) */
            if (name == "setup") rule.waitUntil(5_000) { rule.onRoot().fetchSemanticsNode().children.isNotEmpty() }
            settle()
            val all = mutableListOf<SemanticsNode>()
            fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
            walk(rule.onRoot().fetchSemanticsNode())
            val tag = "$name/$lang"
            if (all.none { it.config.contains(SemanticsProperties.Heading) }) fail("no-heading", tag)
            if (name != "home" && name != "setup") {
                val lc = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale(lang)) })
                val backLabel = lc.getString(com.ytfocus.app.R.string.back_label)
                val back = all.firstOrNull { it.config.contains(SemanticsActions.OnClick) && nameOf(it) == backLabel }
                if (back == null) fail("no-back-button", tag)
                else {
                    if (back.config.getOrNull(SemanticsProperties.Role) != Role.Button) fail("back-without-role", tag)
                    val dp = minOf(back.boundsInRoot.width, back.boundsInRoot.height) / 2f
                    if (dp < 48f) fail("back-target-below-48dp", "$tag ${dp}dp")
                }
            }
            if (name == "home") {
                // the value of a row ("English", "Off", a count) must survive silencing the "›" glyph
                val lc = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale(lang)) })
                val lang = all.map { nameOf(it) }.firstOrNull { it.startsWith(lc.getString(com.ytfocus.app.R.string.language)) }
                val wants = listOf(lc.getString(com.ytfocus.app.R.string.language_en), lc.getString(com.ytfocus.app.R.string.language_vi))
                if (lang == null || wants.none { lang.contains(it) }) fail("row-value-lost", "$tag language row '$lang' lacks any of $wants")
            }
            for (n in all) {
                val role = n.config.getOrNull(SemanticsProperties.Role)
                val toggle = n.config.getOrNull(SemanticsProperties.ToggleableState)
                val isField = n.config.contains(SemanticsProperties.EditableText)
                val isAction = n.config.contains(SemanticsActions.OnClick) || toggle != null
                if (isAction) {
                    actionable++
                    val nm = nameOf(n)
                    if (nm.isBlank() && !isField) fail("action-without-name", "$tag at ${n.boundsInRoot}")
                    if (role == null && !isField) fail("action-without-role", "$tag '${nm.take(30)}'")
                    if (texts(n).any { glyphOnly.matches(it) || it.trim().endsWith("›") })
                        fail("glyph-read-as-word", "$tag '${nm.take(40)}'")
                }
                if (role == Role.Switch) {
                    switches++
                    if (toggle == null || toggle == ToggleableState.Indeterminate) fail("switch-without-state", "$tag '${nameOf(n).take(30)}'")
                }
                if (isField) {
                    fields++
                    /* no contentDescription on a text field (it would replace the text TalkBack reads): the caption
                       before it in reading order must be a heading, so "Keywords, heading" is spoken just before the box */
                    /* the empty-box hint (keywords_hint) is drawn inside the field's own box and read as the field's placeholder: it is not the caption */
                    val fb = n.boundsInRoot
                    val before = all.subList(0, all.indexOf(n)).lastOrNull { o ->
                        val c = o.boundsInRoot.center
                        val insideField = fb.width > 0f && c.x >= fb.left && c.x <= fb.right && c.y >= fb.top && c.y <= fb.bottom
                        !o.config.contains(SemanticsProperties.EditableText) && !insideField && o.config.getOrNull(SemanticsProperties.Text)?.isNotEmpty() == true
                    }
                    if (before == null || !before.config.contains(SemanticsProperties.Heading))
                        fail("text-field-without-heading-before", "$tag after '${before?.let { nameOf(it).take(30) }}'")
                    if (n.config.getOrNull(SemanticsProperties.ContentDescription) != null) fail("text-field-with-contentDescription", tag)
                }
            }
        }
        println("A11Y-SEM actionable=$actionable switches=$switches fields=$fields problems=" + bad.mapValues { it.value.size })
        assertTrue("TalkBack problems (${bad.values.sumOf { it.size }}):\n" +
            bad.entries.joinToString("\n") { (k, v) -> "$k x${v.size}: " + v.distinct().take(6) }, bad.isEmpty())
    }
}
