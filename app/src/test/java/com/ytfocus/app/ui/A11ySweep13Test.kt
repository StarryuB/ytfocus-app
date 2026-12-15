package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Settings: Reset filter list in its own card (words unchanged). Topic editor: named On switch, state, order. Source and string scans, no Compose run. */
class A11ySweep13Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val dir = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private fun f(n: String) = File(dir, n).readText()
    private fun str(d: String, k: String) = Regex("""<string name="$k">(.*?)</string>""").find(File(res, "$d/strings.xml").readText())!!.groupValues[1]

    @Test fun resetRowHasItsOwnCardAndNoNewWords() {
        val s = f("SettingsScreen.kt")
        /* the language rows are drawn once each from Languages.all, so the marker is the loop, not a language name */
        val between = s.substring(s.indexOf("Languages.all.forEachIndexed"), s.indexOf("Entry(stringResource(R.string.reset_filters)"))
        assertTrue("a new Card opens between the language rows and Reset", Regex("""\}\s*\n\s*Card \{""").containsMatchIn(between) && !between.contains("RuleLine()\n            Entry(stringResource(R.string.reset"))
        assertEquals("one card for the Topics row, one for the language rows, one for Reset, plus the Undo card", 4, Regex("""\bCard(\(Modifier[^)]*\))? \{""").findAll(s).count())
        assertTrue("no Section/heading text added", !s.contains("Section("))
        assertEquals("Reset filter list", str("values", "reset_filters")); assertTrue(str("values-vi", "reset_filters").let { it.isNotBlank() && it != str("values", "reset_filters") })
        assertEquals("Language", str("values", "language")); assertTrue(str("values-vi", "language").let { it.isNotBlank() && it != str("values", "language") })
    }

    @Test fun topicSwitchIsNamedAndReadsItsState() {
        val a = f("HexAtoms.kt")
        assertTrue("Toggle takes a label read by TalkBack", Regex("""fun Toggle\([^)]*label: String\? = null""").containsMatchIn(a) && a.contains("contentDescription = label"))
        assertTrue("state stays the switch's own (role Switch + toggleable)", a.contains("role = Role.Switch"))
        val t = f("TopicsUi.kt")
        assertTrue("editor names the switch after the topic", Regex("""Toggle\(stringResource\(R\.string\.topic_on\)[\s\S]{0,400}label = stringResource\(R\.string\.topic_on_named, Topics\.displayName\(name, newName\)\)""").containsMatchIn(t))
        assertEquals("Turn on topic %1\$s", str("values", "topic_on_named")); assertEquals("Bật chủ đề %1\$s", str("values-vi", "topic_on_named"))
        assertEquals("visible words unchanged", "On", str("values", "topic_on")); assertEquals("Bật", str("values-vi", "topic_on"))
    }

    /* editor reading order: name box, mode rows, switch, delete, keywords, channels, hint, syntax */
    @Test fun editorFocusOrder() {
        val t = f("TopicsUi.kt").substringAfter("PageScaffold(stringResource(R.string.topic_edit_title), leave)")
        val marks = listOf("R.string.topic_name)", "R.string.topic_mode_show", "R.string.topic_mode_hide", "R.string.topic_on)", "R.string.topic_delete)", "R.string.topic_keywords)", "R.string.topic_channels)", "R.string.topic_hint", "R.string.topic_syntax_title")
        val pos = marks.map { t.indexOf(it) }
        assertTrue("all found $pos", pos.none { it < 0 })
        assertEquals("order $pos", pos.sorted(), pos)
    }
}
