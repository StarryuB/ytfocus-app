package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** Edits are applied to the stored list at write time, so a screen holding a stale (e.g. still empty) list cannot overwrite topics. */
class TopicsEditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val stored = Topics.toJson(listOf(Topic("A", true, true, listOf("a")), Topic("B", false, true, listOf("b"))))

    @Test fun appendKeepsStoredTopics() {
        val out = Topics.fromJson(Topics.append(stored, Topic("C")))
        assertEquals(listOf("A", "B", "C"), out.map { it.name })
    }
    @Test fun appendToNothingStarts() {
        assertEquals(listOf("C"), Topics.fromJson(Topics.append(null, Topic("C"))).map { it.name })
        assertEquals("garbage", Topics.append("garbage", Topic("C"))) /* unreadable stored text is left as it is (Topics.stored), never replaced by the edit result */
    }
    @Test fun replaceAtChangesOnlyThatTopic() {
        val out = Topics.fromJson(Topics.replaceAt(stored, 1) { it.copy(show = true, keywords = listOf("x")) })
        assertEquals(listOf("a"), out[0].keywords)
        assertTrue(out[1].show); assertEquals(listOf("x"), out[1].keywords)
    }
    @Test fun replaceAtOutOfRangeIsNoop() {
        assertEquals(Topics.fromJson(stored), Topics.fromJson(Topics.replaceAt(stored, 5) { it.copy(name = "zz") }))
    }
    @Test fun removeAt() {
        assertEquals(listOf("B"), Topics.fromJson(Topics.removeAt(stored, 0)).map { it.name })
        assertEquals(2, Topics.fromJson(Topics.removeAt(stored, 9)).size)
    }
    @Test fun addPresetOnce() {
        val p = Presets.builtin.first { it.id == "games" }
        val one = Topics.addPreset(null, "Games", p)
        val two = Topics.addPreset(one, "Games", p)
        assertEquals(1, Topics.fromJson(two).size)
        assertEquals("games", Topics.fromJson(two)[0].preset)
        assertFalse(Topics.fromJson(two)[0].show)
    }

    @Test fun removeIfEmptyDropsUntouchedNewTopic() {
        val j = Topics.append(Topics.append(stored, Topic("New topic")), Topic("New topic"))
        val one = Topics.removeIfEmpty(j, 2, "New topic")
        assertEquals(listOf("A", "B", "New topic"), Topics.fromJson(one).map { it.name })
        assertEquals(listOf("A", "B"), Topics.fromJson(Topics.removeIfEmpty(one, 2, "New topic")).map { it.name })
        assertEquals(listOf("A", "B"), Topics.fromJson(Topics.removeIfEmpty(Topics.append(stored, Topic("  ")), 2, "New topic")).map { it.name })
    }
    @Test fun removeIfEmptyKeepsEditedOrPresetOrOutOfRange() {
        for (t in listOf(Topic("Mine"), Topic("New topic", keywords = listOf("x")), Topic("New topic", channels = listOf("c")),
            Topic("New topic", preset = "games"))) {
            assertEquals(3, Topics.fromJson(Topics.removeIfEmpty(Topics.append(stored, t), 2, "New topic")).size)
        }
        assertEquals(2, Topics.fromJson(Topics.removeIfEmpty(stored, 7, "New topic")).size)
    }
}
