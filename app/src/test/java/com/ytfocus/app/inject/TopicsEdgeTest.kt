package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Edge cases of the stored-topics JSON and of compile() (review of 1.34). */
class TopicsEdgeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val base = Config(hideShorts = false, hideMixes = false, hidePlaylist = false)

    @Test fun fromJsonTrimsAndDropsBlankEntries() {
        val t = Topics.fromJson("""[{"name":"A","keywords":["  x ","","   ","y"],"channels":[" c "]}]""").single()
        assertEquals(listOf("x", "y"), t.keywords); assertEquals(listOf("c"), t.channels)
    }
    @Test fun fromJsonDefaultsForMissingFields() {
        val t = Topics.fromJson("""[{}]""").single()
        assertEquals("", t.name); assertFalse(t.show); assertTrue(t.enabled); assertEquals("", t.preset)
        assertTrue(t.keywords.isEmpty() && t.channels.isEmpty())
    }
    @Test fun fromJsonSkipsNonObjectElementsButKeepsTheRest() {
        val l = Topics.fromJson("""[1,"x",null,{"name":"ok"}]""")
        assertEquals(listOf("ok"), l.map { it.name })
    }
    @Test fun fromJsonOfObjectOrBlankIsEmpty() {
        assertTrue(Topics.fromJson("""{"name":"a"}""").isEmpty())
        assertTrue(Topics.fromJson("   ").isEmpty()); assertTrue(Topics.fromJson(null).isEmpty()); assertTrue(Topics.fromJson("[").isEmpty())
    }
    @Test fun vietnameseAndQuotesRoundTrip() {
        val l = listOf(Topic("Chủ đề \"một\"", true, true, listOf("từ khóa", "=đúng", "a\\b"), listOf("Kênh Việt"), "p1"))
        assertEquals(l, Topics.fromJson(Topics.toJson(l)))
    }
    @Test fun negativeOrHugeIndexIsNoopForEdits() {
        /* ids are given: a row stored without one is assigned "L<n>" by any edit, which is a write, not a no-op */
        val j = Topics.toJson(listOf(Topic("a", id = "ia"), Topic("b", id = "ib")))
        for (i in listOf(-1, 2, Int.MAX_VALUE, Int.MIN_VALUE)) {
            assertEquals(j, Topics.replaceAt(j, i) { it.copy(name = "z") })
            assertEquals(j, Topics.removeAt(j, i))
            assertEquals(j, Topics.removeIfEmpty(j, i, "New"))
        }
    }
    @Test fun editsOnNullStoreAreSafe() {
        assertEquals("[]", Topics.removeAt(null, 0)); assertEquals("[]", Topics.replaceAt(null, 0) { it })
    }
    @Test fun removeIfEmptyTreatsBlankNameAsUntouchedButNotAKeyword() {
        val j = Topics.toJson(listOf(Topic("  "), Topic("New", keywords = listOf("k"))))
        assertEquals(1, Topics.fromJson(Topics.removeIfEmpty(j, 0, "New")).size)
        assertEquals(2, Topics.fromJson(Topics.removeIfEmpty(j, 1, "New")).size)
    }
    @Test fun addPresetIsSkippedByPresetIdOnlyASameNameCustomTopicGetsANumberedName() {
        val p = Preset("games", true, listOf("k"))
        val j = Topics.toJson(listOf(Topic("Games")))
        assertEquals(listOf("Games", "Games 2"), Topics.fromJson(Topics.addPreset(j, "Games", p)).map { it.name })
        assertEquals(2, Topics.fromJson(Topics.addPreset(j, "Trò chơi", p)).size)
        val once = Topics.addPreset(j, "Trò chơi", p)
        assertEquals("the same preset twice adds nothing", 2, Topics.fromJson(Topics.addPreset(once, "Trò chơi", p)).size)
    }
    @Test fun compileKeepsBaseKeywordsAndSplitsHideShow() {
        val c = Topics.compile(base.copy(keywords = listOf("own")), listOf(
            Topic("h", false, true, listOf("hk"), listOf("hc")),
            Topic("s", true, true, listOf("sk"), listOf("sc")),
            Topic("off", false, false, listOf("nope"), listOf("nope"))))
        assertEquals(listOf("own", "hk"), c.keywords); assertEquals(listOf("hc"), c.hideChannels)
        assertEquals(listOf("sk"), c.showKeywords); assertEquals(listOf("sc"), c.showChannels)
    }
    @Test fun compileOfNothingChangesNothing() {
        assertEquals(base, Topics.compile(base, emptyList()))
        assertEquals(base, Topics.compile(base, listOf(Topic("x", enabled = false, keywords = listOf("k")))))
    }
    @Test fun showTopicWithNoKeywordsAddsNoShowFilter() {
        val c = Topics.compile(base, listOf(Topic("s", true, true)))
        assertTrue(c.showKeywords.isEmpty() && c.showChannels.isEmpty())
    }
}
