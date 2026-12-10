package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/** Hostile / broken JSON must never throw (incl. StackOverflowError) and must come back as text. */
class JsonFilterFuzzTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val cfg = Config(keywords = listOf("nhac", "=game"), hideShorts = true, hideMixes = true, hidePlaylist = true)
    private fun run(f: () -> String): String { FilterConfig.update(cfg); return f() }
    private fun vid(t: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""

    @Test fun deepNestingObjects() {
        for (d in listOf(100, 1000, 5000, 20000, 200000)) {
            val s = "{\"a\":".repeat(d) + "1" + "}".repeat(d)
            assertTrue("depth $d", run { JsonFilter.process(s) }.isNotEmpty())
        }
    }
    @Test fun deepNestingArrays() {
        for (d in listOf(1000, 20000, 200000)) {
            val s = "[".repeat(d) + "]".repeat(d)
            assertTrue(run { JsonFilter.process(s) }.isNotEmpty())
            assertTrue(run { JsonFilter.processPlayer(s) }.isNotEmpty())
        }
    }
    @Test fun deepNestingAroundRenderers() {
        val s = "{\"contents\":" + "[".repeat(3000) + vid("nhac lofi") + "]".repeat(3000) + "}"
        assertTrue(run { JsonFilter.process(s) }.isNotEmpty())
    }
    @Test fun brokenAndWeirdDocuments() {
        val docs = listOf("", " ", "{", "}", "[", "null", "true", "\"x\"", "{\"a\":}", "{\"a\":1,}", "{'a':1}", "{\"a\":1e999999}",
            "{\"a\":" + "9".repeat(100000) + "}", "{\"videoRenderer\":null}", "{\"videoRenderer\":[]}", "{\"videoRenderer\":{\"title\":null}}",
            "{\"videoRenderer\":{\"title\":{\"runs\":null}}}", "{\"videoRenderer\":{\"title\":{\"runs\":[null,1,\"x\",{}]}}}",
            "{\"contents\":[null,[],{}, 1, \"a\"]}", "\u0000\u0000", "{\"a\":\"\\ud800\"}", "{\"a\":\"\\u0000\"}", "\uFEFF{\"a\":1}")
        for (d in docs) {
            assertNotNull(run { JsonFilter.process(d) })
            assertNotNull(run { JsonFilter.processPlayer(d) })
            assertNotNull(run { JsonFilter.processInitialData(d) })
        }
    }
    @Test fun randomMutationsKeepKnownCardRemoval() {
        val base = "{\"contents\":[" + vid("Nhạc lofi") + "," + vid("Python") + "]}"
        val rnd = Random(42)
        val alphabet = "{}[]\",:\\ \u0000\uD800\u202E0e-+.nulltrue\n"
        var parsedOk = 0
        for (i in 0 until 3000) {
            val sb = StringBuilder(base)
            repeat(1 + rnd.nextInt(6)) {
                when (rnd.nextInt(3)) {
                    0 -> if (sb.isNotEmpty()) sb.deleteCharAt(rnd.nextInt(sb.length))
                    1 -> sb.insert(rnd.nextInt(sb.length + 1), alphabet[rnd.nextInt(alphabet.length)])
                    else -> if (sb.isNotEmpty()) sb.setCharAt(rnd.nextInt(sb.length), alphabet[rnd.nextInt(alphabet.length)])
                }
            }
            val s = sb.toString()
            val out = run { JsonFilter.process(s) }
            val intact = s.contains(vid("Nh\u1ea1c lofi")) || s.contains(vid("Nhạc lofi"))
            if (out != s) { parsedOk++; if (intact) assertFalse("blocked card survived: $s", out.contains("Nh\u1ea1c lofi") && out.contains("videoRenderer")) }
        }
        assertTrue(parsedOk > 0)
    }
    @Test fun hugeDocumentWithManyCards() {
        val sb = StringBuilder("{\"contents\":[")
        for (i in 0 until 40000) { if (i > 0) sb.append(','); sb.append(vid(if (i % 3 == 0) "nhac $i" else "other $i")) }
        sb.append("]}")
        val t0 = System.nanoTime()
        val out = run { JsonFilter.process(sb.toString()) }
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertFalse(out.contains("nhac 3\""))
        assertTrue("took ${ms}ms", ms < com.ytfocus.app.Slow.ms(8000))
    }
}
