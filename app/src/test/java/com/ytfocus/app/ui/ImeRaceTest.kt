package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Fast Vietnamese typing: a debounced write that finishes must not wipe text committed while it was writing. */
class ImeRaceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }

    @Test fun newerPendingTextSurvivesAnOlderWrite() {
        assertEquals("B", ImeCommit.pendingAfterWrite("B", "A"))
        assertNull(ImeCommit.pendingAfterWrite("A", "A"))
        assertNull(ImeCommit.pendingAfterWrite<String>(null, "A"))
        val a = Triple("n", "tieng", "c"); val b = Triple("n", "tiếng", "c")
        assertEquals(b, ImeCommit.pendingAfterWrite(b, a))
        assertNull(ImeCommit.pendingAfterWrite(a, a.copy()))
    }

    @Test fun topicEditorClearsPendingOnlyThroughTheModel() {
        val s = File(ui, "TopicsUi.kt").readText()
        assertFalse("pendingText = null after a write wipes a newer commit", Regex("""pendingText\s*=\s*null""").containsMatchIn(s))
        assertTrue(s.contains("pendingText = ImeCommit.pendingAfterWrite(pendingText, p)"))
    }
}
