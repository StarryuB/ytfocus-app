package com.ytfocus.app.inject

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test

/** lane/topics-final: holes found by reading the Topics flow. Delete by index after the list changed; a 101st topic written and silently lost; names of only
 *  control or zero-width characters shown as an invisible title and kept as "touched". SYNTHETIC. Written RED first (stubs), not run: no JVM on rig Y. */
class TopicsFinalTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val study = Preset("study", true, listOf("lecture"))
    private fun full(n: Int = Topics.MAX_TOPICS) = Topics.toJson((0 until n).map { Topic("T$it", id = "i$it") })
    private fun raw(j: String) = JSONArray(j).length()

    // ---- delete by id (the editor opened a topic, then the list changed)
    @Test fun removeByIdAfterAnInsertBeforeItRemovesThatTopic() {
        var j = Topics.toJson(listOf(Topic("A", id = "a"), Topic("B", id = "b")))
        j = Topics.insertAt(j, 0, Topic("N", id = "n"))                       /* B is index 2 now; the editor still thinks 1 */
        assertEquals(listOf("N", "A"), Topics.fromJson(Topics.removeById(j, "b")).map { it.name })
        assertEquals(2, Topics.indexOfId(j, "b")); assertEquals(-1, Topics.indexOfId(j, "zz"))
    }
    @Test fun removeByIdOfAGoneTopicChangesNothing() {
        val j = Topics.toJson(listOf(Topic("A", id = "a")))
        assertEquals(listOf("A"), Topics.fromJson(Topics.removeById(j, "zz")).map { it.name })
        assertEquals("garbage", Topics.removeById("garbage", "a"))
    }

    // ---- the 100 topic cap is kept in what is written, not only in what is read
    @Test fun appendAtTheCapWritesNothing() { assertEquals(Topics.MAX_TOPICS, raw(Topics.append(full(), Topic("one more")))) }
    @Test fun addPresetAtTheCapWritesNothing() { assertEquals(Topics.MAX_TOPICS, raw(Topics.addPreset(full(), "Study", study))) }
    @Test fun undoInsertAtTheCapWritesNothing() { assertEquals(Topics.MAX_TOPICS, raw(Topics.insertAt(full(), 3, Topic("back", id = "x")))) }
    @Test fun oneBelowTheCapStillTakesOne() {
        assertEquals(Topics.MAX_TOPICS, raw(Topics.append(full(99), Topic("last"))))
        assertEquals("T99 is the last one kept", "last", Topics.fromJson(Topics.append(full(99), Topic("last"))).last().name)
    }

    // ---- names of only invisible characters
    @Test fun displayNameFallsBackForBlankAndInvisibleNames() {
        assertEquals("New", Topics.displayName("", "New")); assertEquals("New", Topics.displayName("\u200B\u00A0\n", "New"))
        assertEquals("New", Topics.displayName("\u0007\uFEFF", "New")); assertEquals("Study", Topics.displayName("  Study ", "New"))
    }
    @Test fun anInvisibleNameIsStillAnUntouchedNewTopic() {
        val j = Topics.toJson(listOf(Topic("\u200B", id = "z"), Topic("keep", keywords = listOf("k"), id = "k")))
        assertEquals(listOf("k"), Topics.fromJson(Topics.removeIfEmptyById(j, "z", "New topic")).map { it.id })
        assertEquals(listOf("k"), Topics.fromJson(Topics.removeIfEmpty(j, 0, "New topic")).map { it.id })
    }
    @Test fun presetWithAnInvisibleNameUsesItsId() {
        assertEquals("study", Topics.fromJson(Topics.addPreset("[]", "\u200B \u0007", study)).single().name)
    }
}
