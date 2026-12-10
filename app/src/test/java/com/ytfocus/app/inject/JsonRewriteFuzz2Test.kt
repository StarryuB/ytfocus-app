package com.ytfocus.app.inject

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * lane/json-rewrite-fuzz2. Seeded fuzz (FuzzSize.cases(), seed 20261208) of JsonFilter.process on hostile but mostly valid documents:
 * numbers that overflow a double, odd escapes, lone surrogates, BOM, duplicate keys, truncation, nesting from 0 to 5000 levels.
 * Invariants: never throws; time bounded; the answer is the input itself or parses; a document without a blocked item comes back
 * unchanged (same string, byte for byte); a document with blocked items loses exactly those items and keeps the others.
 * NormJs / Kotlin parity for norm is in ImeViFuzzTest; the JSON filter exists only in Kotlin.
 * neutralizeHugeNumbers: Android's org.json refuses a number outside the double range (1e309 .. 1e999 have a 3-digit exponent), see the RED tests.
 */
class JsonRewriteFuzz2Test {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val rnd = Random(20261208L)
    private val n = com.ytfocus.app.FuzzSize.cases()
    private fun <T> pick(l: List<T>): T = l[rnd.nextInt(l.size)]
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))
    private fun vr(t: String) = "{\"videoRenderer\":{\"videoId\":\"id${t.hashCode()}\",\"title\":{\"simpleText\":\"$t\"}}}"

    private val scalars = listOf(
        "1", "-0", "0.5", "1e5", "1E+5", "1.7976931348623157e308", "4.9e-324", "0.1e-400", "123456789012345678901234567890", "-9223372036854775809",
        "1e999", "-1e999", "1e309", "1E+400", "1e9999", "9".repeat(310), "true", "false", "null",
        "\"\\u0000\"", "\"\\ud800\"", "\"\\udc00\\ud800\"", "\"\\/\\b\\f\\n\\r\\t\\\\\\\"\"", "\"\\u2028\\u2029\"", "\"\\ud83d\\ude00\"", "\"\u00e9\u0111\"", "\"\"")

    private class Doc(val text: String, val blocked: List<String>, val kept: List<String>)

    /** A clean (valid, unique keys) document: renderers in a contents array under 0..150 wrappers, hostile scalars on distinct keys. */
    private fun cleanDoc(): Doc {
        val items = ArrayList<String>(); val blocked = ArrayList<String>(); val kept = ArrayList<String>()
        val count = 1 + rnd.nextInt(6)
        for (i in 0 until count) {
            if (rnd.nextInt(3) == 0) {
                val t = pick(listOf("badword", "a badword b", "BADWORD", "bad\\u0077ord", "x\\u0062adword"))
                blocked.add(t); items.add(vr(t))
            } else { val t = "keep$i"; kept.add(t); items.add(vr(t)) }
        }
        val extra = StringBuilder()
        for (k in 0 until rnd.nextInt(5)) extra.append("\"k$k\":").append(pick(scalars)).append(',')
        val arr = StringBuilder("[")
        for (k in items.indices) { if (k > 0) arr.append(','); arr.append(items[k]); if (rnd.nextInt(4) == 0) arr.append(',').append(pick(scalars)) }
        arr.append(']')
        var body = "{$extra\"contents\":$arr}"
        val d = pick(listOf(0, 0, 1, 5, 50, 150))
        for (i in 0 until d) body = "{\"w$i\":$body}"
        return Doc(body, blocked, kept)
    }

    private fun parses(s: String): Boolean = try { JSONObject(s); true } catch (e: Exception) { false }
    private fun timed(s: String): String { val t0 = System.nanoTime(); val o = JsonFilter.process(s); val ms = (System.nanoTime() - t0) / 1_000_000; assertTrue("took $ms ms for ${s.length} chars", ms < com.ytfocus.app.Slow.ms(8000)); return o }

    @Test fun cleanDocumentsAreFilteredExactlyOrReturnedUnchanged() {
        cfg()
        val bad = ArrayList<String>()
        for (i in 0 until n / 3) {
            val d = cleanDoc()
            val out = timed(d.text)
            if (d.blocked.isEmpty()) { if (out != d.text && bad.size < 8) bad.add("changed without a blocked item: ${d.text.take(160)}"); continue }
            if (out == d.text) { if (bad.size < 8) bad.add("blocked item survived: ${d.text.take(160)}"); continue }
            if (!parses(out) && bad.size < 8) bad.add("output does not parse: ${out.take(160)}")
            for (b in d.blocked) if ((out.contains("badword") || out.contains("BADWORD") || out.contains("bad\\u0077ord") || out.contains("x\\u0062adword")) && bad.size < 8) bad.add("blocked '$b' still there")
            for (k in d.kept) if (!out.contains(k) && bad.size < 8) bad.add("kept '$k' lost: ${d.text.take(160)}")
        }
        assertEquals("json rewrite: $bad", 0, bad.size)
    }

    @Test fun hostileMutationsNeverThrowAndAnswerIsInputOrParses() {
        cfg()
        val bad = ArrayList<String>()
        val hostile = listOf("\uFEFF", "\uD800", "\uDC00", "\u0000", "\u2028", "\"", "\\", "{", "}", "[", "]", ",", ":", "1e999", "\"\\u", "/*", "\u0001")
        for (i in 0 until n / 3) {
            var s = cleanDoc().text
            when (rnd.nextInt(6)) {
                0 -> s = "\uFEFF" + s
                1 -> s = s.substring(0, rnd.nextInt(s.length + 1))
                2 -> { val at = rnd.nextInt(s.length + 1); s = s.substring(0, at) + pick(hostile) + s.substring(at) }
                3 -> s = s.replace("\"contents\":", "\"contents\":[],\"contents\":")
                4 -> s = s + pick(listOf(" ", "\n", "x", "{}", "\u0000"))
                else -> { val at = rnd.nextInt(s.length + 1); s = s.substring(0, at) + "\"title\":\"a" + pick(hostile) + "b\"," + s.substring(at) }
            }
            val out = try { timed(s) } catch (t: Throwable) { if (t is AssertionError) throw t; bad.add("threw ${t.javaClass.simpleName} for ${s.take(120).map { it.code.toString(16) }}"); continue }
            assertNotNull(out)
            if (out != s && !parses(out) && bad.size < 8) bad.add("answer neither input nor parseable: ${out.take(120)}")
            if (bad.size >= 8) break
        }
        assertEquals("mutations: $bad", 0, bad.size)
    }

    @Test fun deepNestingIsReturnedUnchangedAndFast() {
        cfg()
        for (d in listOf(199, 201, 300, 1000, 1500, 5000)) {
            for (shape in 0..1) {
                val open = if (shape == 0) "{\"w\":" else "["
                val close = if (shape == 0) "}" else "]"
                val inner = "{\"contents\":[${vr("badword")},${vr("keep")}]}"
                val s = (if (shape == 0) open.repeat(d) + inner + close.repeat(d) else "{\"a\":" + open.repeat(d) + inner + close.repeat(d) + "}")
                val out = timed(s)
                if (d > JsonFilter.MAX_WALK_DEPTH + 2) assertEquals("depth $d shape $shape must come back untouched", s, out)
            }
        }
    }

    @Test fun manyItemsAndOneLongStringStayBounded() {
        cfg()
        val sb = StringBuilder("{\"contents\":[")
        for (i in 0 until 20000) { if (i > 0) sb.append(','); sb.append(vr(if (i % 7 == 0) "badword $i" else "keep$i")) }
        sb.append("],\"n\":1e309}")
        val out = timed(sb.toString())
        assertFalse(out.contains("badword")); assertTrue(out.contains("keep1\""))
        val long = "{\"contents\":[" + vr("x".repeat(300_000) + " badword") + "," + vr("keep") + "]}"
        val o2 = timed(long)
        assertFalse(o2.contains("badword")); assertTrue(o2.contains("keep"))
    }

    // ---- neutralizeHugeNumbers: the retry for a number Android's org.json refuses (outside the double range)

    @Test fun numbersOutsideTheDoubleRangeAreNeutralisedWhateverTheExponentLength() {
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":1e999}"))
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":-1e999}"))
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":1e309}"))
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":1E+400}"))
        assertEquals("{\"a\":[0,2,0]}", JsonFilter.neutralizeHugeNumbers("{\"a\":[1e999,2,-2.5e500]}"))
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":1.8e308}"))
    }

    @Test fun numbersInsideTheDoubleRangeAndStringsAreLeftAlone_regression() {
        assertNull(JsonFilter.neutralizeHugeNumbers("{\"n\":1.7976931348623157e308}"))
        assertNull(JsonFilter.neutralizeHugeNumbers("{\"n\":1e308,\"m\":-1e-999,\"p\":4.9e-324}"))
        assertNull(JsonFilter.neutralizeHugeNumbers("{\"s\":\"1e999 and 1e400\"}"))
        assertNull(JsonFilter.neutralizeHugeNumbers("{\"s\":\"a\\\"1e999\"}"))
    }

    @Test fun veryLongExponentsAndMantissasAreStillNeutralised_regression() {
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":1e9999}"))
        assertEquals("{\"n\":0}", JsonFilter.neutralizeHugeNumbers("{\"n\":" + "9".repeat(400) + "}"))
    }
}
