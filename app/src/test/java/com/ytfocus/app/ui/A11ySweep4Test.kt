package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Hardware keyboard and switch access on Home, Topics, Cert: Space and Enter activate, Tab order, Esc, focus ring, keyword box. Source scans, no Compose run. */
class A11ySweep4Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun f(n: String) = File(ui, n).readText()
    private fun count(s: String, k: String) = Regex(Regex.escape(k)).findAll(s).count()

    /* clickable() answers Enter and D-pad centre; Space is added by us (outside the clickable, so a library handler wins if there is one) */
    @Test fun spaceActivatesEveryRowAndButton() {
        val ring = f("FocusRing.kt")
        assertTrue("helper spaceActivates", ring.contains("fun Modifier.spaceActivates(") && ring.contains("Key.Spacebar"))
        val atoms = f("HexAtoms.kt")
        assertEquals("Entry, Toggle, BigButton, Action each use spaceActivates", 4, count(atoms, ".spaceActivates("))
        assertTrue("back button", f("Page.kt").contains(".spaceActivates("))
        assertTrue("Home notification link", Regex("""NOTIF_OFF -> \{[\s\S]{0,900}\.spaceActivates\(""").containsMatchIn(f("HomeScreen.kt")))
    }

    @Test fun escLeavesAndClosesFocusFirst() {
        assertTrue("Page: Esc goes back", Regex("""Key\.Escape[\s\S]{0,420}back""").containsMatchIn(f("Page.kt")))
        val ring = f("FocusRing.kt")
        assertTrue("fieldKeys helper: Tab next/previous, Esc clears focus",
            ring.contains("fun Modifier.fieldKeys(") && ring.contains("FocusDirection.Next") && ring.contains("FocusDirection.Previous") && ring.contains("clearFocus"))
        assertTrue("Topics Field uses fieldKeys", f("TopicsUi.kt").contains(".fieldKeys("))
        assertTrue("Keywords box uses fieldKeys", f("HomeScreen.kt").contains(".fieldKeys("))
    }

    /* the topic name is one line: IME action Done, focus released; the keyword boxes stay multi-line (Enter = next keyword) */
    @Test fun nameFieldIsSingleLineWithDone() {
        val t = f("TopicsUi.kt")
        assertTrue(t.contains("ImeAction.Done") && t.contains("singleLine"))
        assertTrue("Done clears focus", Regex("""onDone\s*=\s*\{[^}]*clearFocus""").containsMatchIn(t))
    }

    /* pasting must not rebuild the box (focus loss): the TextFieldValue is saved state with no key tied to the incoming text */
    @Test fun fieldStateIsNotKeyedOnTheIncomingText() {
        val t = f("TopicsUi.kt")
        val field = t.substring(t.indexOf("private fun Field("))
        assertTrue(Regex("""rememberSaveable\(stateSaver""").containsMatchIn(field))
        assertTrue(!Regex("""\bkey\(""").containsMatchIn(field))
    }

    @Test fun focusRingStaysTheDefaultIndication() {
        assertTrue(f("Theme.kt").contains("LocalIndication provides FocusRingIndication"))
        for (n in listOf("HexAtoms.kt", "HomeScreen.kt", "TopicsUi.kt", "CertScreen.kt", "Page.kt"))
            assertTrue("$n must not switch the indication off", !f(n).contains("indication = null"))
    }
}
