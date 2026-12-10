package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Time of JsonFilter.process on a youtubei browse continuation of realistic size (50 items, size printed by the test). It sits on the buffered
   /youtubei path of Http1 (nothing is written to the app until it returns), so every ms here is a ms of XHR gap.
   JVM org.json is not Android's: this pins a ceiling and prints the numbers, the rig (TTFB inject-fullBody) is the truth.
   RED first: the ceilings are a hypothesis (30 ms with a removal, 15 ms with none) until the first run reports real numbers. */
class JsonFilterPerfTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg(kw: List<String>) = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = kw, hideChannels = emptyList())

    private fun thumbs(id: String) = (0 until 6).joinToString(",") {
        """{"url":"https://i.ytimg.com/vi/$id/hq$it.jpg?sqp=-oaymwEcCNACELwBSFXyq4qpAw4IARUAAIhCGAFwAcABBg==&rs=AOn4CLD${it}x","width":${168 + it * 40},"height":${94 + it * 20}}"""
    }
    private fun track(s: String, n: Int) = s.repeat(n)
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
    private fun body(removeEvery: Int): String {
        val items = (0 until 50).joinToString(",") { vid(it, if (removeEvery > 0 && it % removeEvery == 0) "skibidi toilet $it" else "calm piano $it") }
        return """{"responseContext":{},"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[$items]}}]}"""
    }
    private fun p50(f: () -> Unit): Double {
        repeat(30) { f() }                                   /* warm the JIT */
        val t = DoubleArray(60) { val a = System.nanoTime(); f(); (System.nanoTime() - a) / 1e6 }
        t.sort(); return t[t.size / 2]
    }

    @Test fun processWithRemovalsStaysUnderCeiling() {
        FilterConfig.update(cfg(listOf("skibidi")))
        val b = body(removeEvery = 5)
        assertTrue("body too small for the scenario: ${b.length}", b.length > 100_000)
        val out = JsonFilter.process(b)
        assertFalse(out.contains("skibidi")); assertTrue(out.contains("calm piano"))
        val ms = p50 { JsonFilter.process(b) }
        println("PERF process+removals bytes=${b.length} p50=%.1fms".format(ms))
        assertTrue("p50 %.1f ms over 30 ms ceiling".format(ms), ms < com.ytfocus.app.Slow.sec(30.0))
    }

    @Test fun processWithNothingToRemoveStaysUnderCeiling() {
        FilterConfig.update(cfg(listOf("skibidi")))
        val b = body(removeEvery = 0)
        assertSame("nothing removed must hand back the same text", b, JsonFilter.process(b))
        val ms = p50 { JsonFilter.process(b) }
        println("PERF process-nothing bytes=${b.length} p50=%.1fms".format(ms))
        assertTrue("p50 %.1f ms over 15 ms ceiling".format(ms), ms < com.ytfocus.app.Slow.sec(15.0))
    }

    /* lane json-perf-realbody: a real answer (tests/fixtures/json-corpus/api-desk-next-cont1.json.gz, ~250 KB, 20 lockupViewModel cards, visitorData scrubbed).
       Same ceilings as above, deliberately unchanged: NOT COMPILED, NOT RUN, the numbers are unknown until the first run. */
    private val real: String by lazy {
        java.util.zip.GZIPInputStream(java.io.File("../tests/fixtures/json-corpus/api-desk-next-cont1.json.gz").inputStream()).readBytes().toString(Charsets.UTF_8)
    }
    private fun lockups(t: String) = Regex("\"lockupViewModel\":").findAll(t).count()
    private fun realCfg(hide: List<String>, show: List<String>) =
        Config(hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false, keywords = hide, showKeywords = show, hideChannels = emptyList())

    @Test fun realBodyHideKeywordStaysUnderCeiling() {
        FilterConfig.update(realCfg(listOf("compilation"), emptyList()))
        val b = real
        val before = lockups(b); assertTrue("fixture changed: $before lockups", before == 20)
        val out = JsonFilter.process(b)
        val after = lockups(out); assertTrue("hide keyword must remove some cards: $before -> $after", after in 1 until before)
        val ms = p50 { JsonFilter.process(b) }
        println("PERF real-hide bytes=${b.length} lockups $before->$after p50=%.1fms".format(ms))
        assertTrue("p50 %.1f ms over 30 ms ceiling".format(ms), ms < com.ytfocus.app.Slow.sec(30.0))
    }

    @Test fun realBodyShowOnlyKeywordStaysUnderCeiling() {
        FilterConfig.update(realCfg(emptyList(), listOf("animated")))
        val b = real
        val before = lockups(b)
        val out = JsonFilter.process(b)
        val after = lockups(out); assertTrue("show-only keyword must keep a part: $before -> $after", after in 1 until before)
        val ms = p50 { JsonFilter.process(b) }
        println("PERF real-show-only bytes=${b.length} lockups $before->$after p50=%.1fms".format(ms))
        assertTrue("p50 %.1f ms over 30 ms ceiling".format(ms), ms < com.ytfocus.app.Slow.sec(30.0))
    }

    @Test fun realBodyNothingToRemoveStaysUnderCeiling() {
        FilterConfig.update(realCfg(listOf("zzqqxx"), emptyList()))
        val b = real
        assertSame("nothing removed must hand back the same text", b, JsonFilter.process(b))
        val ms = p50 { JsonFilter.process(b) }
        println("PERF real-nothing bytes=${b.length} p50=%.1fms".format(ms))
        assertTrue("p50 %.1f ms over 15 ms ceiling".format(ms), ms < com.ytfocus.app.Slow.sec(15.0))
    }
}
