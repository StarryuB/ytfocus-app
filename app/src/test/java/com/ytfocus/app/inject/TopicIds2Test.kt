package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** lane/critic15-topics: (2) Topic equality ignores the id, so ids need their own checks; (9) the editor works by id, never by index, after the list changed;
 *  (15) the keyword box dedupes and cuts the way the filter reads text. SYNTHETIC. Written RED first, not run: no JVM on rig Y. */
class TopicIds2Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    // ---- (2) ids are checked on their own (Topic.equals ignores them)
    @Test fun twoEqualTopicsKeepDifferentIdsAfterUndo() {
        val j = Topics.append(Topics.append("[]", Topic("")), Topic(""))
        val ids = Topics.fromJson(j).map { it.id }
        assertEquals(2, ids.toSet().size)
        val gone = Topics.fromJson(j)[0]
        val back = Topics.insertAt(Topics.removeAt(j, 0), 0, gone)
        assertEquals(ids, Topics.fromJson(back).map { it.id })
        assertEquals("a copy of the gone topic put back twice still gets its own id", 3,
            Topics.fromJson(Topics.insertAt(back, 0, gone)).map { it.id }.toSet().size)
    }
    @Test fun idsAreWrittenReadAndUniqueInEveryPath() {
        val a = Topics.fromJson(Topics.insertAt(Topics.append("[]", Topic("A", id = "k")), 0, Topic("B", id = "k")))
        assertEquals(2, a.map { it.id }.toSet().size); assertTrue(a.any { it.id == "k" })
        val p = Topics.fromJson(Topics.parse("""[{"name":"x","id":"q"},{"name":"y","id":"q"}]""").let { Topics.toJson(it!!) })
        assertEquals(2, p.map { it.id }.toSet().size)
    }
    @Test fun editorNeverUsesTopicEqualityOrIndexToFindATopic() {
        val src = File("src/main/java/com/ytfocus/app/ui/TopicsUi.kt").takeIf { it.exists() } ?: File("app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt")
        val t = src.readText()
        assertFalse("no indexOf (equality ignores the id)", Regex("""\.indexOf\(""").containsMatchIn(t))
        assertFalse("no index-based IfEmpty in the editor", t.contains("removeTopicIfEmpty(ctx, index"))
        assertFalse("no index-based update in the editor", Regex("""updateTopic\(ctx, index""").containsMatchIn(t))
        assertTrue("the open topic is looked up by its id", t.contains("firstOrNull { it.id == id }"))
    }

    // ---- (9) removeIfEmpty and the editor baseline by id
    @Test fun removeIfEmptyByIdDropsOnlyThatUntouchedTopic() {
        val j = Topics.toJson(listOf(Topic("New topic", id = "e1"), Topic("New topic", id = "e2"), Topic("Keep", keywords = listOf("k"), id = "k1")))
        val out = Topics.fromJson(Topics.removeIfEmptyById(j, "e2", "New topic"))
        assertEquals(listOf("e1", "k1"), out.map { it.id })
        assertEquals("a touched topic stays", 3, Topics.fromJson(Topics.removeIfEmptyById(j, "k1", "New topic")).size)
        assertEquals("a gone id changes nothing", 3, Topics.fromJson(Topics.removeIfEmptyById(j, "zz", "New topic")).size)
        assertEquals("unreadable text is left alone", "garbage", Topics.removeIfEmptyById("garbage", "e1", "New topic"))
    }
    @Test fun openATopicInsertBeforeItLeaveKeepsBothAndItsText() {
        var j = Topics.toJson(listOf(Topic("A", id = "a")))
        val tid = Topics.fromJson(j)[0].id                                  /* the editor opened A (index 0) */
        j = Topics.insertAt(j, 0, Topic("New topic", id = "n"))             /* another topic is put in front: A is index 1 now */
        j = Topics.replaceById(j, tid) { Topics.mergeText(it, Topics.TopicText("A edited", listOf("kw"), emptyList())) }   /* leave: save the text */
        j = Topics.removeIfEmptyById(j, tid, "New topic")                   /* leave: drop A only if it is the untouched new topic */
        val l = Topics.fromJson(j)
        assertEquals(listOf("New topic", "A edited"), l.map { it.name })
        assertEquals(listOf("kw"), l[1].keywords)
    }

    // ---- (15) dedupe and cut follow the filter
    @Test fun dedupeCountsTheWayTheFilterReads() {
        assertEquals(1, KeywordText.dedupe(listOf("Straße", "STRASSE")).size)
        assertEquals(1, KeywordText.dedupe(listOf("Việt", "Vie\u0323\u0302t")).size)     /* NFC and NFD */
        assertEquals(1, KeywordText.dedupe(listOf("ＡＢＣ", "abc")).size)                    /* full-width */
        assertEquals(listOf("Straße"), KeywordText.dedupe(listOf("Straße", "STRASSE")))   /* the first spelling stays */
        assertEquals(2, KeywordText.dedupe(listOf("abc", "=abc")).size)
        assertEquals("curly and straight apostrophe are one keyword", 1, KeywordText.dedupe(listOf("don't", "don\u2019t")).size)
    }
    @Test fun storedLinesAreCutAtAClusterNotInTheMiddleOfALetter() {
        val nfd = "e\u0323\u0302".repeat(100) + "e\u0323\u0302"          /* 101 clusters of 3 code points: the cut at 200 code points is inside a cluster */
        val j = Topics.toJson(listOf(Topic("n", keywords = listOf(nfd))))
        val k = Topics.fromJson(j)[0].keywords[0]
        assertTrue(k.codePointCount(0, k.length) <= KeywordText.MAX_LINE_CHARS)
        assertFalse("does not end on a bare base letter that lost its marks", k.endsWith("e") || k.endsWith("e\u0323"))
        assertEquals(k, KeywordText.lines(nfd).single())
    }
    @Test fun aLongNameIsCutAtAClusterAndMergeTextCapsToo() {
        val name = "a" + "e\u0323\u0302".repeat(120)                      /* 361 code points, cap 200 */
        val m = Topics.mergeText(Topic("x", id = "i"), Topics.TopicText(name, listOf("k"), emptyList()))
        assertTrue(m.name.codePointCount(0, m.name.length) <= Topics.MAX_NAME_CHARS)
        assertFalse(m.name.endsWith("e") || m.name.endsWith("e\u0323"))
        assertEquals(m.name, Topics.fromJson(Topics.toJson(listOf(m)))[0].name)
        assertEquals("i", m.id)
    }
    @Test fun mergeTextTrimsLinesTheSameWayAsParse() {
        val m = Topics.mergeText(Topic("x"), Topics.TopicText("n", listOf("\u200Bkw\u00A0"), listOf("  ch ")))
        assertEquals(listOf("kw"), m.keywords); assertEquals(listOf("ch"), m.channels)
        assertNotEquals(emptyList<String>(), m.keywords)
    }
}
