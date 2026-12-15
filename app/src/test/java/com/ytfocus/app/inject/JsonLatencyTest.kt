package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * N2 latency: JsonFilter.process on a ~200 KB youtubei response (the size of a real browse/search continuation),
 * with p50/p95 printed per phase. processChecked is parse -> walk -> serialize; the parse and the serialize are
 * measured on their own so a slow number can be attributed instead of just reported.
 *
 * The JVM's org.json is not Android's (Android's parser allocates differently), so this pins a ceiling and prints the
 * numbers; the rig's TTFB measurement is the truth for the device.
 */
class JsonLatencyTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun track(s: String, n: Int) = s.repeat(n)
    private fun thumbs(id: String) = (0 until 6).joinToString(",") {
        """{"url":"https://i.ytimg.com/vi/$id/hq$it.jpg?sqp=-oaymwEcCNACELwBSFXyq4qpAw4IARUAAIhCGAFwAcABBg==&rs=AOn4CLD${it}x","width":${168 + it * 40},"height":${94 + it * 20}}"""
    }
    private fun menu(): String = (0 until 4).joinToString(",") {
        """{"menuServiceItemRenderer":{"text":{"runs":[{"text":"Action $it"}]},"serviceEndpoint":{"clickTrackingParams":"${track("CCQA", 25)}"}}}"""
    }
    private fun vid(i: Int, title: String): String {
        val id = "vid%08d".format(i)
        return """{"richItemRenderer":{"content":{"videoRenderer":{"videoId":"$id","thumbnail":{"thumbnails":[${thumbs(id)}]},""" +
            """"title":{"runs":[{"text":"$title"}],"accessibility":{"accessibilityData":{"label":"$title by Channel $i 12 minutes 1,234,567 views 3 days ago"}}},""" +
            """"longBylineText":{"runs":[{"text":"Channel $i","navigationEndpoint":{"clickTrackingParams":"${track("CAEQ", 30)}","browseEndpoint":{"browseId":"UC$i","canonicalBaseUrl":"/@chan$i"}}}]},""" +
            """"ownerText":{"runs":[{"text":"Channel $i"}]},"publishedTimeText":{"simpleText":"3 days ago"},"lengthText":{"simpleText":"12:34"},""" +
            """"viewCountText":{"simpleText":"1,234,567 views"},"navigationEndpoint":{"clickTrackingParams":"${track("CBIQ", 40)}","watchEndpoint":{"videoId":"$id"}},""" +
            """"menu":{"menuRenderer":{"items":[${menu()}]}}}}}}"""
    }

    /** [removeEvery]: 0 = nothing matches the keyword, otherwise every Nth card is a blocked one. */
    private fun body(cards: Int, removeEvery: Int): String {
        val items = (0 until cards).joinToString(",") { vid(it, if (removeEvery > 0 && it % removeEvery == 0) "skibidi toilet $it" else "calm piano $it") }
        return """{"responseContext":{"visitorData":"Cgt2aXNpdG9yZGF0YQ%3D%3D","serviceTrackingParams":[{"service":"GFEEDBACK","params":[{"key":"browse_id","value":"UCabc"}]}]},""" +
            """"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[$items],"targetId":"search-feed"}}]}"""
    }

    private fun sized(removeEvery: Int): String {
        var n = 70
        var b = body(n, removeEvery)
        while (b.length < 200_000) { n += 1; b = body(n, removeEvery) }
        return b
    }

    private fun pct(s: DoubleArray, p: Int): Double { s.sort(); return s[minOf(s.size - 1, (s.size * p) / 100)] }
    private fun fmt(s: DoubleArray) = "p50=%.2f p95=%.2f max=%.2f".format(pct(s, 50), pct(s, 95), s.max())

    /** The filter-off config has no keyword and no toggle that needs the JSON layer. */
    private fun setCfg(filterOff: Boolean) = FilterConfig.update(
        if (filterOff) Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = emptyList(), hideChannels = emptyList())
        else Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("skibidi"), hideChannels = emptyList())
    )

    /** [filterOff]: true measures the early return (no keyword, no toggle that needs the JSON layer). */
    private fun measure(b: String, filterOff: Boolean, samples: Int = 150): DoubleArray {
        setCfg(filterOff)
        repeat(40) { JsonFilter.process(b) }                       /* warm the JIT and the regex caches */
        val t = DoubleArray(samples)
        for (i in 0 until samples) { val a = System.nanoTime(); JsonFilter.process(b); t[i] = (System.nanoTime() - a) / 1e6 }
        return t
    }

    @Test fun twoHundredKbWithRemovals() {
        val b = sized(removeEvery = 5)
        setCfg(filterOff = false)
        assertTrue("body is not ~200 KB: ${b.length}", b.length in 195_000..215_000)
        val out = JsonFilter.process(b)
        assertFalse("blocked card survived", out.contains("skibidi"))
        assertTrue("survivors were lost", out.contains("calm piano"))

        val total = measure(b, filterOff = false)
        /* phase split on the same text, each phase in its own loop: fast parse alone, our serializer alone; the rest is the walk.
           platformParse is the old path's parse (JSONObject(text)) for comparison only. */
        val n = total.size
        repeat(20) { JsonFilter.parseFast(b); JsonFilter.serialize(JSONObject(b)) }
        val parse = DoubleArray(n)
        val platform = DoubleArray(n)
        val ser = DoubleArray(n)
        for (i in 0 until n) { val a = System.nanoTime(); JsonFilter.parseFast(b); parse[i] = (System.nanoTime() - a) / 1e6 }
        for (i in 0 until n) { val a = System.nanoTime(); JSONObject(b); platform[i] = (System.nanoTime() - a) / 1e6 }
        val tree = JSONObject(b)
        for (i in 0 until n) { val a = System.nanoTime(); JsonFilter.serialize(tree); ser[i] = (System.nanoTime() - a) / 1e6 }
        val walk = DoubleArray(n) { total[it] - parse[it] - ser[it] }
        println("LATENCY removals bytes=${b.length} total[${fmt(total)}] parseFast[${fmt(parse)}] serialize[${fmt(ser)}] walk[${fmt(walk)}] platformParse[${fmt(platform)}]")
        assertTrue("p95 %.2f ms over the ceiling".format(pct(total, 95)), pct(total, 95) < com.ytfocus.app.Slow.ms(40))
    }

    @Test fun twoHundredKbNothingToRemove() {
        val b = sized(removeEvery = 0)
        setCfg(filterOff = false)
        assertSame("nothing removed must hand back the same text", b, JsonFilter.process(b))
        val total = measure(b, filterOff = false)
        println("LATENCY nothing-to-remove bytes=${b.length} total[${fmt(total)}]")
        assertTrue("p95 %.2f ms over the ceiling".format(pct(total, 95)), pct(total, 95) < com.ytfocus.app.Slow.ms(40))
    }


    /** The compact writer must produce exactly the bytes JSONObject.toString() produces (output format is pinned). */
    @Test fun compactWriterIsByteIdenticalToPlatformToString() {
        val bodies = ArrayList<String>()
        java.io.File("../tests/fixtures/json-corpus").listFiles()?.sortedBy { it.name }?.forEach { f ->
            if (f.name.endsWith(".json.gz")) runCatching {
                bodies.add(java.util.zip.GZIPInputStream(f.inputStream()).readBytes().toString(Charsets.UTF_8))
            }
        }
        bodies.add(sized(5)); bodies.add(sized(0))
        var checked = 0
        for (b in bodies) {
            val tree = try { JSONObject(b) } catch (e: Throwable) { continue }
            assertEquals("serialize() differs on a ${b.length}-byte body", tree.toString(), JsonFilter.serialize(tree))
            checked++
        }
        assertTrue("no fixture was compared", checked >= 10)
        /* strings and numbers that take the escaping path: quotes, backslash, slash, controls, BOM, emoji, lone surrogate,
            , long numbers, doubles that print without a fraction, nested empty containers */
        val tricky = JSONObject()
        tricky.put("q", "a\"b\\c/d\u0001\u001f\u2028\u2029\u00a0 é 😀 \ud83d")
        tricky.put("empty", JSONObject()); tricky.put("arr", JSONArray().put(JSONObject()).put(JSONArray()))
        tricky.put("i", 1); tricky.put("l", 1234567890123L); tricky.put("d", 1.5); tricky.put("d0", 2.0)
        tricky.put("neg", -0.0); tricky.put("big", 1e300)
        tricky.put("t", true); tricky.put("n", JSONObject.NULL)
        assertEquals(tricky.toString(), JsonFilter.serialize(tricky))
        /* and inside a real filter run: a blocked card is cut, the rest must come back in the platform's exact bytes */
        setCfg(filterOff = false)
        val b = sized(5)
        val expected = JSONObject(b).also { root ->
            val arr = root.getJSONArray("onResponseReceivedActions").getJSONObject(0)
                .getJSONObject("appendContinuationItemsAction").getJSONArray("continuationItems")
            for (i in arr.length() - 1 downTo 0) {
                val t = arr.getJSONObject(i).getJSONObject("richItemRenderer").getJSONObject("content").getJSONObject("videoRenderer")
                    .getJSONObject("title").getJSONArray("runs").getJSONObject(0).getString("text")
                if (t.startsWith("skibidi")) arr.remove(i)
            }
        }.toString()
        assertEquals("filter output is not the platform's bytes", expected, JsonFilter.process(b))
    }


    /** The fast parser must build the same tree the platform parser builds (same key order, same number types, same
     *  string unescaping), or serialize() output would move. Anything it rejects falls back to the platform parser. */
    @Test fun fastParserBuildsTheSameTreeAsThePlatform() {
        val bodies = ArrayList<String>()
        java.io.File("../tests/fixtures/json-corpus").listFiles()?.sortedBy { it.name }?.forEach { f ->
            if (f.name.endsWith(".json.gz")) runCatching {
                bodies.add(java.util.zip.GZIPInputStream(f.inputStream()).readBytes().toString(Charsets.UTF_8))
            }
        }
        bodies.add(sized(5)); bodies.add(sized(0))
        bodies.add("""{"a":1.0,"b":1e5,"c":-0.0,"d":12345678901234567890,"e":1.234567890123456789,"f":1e-7,"g":2147483648,"h":-2147483649,"i":0,"j":-0}""")
        bodies.add("""{"s":"\u00e9\ud83d\ude00 a\/b \"q\" \\ \t\n\b\f\r","n":null,"t":true,"f":false,"e":[],"o":{}}""")
        bodies.add("""{"k":"\u0000\u001f\u2028\u2029","dup":1,"dup":2,"":""}""")
        bodies.add("{\"a\":" + "{\"a\":".repeat(150) + "1" + "}".repeat(150) + "}")
        var compared = 0
        for (b in bodies) {
            val platform = try { JSONObject(b) } catch (e: Throwable) { continue }
            val fast = try { JsonFilter.parseFast(b) } catch (e: Throwable) { null }
            assertNotNull("the fast parser rejected a body the platform parser accepted (${b.length} bytes)", fast)
            assertEquals("fast parse built a different tree on a ${b.length}-byte body", platform.toString(), (fast as JSONObject).toString())
            compared++
        }
        assertTrue("nothing was compared", compared >= 10)
        /* strict-only: these are lenient forms the platform accepts, so the fast parser must refuse them and the caller
           must fall back. Refusing is the contract; accepting them would change what the filter sees. */
        for (lenient in listOf("""{'a':1}""", """{a:1}""", """{"a":1,}""", """[1,2,]""", """{"a":01}""", """{"a":+1}""")) {
            val rejected = try { JsonFilter.parseFast(lenient); false } catch (e: Throwable) { true }
            assertTrue("fast parser accepted a lenient form the platform parser handles: $lenient", rejected)
            assertNotNull("fallback broke on $lenient", JsonFilter.process(lenient))
        }
    }

    @Test fun twoHundredKbFilterOff() {
        val b = sized(removeEvery = 5)
        setCfg(filterOff = true)
        val total = measure(b, filterOff = true)
        println("LATENCY filter-off bytes=${b.length} total[${fmt(total)}]")
        assertTrue("the filter-off path must not touch the body: p95 %.3f ms".format(pct(total, 95)), pct(total, 95) < com.ytfocus.app.Slow.ms(5))
    }
}
