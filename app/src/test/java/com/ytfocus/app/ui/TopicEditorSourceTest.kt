package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Source checks for the topic editor and list (no gradle needed to read them). */
class TopicEditorSourceTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val src = listOf(File("src/main/java/com/ytfocus/app/ui/TopicsUi.kt"), File("app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt")).first { it.exists() }.readText()
    private val editor = src.substring(src.indexOf("fun TopicEditPage"), src.indexOf("private fun Field"))
    private val list = src.substring(src.indexOf("fun TopicsPage"), src.indexOf("fun TopicEditPage"))

    @Test fun deleteIsOneTapWithUndoNotTwoTaps() {
        assertTrue("no armed/two-tap state", !editor.contains("armedDelete") && !src.contains("DeleteTap"))
        assertTrue("delete stores the topic for Undo", editor.contains("TopicUndo.push("))
    }

    @Test fun listShowsAnUndoRowForFiveSeconds() {
        assertTrue(list.contains("TopicUndo.peek(") && list.contains("R.string.topic_undo") && list.contains("TopicUndo.WINDOW_MS"))
        assertTrue("announced politely", list.contains("liveRegion"))
    }

    @Test fun keywordsAndChannelsAreDedupedBeforeSaving() =
        assertTrue(editor.contains("KeywordText.dedupe("))

    @Test fun channelsBoxWarnsWhenOverTheLimitLikeKeywords() =
        assertTrue(Regex("""KeywordWarnings\(ch,\s*max = 0""").containsMatchIn(editor))
}
