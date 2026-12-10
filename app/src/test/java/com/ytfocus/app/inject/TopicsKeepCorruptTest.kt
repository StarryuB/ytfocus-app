package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* A stored topics value that cannot be parsed must survive every edit byte for byte. SYNTHETIC. RED first, NOT run. */
class TopicsKeepCorruptTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val corrupt = listOf("[{", "{}", "\u0000", "not json", "[\"unterminated", "{\"a\":1}", "[" + "[".repeat(30000))
    private val t = Topic("N", keywords = listOf("k"))
    private val preset = Preset("p", false, listOf("x"))

    @Test fun appendKeepsCorrupt() { for (c in corrupt) assertEquals(c, Topics.append(c, t)) }
    @Test fun replaceKeepsCorrupt() { for (c in corrupt) assertEquals(c, Topics.replaceAt(c, 0) { it.copy(name = "Z") }) }
    @Test fun removeKeepsCorrupt() { for (c in corrupt) assertEquals(c, Topics.removeAt(c, 0)) }
    @Test fun removeIfEmptyKeepsCorrupt() { for (c in corrupt) assertEquals(c, Topics.removeIfEmpty(c, 0, "New topic")) }
    @Test fun addPresetKeepsCorrupt() { for (c in corrupt) assertEquals(c, Topics.addPreset(c, "P", preset)) }
    @Test fun readsStillFallBackToEmpty() { for (c in corrupt) assertTrue(Topics.fromJson(c).isEmpty()) }
    @Test fun nullOrBlankStillStartsAFreshList() {
        for (c in listOf(null, "", "  ")) assertEquals(1, Topics.fromJson(Topics.append(c, t)).size)
    }
    @Test fun validStoredStillEdits() {
        val j = Topics.toJson(listOf(t))
        assertEquals(2, Topics.fromJson(Topics.append(j, Topic("M"))).size)
        assertEquals("Z", Topics.fromJson(Topics.replaceAt(j, 0) { it.copy(name = "Z") })[0].name)
        assertTrue(Topics.fromJson(Topics.removeAt(j, 0)).isEmpty())
    }
}
