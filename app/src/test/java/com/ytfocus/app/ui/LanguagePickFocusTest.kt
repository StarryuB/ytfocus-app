package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus after a language pick: pick() ends in Activity.recreate() (MainActivity), which drops focus; the picked row must take it back (saved across recreate), no new text.
    The rows come from Languages.all, so the picked row is whichever entry carries the picked tag: a third language needs no new pin here. */
class LanguagePickFocusTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val s = File(ui, "SettingsScreen.kt").readText()

    @Test fun pickedLanguageIsSavedAcrossRecreate() {
        assertTrue(s.contains("var picked by rememberSaveable { mutableStateOf(\"\") }"))
        assertTrue("the picked tag is saved before pick() runs (it ends in recreate)", s.contains("action = { picked = tag; pick(tag) }"))
    }

    @Test fun pickedRowTakesFocusOnceAfterRecreate() {
        assertTrue(s.contains("LaunchedEffect(Unit) { if (picked.isNotEmpty()) { runCatching { langFocus.requestFocus() }; picked = \"\" } }"))
        assertTrue("the row carrying the picked tag takes focus", s.contains("mod = if (picked == tag) Modifier.focusRequester(langFocus) else Modifier"))
    }

    @Test fun everyRegisteredLanguageGetsARow() {
        assertTrue("one row per entry in Languages.all", s.contains("Languages.all.forEachIndexed { i, lang ->"))
        assertTrue("the row is named from the entry", s.contains("Entry(stringResource(lang.labelRes)"))
    }
}
