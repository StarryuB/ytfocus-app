package com.ytfocus.app.ui

import com.ytfocus.app.inject.KeywordText
import com.ytfocus.app.inject.Topic
import com.ytfocus.app.inject.Topics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

/** Deleting a topic is one tap and can be undone for 5 s (no "tap again", no dialog). */
class TopicUndoTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun r() = TopicUndo.clear()
    private val t = Topic("Mưa", keywords = listOf("bão"))

    @Test fun undoWindowIsFiveSeconds() = assertEquals(5_000L, TopicUndo.WINDOW_MS)

    @Test fun deletedTopicIsAvailableForFiveSeconds() {
        TopicUndo.push(t, 2, now = 1_000L)
        assertNotNull(TopicUndo.peek(5_999L))
        assertEquals(t, TopicUndo.peek(5_999L)!!.topic)
        assertEquals(2, TopicUndo.peek(5_999L)!!.index)
        assertNull(TopicUndo.peek(6_000L))
    }

    @Test fun takeGivesItOnceAndNeverAfterExpiry() {
        TopicUndo.push(t, 0, 1_000L)
        assertNotNull(TopicUndo.take(2_000L)); assertNull(TopicUndo.take(2_001L))
        TopicUndo.push(t, 0, 1_000L)
        assertNull(TopicUndo.take(7_000L))
    }

    @Test fun anotherDeleteReplacesThePreviousUndo() {
        TopicUndo.push(t, 0, 1_000L); TopicUndo.push(Topic("Khác"), 1, 2_000L)
        assertEquals("Khác", TopicUndo.peek(2_500L)!!.topic.name)
    }

    @Test fun undoPutsTheTopicBackWhereItWas() {
        val a = Topic("a"); val b = Topic("b"); val c = Topic("c")
        val json = Topics.toJson(listOf(a, b, c))
        val without = Topics.removeAt(json, 1)
        assertEquals(listOf(a, b, c), Topics.fromJson(Topics.insertAt(without, 1, b)))
        assertEquals(listOf(a, c, b), Topics.fromJson(Topics.insertAt(without, 99, b)))
        assertEquals(listOf(b, a, c), Topics.fromJson(Topics.insertAt(without, -3, b)))
    }

    @Test fun sameKeywordTwiceCountsOnce() {
        assertEquals(listOf("a", "b", "=a"), KeywordText.dedupe(listOf("a", "A", "b", "a", "=a")))
        assertEquals(listOf("a", "b"), KeywordText.dedupe(KeywordText.lines("a\n\n  \nb\nA\u00A0\n")))
    }
}
