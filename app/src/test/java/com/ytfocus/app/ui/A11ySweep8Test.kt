package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus after the Undo row goes away, "Deleted X" wording, and no focus trap between the Topics list and the editor. Source and string scans, no Compose run. */
class A11ySweep8Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private fun f(n: String) = File(ui, n).readText()
    private fun str(d: String, k: String) = Regex("""<string name="$k">(.*?)</string>""").find(File(res, "$d/strings.xml").readText())!!.groupValues[1]

    @Test fun deletedStringHasNoColon() {
        assertEquals("Deleted %1\$s", str("values", "topic_deleted"))
        assertEquals("Đã xóa %1\$s", str("values-vi", "topic_deleted"))
    }

    @Test fun settingsResetFocusSourcePin() {
        val s = f("SettingsScreen.kt")
        assertTrue("Reset row has a focus requester", Regex("""Entry\(stringResource\(R\.string\.reset_filters\)[^\n]*focusRequester\(resetFocus\)""").containsMatchIn(s))
        assertTrue("effect: when the Undo row closes (tap or 5 s) focus goes to Reset", Regex("""toReset[\s\S]{0,300}resetFocus\.requestFocus\(\)""").containsMatchIn(s))
    }

    @Test fun topicsFocusAfterUndoSourcePin() {
        val t = f("TopicsUi.kt")
        assertTrue("expiry hands focus to the row now at the same place (or the last one)", t.contains("expired = u.index") && t.contains("coerceAtMost(topics.lastIndex)"))
        assertTrue("empty list: focus the Add row", Regex("""topics\.isEmpty\(\)\) addFocus\.requestFocus\(\)""").containsMatchIn(t) && Regex("""Entry\(stringResource\(R\.string\.topics_add\)[\s\S]{0,260}focusRequester\(addFocus\)""").containsMatchIn(t))
    }

    /* keyboard: open a topic, Esc (the first Esc leaves a text box), Esc = Back, and the list focuses the row that was open */
    @Test fun editorFocusReturnSourcePin() {
        val t = f("TopicsUi.kt")
        assertTrue("LastEdited holder", t.contains("internal object LastEdited"))
        assertTrue("both edit paths record the index", Regex("""LastEdited\.index = """).findAll(t).count() >= 1 && t.contains("val open ="))
        assertTrue("list restores it unless the Undo row has focus", t.contains("LastEdited.take(undo == null)"))
        assertTrue("Esc goes back and a field clears its own focus first", f("Page.kt").contains("Key.Escape") && f("FocusRing.kt").contains("Key.Escape -> { EscGate.released = true; focus.clearFocus()"))
    }
}
