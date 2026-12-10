package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * lane/saved-state-size-bound. RED (source pin, NOT RUN: no JVM). Compose rememberSaveable puts every draft box into the Activity's saved-state Bundle,
 * which travels through Binder at onStop (limit about 1 MB for the whole process, shared). The boxes have NO input cap and keep the text twice per box
 * (the String state and the TextFieldValue.Saver text). See tests/saved-state-size-bound.md for the arithmetic.
 * WANTED: one bounded saver, SAVED_TEXT_MAX_CHARS = 50_000 per saved copy in ui/SavedText.kt (a longer draft is not saved in the Bundle: ON_STOP/leave already flushes it to DataStore). Decision (main): keep SavedText.kt, drop BoundedDraft.kt.
 */
class SavedStateSizeBoundPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val topics = File("src/main/java/com/ytfocus/app/ui/TopicsUi.kt").readText()
    private val home = File("src/main/java/com/ytfocus/app/ui/HomeScreen.kt").readText()
    @Test fun boundedSaverExistsWithTheChosenCeiling() {
        val all = File("src/main/java/com/ytfocus/app/ui").listFiles()!!.filter { it.name.endsWith(".kt") }.joinToString("\n") { it.readText() }
        assertTrue("SAVED_TEXT_MAX_CHARS missing", Regex("""SAVED_TEXT_MAX_CHARS\s*=\s*50_?000\b""").containsMatchIn(all))
    }
    @Test fun noBoxSavesItsTextThroughTheStockTextFieldValueSaver() {
        assertFalse("TopicsUi: stock TextFieldValue.Saver is unbounded", topics.contains("stateSaver = androidx.compose.ui.text.input.TextFieldValue.Saver"))
        assertFalse("HomeScreen KeywordsPage: stock TextFieldValue.Saver is unbounded", home.contains("stateSaver = androidx.compose.ui.text.input.TextFieldValue.Saver"))
    }
    @Test fun topicEditorStringDraftsAreBoundedToo() {
        assertEquals("kw/ch/name String drafts must use the bounded saver", 3, Regex("""var (kw|ch|name) by rememberSaveable\(index, stateSaver = BoundedStringSaver\) \{ mutableStateOf""").findAll(topics).count())
    }
    @Test fun keywordsPageStringDraftsAreBoundedToo() {
        assertEquals(0, Regex("""var (keywords|kwCommitted) by rememberSaveable \{ mutableStateOf<String\?>""").findAll(home).count())
    }
}
