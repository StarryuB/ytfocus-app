package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** Focus after a language pick: pick() ends in Activity.recreate() (MainActivity), which drops focus; the picked row must take it back (saved across recreate), no new text. */
class LanguagePickFocusTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val s = File(ui, "SettingsScreen.kt").readText()

    @Test fun pickedLanguageIsSavedAcrossRecreate() {
        assertTrue(s.contains("var picked by rememberSaveable { mutableStateOf(\"\") }"))
        assertTrue(s.contains("action = { picked = \"en\"; pick(\"en\") }"))
        assertTrue(s.contains("action = { picked = \"vi\"; pick(\"vi\") }"))
    }

    @Test fun pickedRowTakesFocusOnceAfterRecreate() {
        assertTrue(s.contains("LaunchedEffect(Unit) { if (picked.isNotEmpty()) { runCatching { langFocus.requestFocus() }; picked = \"\" } }"))
        assertTrue(s.contains("mod = if (picked == \"en\") Modifier.focusRequester(langFocus) else Modifier"))
        assertTrue(s.contains("mod = if (picked == \"vi\") Modifier.focusRequester(langFocus) else Modifier"))
    }
}
