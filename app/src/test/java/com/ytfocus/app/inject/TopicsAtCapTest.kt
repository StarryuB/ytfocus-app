package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Topics page hides Add and Presets once the list is full (Settings.addTopic would refuse silently). Not run when written (no JVM on the rig). */
class TopicsAtCapTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun atCapOnlyFromTheMax() {
        assertFalse(Topics.atCap(0))
        assertFalse(Topics.atCap(Topics.MAX_TOPICS - 1))
        assertTrue(Topics.atCap(Topics.MAX_TOPICS))
        assertTrue(Topics.atCap(Topics.MAX_TOPICS + 1))
    }
}

class TopicsCanRestoreTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun presetTopicIsNotRestoredTwice() {
        val code = Topic("Code", preset = "code", id = "p1")
        assertTrue(Topics.canRestore(emptyList(), code))
        assertFalse(Topics.canRestore(listOf(Topic("Code", preset = "code", id = "p2")), code))
        assertTrue(Topics.canRestore(listOf(Topic("Code", id = "c")), Topic("Mine", id = "m")))
        val full = (0 until Topics.MAX_TOPICS).map { Topic("T$it", id = "i$it") }
        assertFalse(Topics.canRestore(full, Topic("X", id = "x")))
        assertTrue(Topics.fromJson(Topics.insertAt(Topics.toJson(listOf(Topic("Code", preset = "code", id = "p2"))), 0, code)).size == 1)
    }
}

class KeywordBoxBudgetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun aMaxBoxIsCutToTheCompileBudgetAndWarns() {
        val box = (0 until KeywordText.MAX_LINES).joinToString("\n") { i -> i.toString().padStart(5, '0') + "x".repeat(KeywordText.MAX_LINE_CHARS - 5) }
        assertTrue(KeywordText.overLimit(box))
        val kept = KeywordText.lines(box)
        assertTrue(kept.size < KeywordText.MAX_LINES)
        assertTrue(kept.sumOf { it.length + 3L } <= Topics.MAX_COMPILED_CHARS)
        assertEquals(kept, Topics.capChars(kept))
        assertFalse(KeywordText.overLimit((0 until 500).joinToString("\n") { "kw$it" }))
    }
}
