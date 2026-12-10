package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** lane/topics-ids: presets match by id (a custom topic with the same NAME does not block them), topics carry a stable id so an edit or an Undo
 *  lands on the right topic after the list changed. SYNTHETIC. Written RED first (stubs), not run: no JVM on rig Y. */
class TopicIdsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val study = Preset("study", true, listOf("lecture"))
    private fun names(j: String) = Topics.fromJson(j).map { it.name }
    private val legacy = """[{"name":"A","keywords":["a"]},{"name":"B","show":true},{"name":"C","channels":["@c"]}]"""

    // ---- (4) presets match by id
    @Test fun presetIsAddedEvenWhenACustomTopicHasTheSameName() {
        val j = Topics.addPreset(Topics.toJson(listOf(Topic("Study", keywords = listOf("mine")))), "Study", study)
        val l = Topics.fromJson(j)
        assertEquals(2, l.size)
        assertEquals("study", l[1].preset); assertEquals(listOf("mine"), l[0].keywords)
    }
    @Test fun presetNameClashGetsADistinctName() {
        val j = Topics.addPreset(Topics.toJson(listOf(Topic("Study"))), "study", study)
        val n = names(j)
        assertEquals(2, n.size); assertNotEquals(n[0].lowercase(), n[1].lowercase())
        assertTrue(n[1].startsWith("study", ignoreCase = true))
    }
    @Test fun blankPresetNameFallsBackToTheId() {
        val l = Topics.fromJson(Topics.addPreset("[]", "  ", study))
        assertEquals(1, l.size); assertEquals("study", l[0].name)
    }
    @Test fun samePresetIdTwiceIsStillOnlyOne() {
        val once = Topics.addPreset("[]", "Study", study)
        assertEquals(1, Topics.fromJson(Topics.addPreset(once, "Study", study)).size)
        assertEquals("a renamed preset topic still counts", 1,
            Topics.fromJson(Topics.addPreset(Topics.replaceAt(once, 0) { it.copy(name = "My study") }, "Study", study)).size)
    }

    // ---- (5) ids
    @Test fun oldTopicsWithoutIdGetStableDistinctIds() {
        val a = Topics.fromJson(legacy).map { it.id }; val b = Topics.fromJson(legacy).map { it.id }
        assertEquals(a, b); assertTrue(a.all { it.isNotBlank() }); assertEquals(3, a.toSet().size)
    }
    @Test fun idsSurviveAnEditAndADeleteOfAnotherTopic() {
        val before = Topics.fromJson(legacy).map { it.id }
        val edited = Topics.replaceAt(legacy, 0) { it.copy(name = "A2") }
        assertEquals(before, Topics.fromJson(edited).map { it.id })
        val removed = Topics.removeAt(edited, 0)
        assertEquals("ids written by the first edit stay with their topics", before.drop(1), Topics.fromJson(removed).map { it.id })
    }
    @Test fun toJsonAndParseKeepTheId() {
        val j = Topics.toJson(listOf(Topic("A", id = "x1"), Topic("B", id = "x2")))
        assertEquals(listOf("x1", "x2"), Topics.fromJson(j).map { it.id })
    }
    @Test fun duplicateOrBlankStoredIdsAreMadeUnique() {
        val l = Topics.fromJson("""[{"name":"A","id":"d"},{"name":"B","id":"d"},{"name":"C","id":""}]""")
        assertEquals(3, l.map { it.id }.toSet().size); assertTrue(l.all { it.id.isNotBlank() })
    }
    @Test fun appendAndAddPresetGiveTheNewTopicAnId() {
        assertTrue(Topics.fromJson(Topics.append("[]", Topic("N"))).single().id.isNotBlank())
        assertTrue(Topics.fromJson(Topics.addPreset("[]", "S", study)).single().id.isNotBlank())
        val two = Topics.append(Topics.append("[]", Topic("N")), Topic("M"))
        assertEquals(2, Topics.fromJson(two).map { it.id }.toSet().size)
    }
    @Test fun replaceByIdAfterTheListChangedTouchesOnlyThatTopic() {
        val ids = Topics.fromJson(legacy).map { it.id }
        val changed = Topics.removeAt(Topics.insertAt(legacy, 0, Topic("Z")), 1)   /* [Z, B, C]: index 1 is now B, A is gone */
        val out = Topics.fromJson(Topics.replaceById(changed, ids[2]) { it.copy(name = "C2") })
        assertEquals(listOf("Z", "B", "C2"), out.map { it.name })
        assertEquals("a topic that is gone changes nothing", Topics.fromJson(changed), Topics.fromJson(Topics.replaceById(changed, ids[0]) { it.copy(name = "nope") }))
    }
    @Test fun replaceByIdKeepsTheId() {
        val id = Topics.fromJson(legacy)[1].id
        assertEquals(id, Topics.fromJson(Topics.replaceById(legacy, id) { it.copy(id = "other", name = "B2") })[1].id)
    }
    @Test fun replaceByIdOnUnreadableTextLeavesItAlone() { assertEquals("garbage", Topics.replaceById("garbage", "x") { it.copy(name = "n") }) }

    // ---- Undo
    @Test fun undoInsertClampsTheIndexToTheList() {
        val j = Topics.toJson(listOf(Topic("A", id = "a"), Topic("B", id = "b")))
        assertEquals(listOf("A", "B", "Z"), names(Topics.insertAt(j, 99, Topic("Z", id = "z"))))
        assertEquals(listOf("Z", "A", "B"), names(Topics.insertAt(j, -5, Topic("Z", id = "z"))))
    }
    @Test fun undoKeepsTheDeletedTopicsIdUnlessAnotherTopicTookIt() {
        val j = Topics.toJson(listOf(Topic("A", id = "a"), Topic("B", id = "b")))
        assertEquals("b", Topics.fromJson(Topics.insertAt(Topics.removeAt(j, 1), 1, Topic("B", id = "b")))[1].id)
        val clash = Topics.fromJson(Topics.insertAt(j, 0, Topic("B again", id = "b")))
        assertEquals(3, clash.size); assertEquals(3, clash.map { it.id }.toSet().size)
    }
    @Test fun oldJsonWithoutPresetOrIdStillReads() {
        val l = Topics.fromJson("""[{"name":"Games","show":false,"enabled":true,"keywords":["minecraft"],"channels":["TED"]}]""")
        assertEquals("", l[0].preset); assertEquals(listOf("minecraft"), l[0].keywords); assertTrue(l[0].enabled)
    }
}
