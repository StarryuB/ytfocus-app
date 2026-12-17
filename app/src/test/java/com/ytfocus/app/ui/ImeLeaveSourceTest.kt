package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Locks the wiring that ImeLeaveTest cannot reach: Compose tests cannot feed an IME composition, so this reads the
 * sources. leave() must use the latest text states (name, kw, ch / keywords), never only the debounced pending text.
 */
class ImeLeaveSourceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private fun src(n: String) = File(ui, n).readText()

    @Test fun topicEditorLeaveUsesLatestStateNotPendingText() {
        val s = src("TopicsUi.kt")
        val page = s.substring(s.indexOf("fun TopicEditPage"), s.indexOf("private fun Field"))
        val leaveAt = page.indexOf("val leave:")
        assertTrue("leave not found", leaveAt > 0)
        /* leave() calls flushText(), which holds the save: both must read the latest text states, never the debounced pendingText */
        val flushAt = page.indexOf("val flushText")
        assertTrue("flushText not found", flushAt in 0 until leaveAt)
        for (v in listOf("var name by remember", "var kw by remember", "var ch by remember"))
            assertTrue("$v must be declared before flushText", page.indexOf(v) in 0 until flushAt)
        val flush = page.substring(flushAt, leaveAt)
        val body = page.substring(leaveAt, page.indexOf("PageScaffold(stringResource(R.string.topic_edit_title), leave)"))
        assertTrue("flushText must save TopicText(name, lines(kw), lines(ch))", flush.contains("TopicText(name, lines(kw), lines(ch))"))
        assertTrue("flushText must go through unsavedOnLeave", flush.contains("ImeCommit.unsavedOnLeave"))
        assertTrue("flushText must not depend on pendingText (the debounced, committed-only text)", !flush.contains("pendingText"))
        assertTrue("leave must call flushText()", body.contains("flushText()"))
        assertTrue("leave must not depend on pendingText", !body.contains("pendingText"))
    }

    @Test fun topicFieldsTrackLatestTextAndSaveOnlyCommitted() {
        val s = src("TopicsUi.kt")
        for (v in listOf("name = v; if (c)", "kw = v; if (c)", "ch = v; if (c)"))
            assertTrue("Field callback must update state first, then save only when committed: $v", s.contains(v))
    }

    @Test fun keywordsPageLeaveSavesLatestAndDebounceSavesCommitted() {
        val s = src("HomeScreen.kt")
        val page = s.substring(s.indexOf("fun KeywordsPage"))
        assertTrue("leave must save keywords (latest text) and read the answer", page.contains("val leave: () -> Unit = { scope.launch { keywords?.let { if (!Settings.setKeywords(ctx, it)) kwSaveFailed = true }; back() } }"))
        assertTrue("debounce must read kwCommitted", page.contains("LaunchedEffect(kwCommitted)"))
        assertTrue("onValueChange must track keywords and set kwCommitted only when committed",
            page.contains("keywords = t; if (c) kwCommitted = t"))
    }
}
