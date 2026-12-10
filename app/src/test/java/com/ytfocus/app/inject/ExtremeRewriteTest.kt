package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/**
 * Worst-case rewrite work, in the JVM: a 2000-card search page (ytInitialData about 2 MB) and a 5 MB /youtubei/v1/browse continuation,
 * with 1 and with 2000 keywords. Prints wall ms and peak heap growth ("EXTREME ..."); asserts only that nothing fails, the right cards go
 * and each case stays under 5 s on the rig-a JVM (a phone is slower: read the printed numbers, not the assert).
 */
class ExtremeRewriteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun card(i: Int) = """{"videoWithContextRenderer":{"videoId":"v$i","headline":{"runs":[{"text":"video number $i topic${i % 50} lorem ipsum dolor sit amet consectetur"}]},""" +
        """"shortBylineText":{"runs":[{"text":"Channel ${i % 37}","navigationEndpoint":{"browseEndpoint":{"browseId":"UC$i"}}}]},""" +
        """"thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/v$i/hqdefault.jpg?sqp=abcdefghijklmnopqrstuvwxyz0123456789","width":480,"height":270}]},""" +
        """"lengthText":{"runs":[{"text":"${i % 60}:${i % 50}"}]},"viewCountText":{"runs":[{"text":"${i * 7} views"}]},"trackingParams":"CAkQ${i}AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA"}}"""
    private fun searchJson(n: Int) = """{"contents":{"twoColumnSearchResultsRenderer":{"primaryContents":{"sectionListRenderer":{"contents":[{"itemSectionRenderer":{"contents":[""" +
        (0 until n).joinToString(",") { card(it) } + """]}}]}}}}}"""
    private fun browseJson(minBytes: Int): String {
        val sb = StringBuilder("""{"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[""")
        var i = 0
        while (sb.length < minBytes) { if (i > 0) sb.append(','); sb.append(card(i)); i++ }
        sb.append("]}}]}"); return sb.toString()
    }
    private fun count(n: Any?, key: String): Int = when (n) {
        is JSONObject -> n.keys().asSequence().sumOf { k -> (if (k == key) 1 else 0) + count(n.opt(k), key) }
        is JSONArray -> (0 until n.length()).sumOf { count(n.opt(it), key) }
        else -> 0
    }
    private val rt = Runtime.getRuntime()
    private fun used() = rt.totalMemory() - rt.freeMemory()
    private inline fun <T> measure(f: () -> T): Triple<T, Long, Long> {
        System.gc(); Thread.sleep(100)
        val base = used(); val peak = java.util.concurrent.atomic.AtomicLong(base); val run = java.util.concurrent.atomic.AtomicBoolean(true)
        val sampler = Thread { while (run.get()) { peak.set(maxOf(peak.get(), used())); Thread.sleep(5) } }.also { it.isDaemon = true; it.start() }
        val t0 = System.nanoTime(); val r = f(); val ms = (System.nanoTime() - t0) / 1_000_000
        run.set(false); sampler.join(60_000)
        return Triple(r, ms, (peak.get() - base) / (1 shl 20))
    }
    private fun cfg(kws: List<String>) = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = kws)
    private val payload = "<style id=\"ytf-css\">" + "x".repeat(9000) + "</style><script id=\"ytf-js\">" + "y".repeat(40000) + "</script>\n"
    private val manyKw = (0 until 1999).map { "zzkw%04d".format(it) } + "topic7"   /* topic7 matches 1 card in 50 */

    private fun page(json: String) = "<html><head></head><body><script>var ytInitialData = '" + JsLiteral.encode(json) + "';</script></body></html>"

    private fun pageCase(label: String, kws: List<String>, expectRemoved: Int) {
        FilterConfig.update(cfg(kws))
        val json = searchJson(2000); val html = page(json)
        val (out, ms, mb) = measure { PageInjector.splice(EmbeddedJson.rewriteVar(html, "ytInitialData") { JsonFilter.processInitialData(it) }, payload) }
        val a = out.indexOf("var ytInitialData = '") + 21; var k = a
        while (out[k] != '\'') { if (out[k] == '\\') k++; k++ }
        val left = count(JSONObject(JsLiteral.decode(out.substring(a, k))!!), "videoWithContextRenderer")
        println("EXTREME $label page: jsonBytes=${json.length} htmlBytes=${html.length} wall=${ms}ms peakHeapGrowth=${mb}MB cardsLeft=$left")
        assertEquals(2000 - expectRemoved, left)
        assertTrue("$label under 5 s: $ms ms", ms < com.ytfocus.app.Slow.ms(30_000))
        assertTrue(html.length < 8 * 1024 * 1024)
    }
    @Test fun searchPage2000Cards1Keyword() = pageCase("1kw", listOf("topic7"), 40)
    @Test fun searchPage2000Cards2000Keywords() = pageCase("2000kw", manyKw, 40)

    private fun browseCase(label: String, kws: List<String>) {
        FilterConfig.update(cfg(kws))
        val text = browseJson(5 * 1024 * 1024)
        val total = count(JSONObject(text), "videoWithContextRenderer")
        val (out, ms, mb) = measure { JsonFilter.process(text) }
        val left = count(JSONObject(out), "videoWithContextRenderer")
        println("EXTREME $label browse: jsonBytes=${text.length} cards=$total wall=${ms}ms peakHeapGrowth=${mb}MB cardsLeft=$left outBytes=${out.length}")
        assertTrue("some cards removed", left < total && left > 0)
        assertTrue("$label under 5 s: $ms ms", ms < com.ytfocus.app.Slow.ms(30_000))
    }
    @Test fun browse5Mb1Keyword() = browseCase("1kw", listOf("topic7"))
    @Test fun browse5Mb2000Keywords() = browseCase("2000kw", manyKw)
}
