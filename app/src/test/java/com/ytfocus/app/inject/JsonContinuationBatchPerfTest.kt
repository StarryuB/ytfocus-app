package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/* Added time of JsonFilter.process per youtubei browse continuation batch while the user scrolls: 20 batches of 20 cards (every 5th title matches "skibidi"),
   with 200 and with 2000 keyword lines. The /youtubei path is buffered by Http1 (nothing is written to the app until process returns), so each ms here is a ms of XHR gap per batch.
   NOT COMPILED, NOT RUN: written without a JVM. The numbers are unknown until the coordinator runs it; the test has no timing assertion on purpose (it prints PERF lines),
   only checks that every matching card was removed and no other card was.
   JVM org.json is not Android's, and the host CPU is not a phone: the rig (TTFB inject-fullBody) is the truth.
   Run (coordinator only, JVM tests only, no assemble, no sign):
     flock /tmp/ytf-build.lock ./gradlew testDebugUnitTest --tests "com.ytfocus.app.inject.JsonContinuationBatchPerfTest" -i
   then read the lines starting with "PERF batches": kw=, first-batch ms (includes any compile of the keyword list on first use), p50/p95/max ms per batch over 20 batches x 10 rounds, bytes per batch. */
class JsonContinuationBatchPerfTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg(kw: List<String>) = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = kw, hideChannels = emptyList())

    /* keyword lines like the real box: plain, =exact, ^starts, with an exclusion, accented; the first one is the only one that matches the test titles */
    private fun lines(n: Int): List<String> = List(n) { i ->
        when {
            i == 0 -> "skibidi"
            i % 4 == 1 -> "kw${i}x${i * 7919 % 1000} term"
            i % 4 == 2 -> "=kw${i}x${i * 7919 % 1000}"
            i % 4 == 3 -> "hoạt hình $i !excl$i"
            else -> "kw${i}x${i * 7919 % 1000} long phrase with several words $i"
        }
    }
    private fun thumbs(id: String) = (0 until 6).joinToString(",") {
        """{"url":"https://i.ytimg.com/vi/$id/hq$it.jpg?sqp=-oaymwEcCNACELwBSFXyq4qpAw4IARUAAIhCGAFwAcABBg==&rs=AOn4CLD${it}x","width":${168 + it * 40},"height":${94 + it * 20}}"""
    }
    private fun menu(): String = (0 until 4).joinToString(",") {
        """{"menuServiceItemRenderer":{"text":{"runs":[{"text":"Action $it"}]},"serviceEndpoint":{"clickTrackingParams":"${"CCQA".repeat(25)}"}}}"""
    }
    private fun vid(i: Int, title: String): String {
        val id = "vid%08d".format(i)
        return """{"richItemRenderer":{"content":{"videoRenderer":{"videoId":"$id","thumbnail":{"thumbnails":[${thumbs(id)}]},""" +
            """"title":{"runs":[{"text":"$title"}],"accessibility":{"accessibilityData":{"label":"$title by Channel $i 12 minutes 1,234,567 views 3 days ago"}}},""" +
            """"longBylineText":{"runs":[{"text":"Channel $i","navigationEndpoint":{"clickTrackingParams":"${"CAEQ".repeat(30)}","browseEndpoint":{"browseId":"UC$i","canonicalBaseUrl":"/@chan$i"}}}]},""" +
            """"ownerText":{"runs":[{"text":"Channel $i"}]},"publishedTimeText":{"simpleText":"3 days ago"},"lengthText":{"simpleText":"12:34"},""" +
            """"viewCountText":{"simpleText":"1,234,567 views"},"navigationEndpoint":{"clickTrackingParams":"${"CBIQ".repeat(40)}","watchEndpoint":{"videoId":"$id"}},""" +
            """"menu":{"menuRenderer":{"items":[${menu()}]}}}}}}"""
    }
    /* batch b = 20 cards numbered b*20 .. b*20+19; every 5th matches */
    private fun batch(b: Int): String {
        val items = (0 until 20).joinToString(",") { k -> val i = b * 20 + k; vid(i, if (k % 5 == 0) "skibidi toilet $i" else "calm piano $i") }
        return """{"responseContext":{},"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[$items]}}]}"""
    }
    private fun cards(t: String) = Regex("\"videoRenderer\":").findAll(t).count()
    private fun pct(a: DoubleArray, p: Double): Double { val s = a.sortedArray(); return s[minOf(s.size - 1, (p * s.size).toInt())] }

    private fun measure(nKw: Int) {
        FilterConfig.update(cfg(lines(nKw)))
        val bodies = List(20) { batch(it) }
        /* correctness first: 4 of 20 cards removed per batch, the others stay */
        val t0 = System.nanoTime()
        val first = JsonFilter.process(bodies[0])
        val firstMs = (System.nanoTime() - t0) / 1e6
        assertEquals("a batch has 20 cards", 20, cards(bodies[0]))
        assertEquals("4 matching cards removed, 16 stay", 16, cards(first))
        assertFalse(first.contains("skibidi")); assertTrue(first.contains("calm piano"))
        repeat(3) { r -> for (b in bodies) JsonFilter.process(b) }   /* warm the JIT on the same shapes */
        val times = ArrayList<Double>()
        repeat(10) { for (b in bodies) { val a = System.nanoTime(); JsonFilter.process(b); times.add((System.nanoTime() - a) / 1e6) } }
        val arr = times.toDoubleArray()
        println("PERF batches kw=%d first-batch=%.1fms p50=%.1fms p95=%.1fms max=%.1fms bytes/batch=%d".format(nKw, firstMs, pct(arr, 0.5), pct(arr, 0.95), arr.maxOrNull()!!, bodies[0].length))
    }

    @Test fun batches200Keywords() = measure(200)
    @Test fun batches2000Keywords() = measure(2000)
}
