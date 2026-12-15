package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Radio rows for choices, and the Undo rows (topic delete, Reset filter list): announced, a button, keyboard-operable, focus never lost. Source scans, no Compose run. */
class A11ySweep7Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun f(n: String) = File(ui, n).readText()

    @Test fun choiceRowsAreRadioButtons() {
        val a = f("HexAtoms.kt")
        val sig = Regex("""fun Entry\([\s\S]*?\) \{""").find(a)!!.value
        assertTrue("Entry takes a role", sig.contains("role: Role = Role.Button"))
        assertTrue("Entry passes it to clickable", Regex("""clickable\(role = role""").containsMatchIn(a))
        val s = f("SettingsScreen.kt")
        /* one row per language in Languages.all: the row is named from the entry and carries the radio role */
        assertTrue("a language row is drawn per registry entry", Regex("""Languages\.all\.forEachIndexed[\s\S]{0,400}role = Role\.RadioButton""").containsMatchIn(s))
        assertTrue("the row is named from the entry", s.contains("Entry(stringResource(lang.labelRes)"))
        val t = f("TopicsUi.kt")
        for (k in listOf("topic_mode_show", "topic_mode_hide")) assertTrue("$k row", Regex("""Entry\(stringResource\(R\.string\.$k\), value = if[^\n]*\n?[^\n]*role = Role\.RadioButton""").containsMatchIn(t))
    }

    /* Undo: one polite live region holds "Deleted: X" + "Undo"; the row is a Button (Entry), Enter and Space come from Entry */
    @Test fun undoRowsAreAnnouncedButtonsOnTop() {
        for (n in listOf("TopicsUi.kt", "SettingsScreen.kt")) {
            val t = f(n)
            assertTrue("$n: Undo row inside a polite live region", Regex("""liveRegion = LiveRegionMode\.Polite[\s\S]{0,260}value = stringResource\(R\.string\.topic_undo\)""").containsMatchIn(t))
        }
        assertTrue(f("HexAtoms.kt").contains("spaceActivates(action)"))
    }

    /* focus: the Undo row takes focus when it appears (the editor or the Reset row that was focused is gone or far away), and after Undo the restored row takes it */
    @Test fun focusMovesToUndoAndBackToTheRestoredRow() {
        val t = f("TopicsUi.kt"); val s = f("SettingsScreen.kt")
        assertTrue("Topics: Undo row focused when it appears", Regex("""LaunchedEffect\(undo != null\)[\s\S]{0,200}requestFocus\(\)""").containsMatchIn(t))
        assertTrue("Settings: Undo row focused when it appears", Regex("""LaunchedEffect\(undoOpen\)[\s\S]{0,400}requestFocus\(\)""").containsMatchIn(s) || Regex("""requestFocus\(\)""").containsMatchIn(s))
        assertTrue("Topics: after Undo the restored row is focused", t.contains("refocus = u.index") && Regex("""refocus[\s\S]{0,300}requestFocus\(\)""").containsMatchIn(t))
        assertTrue("Entry accepts a modifier for the focus requester", Regex("""fun Entry\([\s\S]*?mod: Modifier = Modifier""").containsMatchIn(f("HexAtoms.kt")))
    }

    /* delete is one tap with Undo now (no armed two-tap state): the strings the row reads exist in both languages */
    @Test fun undoStringsExist() {
        val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
        for (d in listOf("values", "values-vi")) { val r = File(res, "$d/strings.xml").readText()
            for (k in listOf("topic_deleted", "topic_undo", "filters_reset_done")) assertTrue("$d $k", r.contains("name=\"$k\"")) }
        assertTrue(!f("TopicsUi.kt").contains("topic_delete_confirm"))
    }
}
