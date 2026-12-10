package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ResetFiltersUndoSourceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val src = listOf(File("src/main/java/com/ytfocus/app/ui/SettingsScreen.kt"), File("app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt")).first { it.exists() }.readText()

    @Test fun resetKeepsACopyAndOffersUndoForFiveSeconds() {
        assertTrue("Reset must keep a copy", src.contains("Filters.resetKeepingCopy(") && !Regex("""Filters\.reset\(""").containsMatchIn(src))
        assertTrue("Undo row with the shared 5 s window", src.contains("Filters.undoReset(") && src.contains("TopicUndo.WINDOW_MS"))
        assertTrue("announced politely", src.contains("liveRegion"))
        assertTrue("the copy is dropped when the window ends", src.contains("Filters.dropUndoCopy("))
    }
}
