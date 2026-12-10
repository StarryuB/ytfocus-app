package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/fuzz-prefs. Stored topics JSON with wrong shapes: the good topics around a bad one still load, the cap of 100 counts topics (not junk
 * elements), and compile keeps its 20,000 cap. Pure Topics.fromJson / compile, SYNTHETIC. Written, NOT compiled, NOT run.
 * Already covered elsewhere and not repeated: non-string keyword entries, null name, 300 topics capped, 20,000 mutations, deep nesting, corrupt value kept by edits.
 */
class TopicsStoredShapesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun good(i: Int) = """{"name":"T$i","show":false,"enabled":true,"keywords":["k$i"],"channels":["c$i"],"preset":"p$i"}"""

    @Test fun wrongTypedFieldsKeepTheTopicWithThatFieldEmpty() {
        fun exp(n: String, k: List<String>, c: List<String>) = Triple(n, k, c)
        val cases = listOf(
            """{"name":"A","keywords":5,"channels":["c"]}""" to exp("A", emptyList(), listOf("c")),
            """{"name":"A","keywords":["k"],"channels":null}""" to exp("A", listOf("k"), emptyList()),
            """{"name":"A","keywords":"k","channels":{"x":1}}""" to exp("A", emptyList(), emptyList()),
            """{"name":"A","keywords":[null,"k",5,["z"],{"a":1},true],"channels":[]}""" to exp("A", listOf("k"), emptyList())
        )
        for ((json, exp) in cases) {
            val t = Topics.fromJson("[$json]")
            assertEquals(json, 1, t.size)
            assertEquals(json, exp.first, t[0].name); assertEquals(json, exp.second, t[0].keywords); assertEquals(json, exp.third, t[0].channels)
        }
    }
    @Test fun wrongTypedFlagsFallBackToDefaults() {
        val t = Topics.fromJson("""[{"name":"A","show":"yes","enabled":null},{"name":"B","show":1,"enabled":0},{"name":"C","show":true,"enabled":false}]""")
        assertEquals(3, t.size); assertEquals(listOf("A", "B", "C"), t.map { it.name })
        assertTrue("a null/garbled 'enabled' must not turn a topic off (default true)", t[0].enabled)
        assertTrue(t[2].show); assertFalse(t[2].enabled)
    }
    @Test fun goodTopicsAroundBrokenElementsAllLoad() {
        val s = "[" + listOf("null", "5", "\"str\"", good(1), "[]", "{}", good(2), "{\"name\":[1]}", good(3), "true").joinToString(",") + "]"
        val names = Topics.fromJson(s).map { it.name }
        assertTrue("T1 T2 T3 must all load, got $names", names.containsAll(listOf("T1", "T2", "T3")))
    }
    @Test fun junkElementsDoNotUseUpTheHundredSlots() {
        val s = "[" + (List(300) { "null" } + List(120) { good(it) }).joinToString(",") + "]"
        val t = Topics.fromJson(s)
        assertEquals("100 good topics follow 300 junk elements: the cap counts topics", Topics.MAX_TOPICS, t.size)
        assertEquals("T0", t[0].name)
    }
    @Test fun fiveThousandTopicsGiveExactlyTheCapAndKeepTheFirstOnes() {
        val s = "[" + (0 until 5000).joinToString(",") { good(it) } + "]"
        val t = Topics.fromJson(s)
        assertEquals(Topics.MAX_TOPICS, t.size); assertEquals("T0", t.first().name); assertEquals("T99", t.last().name)
    }
    @Test fun hugeJunkArrayIsScannedInBoundedTime() {
        val s = "[" + List(500_000) { "0" }.joinToString(",") + "]"
        val t0 = System.nanoTime(); val r = Topics.fromJson(s); val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue(r.isEmpty()); assertTrue("scan took $ms ms", ms < com.ytfocus.app.Slow.ms(30_000))
    }
    @Test fun duplicateIdsAndNamesAreKeptAsStoredAndCountedOnce() {
        val t = Topics.fromJson("[" + good(1) + "," + good(1) + "," + good(1) + "]")
        assertEquals(3, t.size)
        val c = Topics.compile(Config(), t)
        assertEquals("compile counts a repeated line once (ad8ec4fe, KeywordText.dedupe rules)", listOf("k1"), c.keywords)
    }
    @Test fun unknownVersionWrapperIsReadAsEmptyAndLeftAloneByEdits() {
        for (s in listOf("""{"version":2,"topics":[${good(1)}]}""", """{"v":99}""", "\u0000" + "[" + good(1) + "]")) {
            assertEquals("an edit must not overwrite a value this build cannot read", s, Topics.append(s, Topic("N")))
        }
    }
    @Test fun unknownExtraFieldsFromANewerBuildAreIgnoredNotFatal() {
        val t = Topics.fromJson("""[{"name":"A","keywords":["k"],"channels":[],"preset":"","color":"red","schema":3,"extra":{"a":[1,2]}}]""")
        assertEquals(1, t.size); assertEquals("A", t[0].name)
    }
    @Test fun compileKeepsTheTwentyThousandCapWithManyEnabledTopics() {
        val many = (0 until 100).map { Topic("T$it", keywords = List(400) { k -> "w$it-$k" }, channels = List(400) { k -> "c$it-$k" }) }
        val c = Topics.compile(Config(keywords = listOf("mine")), many)
        assertEquals(Topics.MAX_COMPILED, c.keywords.size); assertEquals("the user's own keyword stays first", "mine", c.keywords.first())
        assertEquals(Topics.MAX_COMPILED, c.hideChannels.size)
        val shows = Topics.compile(Config(), many.map { it.copy(show = true) })
        assertEquals(Topics.MAX_COMPILED, shows.showKeywords.size); assertEquals(Topics.MAX_COMPILED, shows.showChannels.size)
    }
    @Test fun disabledTopicsAddNothingEvenWhenHuge() {
        val c = Topics.compile(Config(), listOf(Topic("off", enabled = false, keywords = List(5000) { "k$it" })))
        assertTrue(c.keywords.isEmpty())
    }
}
