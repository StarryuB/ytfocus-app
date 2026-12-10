package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.text.Normalizer
import java.util.Locale
import java.util.zip.GZIPInputStream

/**
 * lane/rewrite-corpus. About 30 representative documents (m.youtube.com home, search, watch, shorts, channel, subscriptions, playlist, consent, 429, near-cap,
 * the real 517 KB search page) and 8 youtubei JSON answers, built in the test from the repo's own fixtures (real-search-m.html.gz, real-titles.json: 141 real
 * public cards) wrapped in the renderer shapes JsonFilter reads. The rewrite pipeline is the relay's: PageInjector.filterEmbeddedCounted, then splice.
 * Invariants, per document: (1) still valid: the embedded value parses back, tag counts (<script, </script>, </head>, </body>, </html>) are unchanged and the
 * payload is inserted once; (2) nothing unrelated changes: bytes before and after the ytInitialData assignment are identical, sibling keys of the cards
 * (responseContext, continuations) are equal as JSON; (3) the filter is right: every card the keyword does not match survives, at least one that matches
 * is gone; (4) bounded time. Not duplicated: DocRewriteRealTest (one real doc), HtmlPropTest (splice fuzz), JsonByteIdentityRedTest (no-hit identity);
 * new is the page-type corpus with all four invariants at once. SYNTHETIC wrappers over real titles. NOT COMPILED, NOT RUN.
 */
class RewriteCorpusTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private val cards: List<Pair<String, String>> = run {
        val t = javaClass.getResourceAsStream("/real-titles.json")!!.readBytes().toString(Charsets.UTF_8)
        val a = JSONObject(t).getJSONArray("cards")
        (0 until a.length()).map { a.getJSONObject(it).let { o -> o.getString("title") to o.getString("channel") } }
    }
    private val KW = "kotlin"
    private fun fold(s: String) = Normalizer.normalize(Normalizer.normalize(s, Normalizer.Form.NFC).lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace('đ', 'd')
    private fun matches(c: Pair<String, String>) = fold(c.first).contains(KW) || fold(c.second).contains(KW)
    private val realDoc: String by lazy { GZIPInputStream(javaClass.getResourceAsStream("/real-search-m.html.gz")!!).readBytes().toString(Charsets.UTF_8) }
    private val PAYLOAD = "<style id=\"ytf-css\">/*P*/</style><script id=\"ytf-js\">/*P*/</script>\n"
    private fun cfg() = FilterConfig.update(Config(keywords = listOf(KW), hideShorts = false, hideMixes = false, hidePlaylist = false))

    // ---------- card and document builders
    private enum class R(val key: String, val titleKey: String) {
        VIDEO("videoRenderer", "title"), COMPACT("compactVideoRenderer", "title"), CONTEXT("videoWithContextRenderer", "headline"),
        GRID("gridVideoRenderer", "title"), PLAYLIST_VIDEO("playlistVideoRenderer", "title")
    }
    private fun card(r: R, i: Int, c: Pair<String, String>) =
        """{"${r.key}":{"videoId":"id$i","${r.titleKey}":{"runs":[{"text":${JSONObject.quote(c.first)}}]},"shortBylineText":{"runs":[{"text":${JSONObject.quote(c.second)}}]},"thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/id$i/hq.jpg","width":168}]}}}"""
    private fun pick(n: Int, from: Int = 0, repeat: Int = 1): List<Pair<String, String>> = (0 until n * repeat).map { cards[(from + it) % cards.size] }
    private val RESPONSE_CONTEXT = """"responseContext":{"serviceTrackingParams":[{"service":"CSI","params":[{"key":"c","value":"MWEB"}]}],"visitorData":"abc%3D%3D"}"""
    private val CONT = """{"continuationItemRenderer":{"trigger":"CONTINUATION_TRIGGER_ON_ITEM_SHOWN","continuationEndpoint":{"continuationCommand":{"token":"EpQBEgNrb3Q%3D","request":"CONTINUATION_REQUEST_TYPE_BROWSE"}}}}"""
    private fun section(items: List<String>) = """{"itemSectionRenderer":{"contents":[${items.joinToString(",")}]}}"""
    /** Data tree of a page: sectionListRenderer with [sections] item sections of the cards, a continuation, and the unrelated responseContext. */
    private fun dataJson(r: R, list: List<Pair<String, String>>, sections: Int = 2): String {
        val items = list.mapIndexed { i, c -> card(r, i, c) }
        val per = maxOf(1, (items.size + sections - 1) / sections)
        val secs = items.chunked(per).map { section(it) } + CONT
        return """{$RESPONSE_CONTEXT,"contents":{"singleColumnBrowseResultsRenderer":{"tabs":[{"tabRenderer":{"content":{"sectionListRenderer":{"contents":[${secs.joinToString(",")}]}}}}]}},"topbar":{"x":"keep"}}"""
    }

    private enum class Form { STRING, OBJECT, WINDOW }
    private val BEGIN = "/*BEGIN*/"; private val END = "/*END*/"
    private fun assign(json: String, f: Form) = BEGIN + when (f) {
        Form.STRING -> "var ytInitialData = '" + JsLiteral.encode(json) + "';"
        Form.OBJECT -> "var ytInitialData = $json;"
        Form.WINDOW -> "window[\"ytInitialData\"] = $json;"
    } + END
    private fun page(json: String?, f: Form, upper: Boolean = false, doctype: Boolean = true, player: Boolean = false, extraBody: String = ""): String {
        val sb = StringBuilder()
        if (doctype) sb.append("<!doctype html>")
        sb.append("<html lang=\"en\"><head><meta charset=\"utf-8\"><title>t</title>")
        sb.append("<script nonce=\"n\">var guard = \"</head>\"; var c = '<!--';</script><link rel=\"icon\" href=\"/i.ico\">")
        sb.append(if (upper) "</HEAD>" else "</head>")
        sb.append("<body><div id=\"app\">loading</div>")
        sb.append("<script>window.ytcfg = {\"a\":1,\"b\":\"</scr\"+\"ipt>\"};</script>")
        if (json != null) sb.append("<script nonce=\"n\">").append(assign(json, f)).append("</script>")
        if (player) sb.append("<script>var ytInitialPlayerResponse = {\"videoDetails\":{\"title\":\"x\"},\"streamingData\":{}};</script>")
        sb.append(extraBody).append("<script>var tail = 1;</script></body></html>")
        return sb.toString()
    }
    /** Deep JSON equality (key order free); org.json's own similar() is not in every org.json build. */
    private fun same(a: Any?, b: Any?): Boolean = when {
        a is JSONObject && b is JSONObject -> a.length() == b.length() && a.keys().asSequence().all { b.has(it) && same(a.opt(it), b.opt(it)) }
        a is JSONArray && b is JSONArray -> a.length() == b.length() && (0 until a.length()).all { same(a.opt(it), b.opt(it)) }
        else -> a.toString() == b.toString()
    }
    private fun count(s: String, n: String): Int { var c = 0; var i = s.indexOf(n); while (i >= 0) { c++; i = s.indexOf(n, i + 1) }; return c }

    // ---------- the pipeline and the checks
    private class Case(val name: String, val html: String, val hasData: Boolean, val total: Int, val hits: Int)
    private fun docCase(name: String, r: R, list: List<Pair<String, String>>, f: Form, upper: Boolean = false, doctype: Boolean = true, player: Boolean = false, sections: Int = 2): Case {
        val json = dataJson(r, list, sections)
        return Case(name, page(json, f, upper, doctype, player), true, list.size, list.count { matches(it) })
    }
    private fun titlesOf(n: Any?, out: MutableList<Pair<String, String>>) {
        when (n) {
            is JSONObject -> {
                for (r in R.values()) n.optJSONObject(r.key)?.let { o ->
                    val t = o.optJSONObject(r.titleKey)?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                    val ch = o.optJSONObject("shortBylineText")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text").orEmpty()
                    out.add(t to ch)
                }
                for (k in n.keys()) titlesOf(n.opt(k), out)
            }
            is JSONArray -> for (i in 0 until n.length()) titlesOf(n.opt(i), out)
        }
    }
    private fun countKey(n: Any?, key: String): Int = when (n) {
        is JSONObject -> n.keys().asSequence().sumOf { k -> (if (k == key) 1 else 0) + countKey(n.opt(k), key) }
        is JSONArray -> (0 until n.length()).sumOf { countKey(n.opt(it), key) }
        else -> 0
    }
    private fun survivorsOk(label: String, before: List<Pair<String, String>>, after: List<Pair<String, String>>) {
        val keep = before.filter { !matches(it) }
        val left = after.toMutableList()
        for (k in keep) assertTrue("$label: a card the keyword does not match was removed: ${k.first.take(60)}", left.remove(k))
        assertTrue("$label: every card that is left is one the keyword does not match, or was kept as an exempt/odd case: left=${after.size} keep=${keep.size}", after.size <= before.size)
        assertEquals("$label: no card the keyword matches may survive", emptyList<Pair<String, String>>(), after.filter { matches(it) })
        if (before.any { matches(it) }) assertTrue("$label: at least one matching card must be gone (${before.size} -> ${after.size})", after.size < before.size)
    }
    private fun spanOf(h: String): Pair<Int, Int> { val a = h.indexOf(BEGIN); val b = h.indexOf(END); assertTrue("markers in output", a >= 0 && b > a); return a to b + END.length }
    private fun valueOf(span: String, f: Form): JSONObject = when (f) {
        Form.STRING -> { val s = span.indexOf("'") + 1; val e = span.lastIndexOf("'"); val lit = span.substring(s, e)
            assertFalse("script-safe literal", lit.contains('<') || lit.contains('\n') || lit.contains('\r') || lit.contains('\u2028') || lit.contains('\u2029') || lit.contains('\''))
            assertTrue("ascii literal", lit.all { it.code < 0x80 }); JSONObject(JsLiteral.decode(lit)!!) }
        Form.OBJECT -> JSONObject(span.substring(span.indexOf('{'), span.lastIndexOf('}') + 1))
        Form.WINDOW -> JSONObject(span.substring(span.indexOf('{'), span.lastIndexOf('}') + 1))
    }
    private fun formOf(html: String) = if (html.contains("var ytInitialData = '")) Form.STRING else if (html.contains("window[\"ytInitialData\"]")) Form.WINDOW else Form.OBJECT

    private fun verify(c: Case) {
        cfg(); JsonFilter.resetEmptyStreak()
        var skipped = 0
        val t0 = System.nanoTime()
        val out = PageInjector.splice(PageInjector.filterEmbeddedCounted(c.html, false) { skipped++ }, PAYLOAD)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("${c.name}: bounded time, took $ms ms", ms < com.ytfocus.app.Slow.ms(20_000))
        assertEquals("${c.name}: payload inserted once (two markers in the payload)", 2, count(out, "/*P*/"))
        val bare = out.replace(PAYLOAD, "")   /* the payload itself carries one <script> element: compare without it */
        for (tag in listOf("<script", "</script>", "</head>", "</HEAD>", "</body>", "</html>", "<!doctype html>"))
            assertEquals("${c.name}: count of $tag", count(c.html, tag), count(bare, tag))
        if (!c.hasData) { assertEquals("${c.name}: no ytInitialData, the page is untouched but for the payload", PageInjector.splice(c.html, PAYLOAD), out); assertEquals(0, skipped); return }
        assertEquals("${c.name}: filtered, not skipped", 0, skipped)
        val (a0, b0) = spanOf(c.html)
        // the payload sits before </head>, which is before the assignment: strip it to compare the bytes before the assignment
        val outNoPayload = out.replace(PAYLOAD, "")
        val (a1, b1) = spanOf(outNoPayload)
        assertEquals("${c.name}: bytes before the ytInitialData assignment identical", c.html.substring(0, a0), outNoPayload.substring(0, a1))
        assertEquals("${c.name}: bytes after the assignment identical", c.html.substring(b0), outNoPayload.substring(b1))
        val f = formOf(c.html)
        val before = valueOf(c.html.substring(a0, b0), f); val after = valueOf(outNoPayload.substring(a1, b1), f)
        val tb = ArrayList<Pair<String, String>>(); titlesOf(before, tb); val ta = ArrayList<Pair<String, String>>(); titlesOf(after, ta)
        assertEquals("${c.name}: fixture card count", c.total, tb.size)
        survivorsOk(c.name, tb, ta)
        assertTrue("${c.name}: responseContext equal", same(before.getJSONObject("responseContext"), after.getJSONObject("responseContext")))
        assertTrue("${c.name}: topbar equal", same(before.getJSONObject("topbar"), after.getJSONObject("topbar")))
        assertEquals("${c.name}: continuation kept", countKey(before, "continuationItemRenderer"), countKey(after, "continuationItemRenderer"))
    }

    // ---------- the page corpus
    private val kotlinCards = cards.filter { matches(it) }
    private val other = cards.filter { !matches(it) }
    private fun mixed(n: Int, from: Int = 0) = (0 until n).map { if (it % 3 == 0 && kotlinCards.isNotEmpty()) kotlinCards[(from + it) % kotlinCards.size] else other[(from + it) % other.size] }

    @Test fun fixtureHasMatchingAndNonMatchingCards() { assertTrue(kotlinCards.size >= 3); assertTrue(other.size >= 20) }

    @Test fun homePages() {
        for (f in Form.values()) verify(docCase("home $f", R.COMPACT, mixed(30), f))
        verify(docCase("home upper </HEAD> no doctype", R.COMPACT, mixed(30, 4), Form.STRING, upper = true, doctype = false))
    }
    @Test fun searchPages() {
        for (f in Form.values()) verify(docCase("search $f", R.CONTEXT, mixed(20, 1), f))
        verify(docCase("search with player response", R.CONTEXT, mixed(20, 2), Form.STRING, player = true))
    }
    @Test fun watchPages() {
        for (f in Form.values()) verify(docCase("watch $f", R.COMPACT, mixed(15, 2), f, player = true, sections = 1))
    }
    @Test fun shortsPages() {
        for (f in Form.values()) verify(docCase("shorts $f", R.VIDEO, mixed(12, 5), f, sections = 3))
    }
    @Test fun channelAndSubscriptionsPages() {
        for (f in Form.values()) { verify(docCase("channel $f", R.GRID, mixed(24, 3), f, sections = 1)); verify(docCase("subscriptions $f", R.GRID, mixed(40, 6), f, sections = 5)) }
    }
    @Test fun playlistPages() {
        for (f in Form.values()) verify(docCase("playlist $f", R.PLAYLIST_VIDEO, mixed(18, 7), f, sections = 1))
    }
    @Test fun pagesWithoutEmbeddedDataAreUntouched() {
        verify(Case("consent page", "<!doctype html><html><head><title>Before you continue</title></head><body><form action=\"https://consent.youtube.com/save\"><button>Accept all</button></form></body></html>", false, 0, 0))
        verify(Case("429 with head", "<html><head><title>Sorry...</title></head><body><h1>429 Too Many Requests</h1><p>kotlin</p></body></html>", false, 0, 0))
        verify(Case("429 without head", "<html><body><h1>429</h1></body></html>", false, 0, 0))
        verify(Case("a mere mention of ytInitialData", page(null, Form.STRING, extraBody = "<script>/* ytInitialData is set later */ var x = 'ytInitialData';</script>"), false, 0, 0))
    }
    @Test fun smallAndSingleCardPages() {
        verify(docCase("one matching card", R.CONTEXT, kotlinCards.take(1), Form.STRING))
        verify(docCase("one other card", R.CONTEXT, other.take(1), Form.STRING))
        verify(docCase("no cards", R.CONTEXT, emptyList(), Form.STRING))
    }
    @Test fun aPageWithNoMatchKeepsAllItsCards() {
        val c = docCase("no match", R.COMPACT, other.take(30), Form.STRING)
        cfg(); val out = PageInjector.filterEmbeddedCounted(c.html, false) { }
        val (a0, b0) = spanOf(c.html); val (a1, b1) = spanOf(out)
        val tb = ArrayList<Pair<String, String>>(); titlesOf(valueOf(c.html.substring(a0, b0), Form.STRING), tb)
        val ta = ArrayList<Pair<String, String>>(); titlesOf(valueOf(out.substring(a1, b1), Form.STRING), ta)
        assertEquals(tb, ta)
    }
    @Test fun theRealSearchDocument() {
        cfg(); JsonFilter.resetEmptyStreak()
        FilterConfig.update(Config(keywords = listOf("freecodecamp"), hideShorts = false, hideMixes = false, hidePlaylist = false))
        var skipped = 0; val t0 = System.nanoTime()
        val out = PageInjector.splice(PageInjector.filterEmbeddedCounted(realDoc, false) { skipped++ }, PAYLOAD)
        assertTrue("bounded time", (System.nanoTime() - t0) / 1_000_000 < com.ytfocus.app.Slow.ms(20_000))
        assertEquals(0, skipped); assertEquals(2, count(out, "/*P*/"))
        for (tag in listOf("<script", "</script>", "</head>", "</body>", "</html>")) assertEquals("count of $tag", count(realDoc, tag), count(out.replace(PAYLOAD, ""), tag))
        assertTrue(out.length < realDoc.length + PAYLOAD.length)
    }
    @Test fun nearTheHtmlCapStaysValidAndBounded() {
        /* about 4.6 MB of page: 141 real cards x 40 as one section list (the relay's rewrite cap for HTML is 6 MiB) */
        val c = docCase("near cap", R.CONTEXT, pick(141, 0, 40), Form.STRING, sections = 8)
        assertTrue("fixture size ${c.html.length}", c.html.length in 3_000_000..6_000_000)
        verify(c)
    }
    @Test fun noKeywordsLeavesEveryPageByteIdentical() {
        FilterConfig.update(Config(hideShorts = false, hideMixes = false, hidePlaylist = false, disableAutoplay = false))
        for (f in Form.values()) {
            val c = docCase("nokw $f", R.COMPACT, mixed(30), f)
            assertEquals(c.html, PageInjector.filterEmbeddedCounted(c.html, false) { fail("nothing to skip") })
        }
    }

    // ---------- youtubei JSON answers
    private fun jsonCase(name: String, json: String, total: Int) {
        cfg(); JsonFilter.resetEmptyStreak()
        val t0 = System.nanoTime(); val out = JsonFilter.process(json); val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("$name: bounded time, took $ms ms", ms < com.ytfocus.app.Slow.ms(20_000))
        val before = JSONObject(json); val after = JSONObject(out)
        val tb = ArrayList<Pair<String, String>>(); titlesOf(before, tb); val ta = ArrayList<Pair<String, String>>(); titlesOf(after, ta)
        assertEquals("$name: fixture count", total, tb.size)
        survivorsOk(name, tb, ta)
        assertTrue("$name: responseContext equal", same(before.getJSONObject("responseContext"), after.getJSONObject("responseContext")))
        assertEquals("$name: continuation kept", countKey(before, "continuationItemRenderer"), countKey(after, "continuationItemRenderer"))
    }
    @Test fun browseAndNextAndSearchAnswers() {
        jsonCase("browse", dataJson(R.COMPACT, mixed(25), 2), 25)
        jsonCase("search", dataJson(R.CONTEXT, mixed(20, 3), 1), 20)
        jsonCase("next related", """{$RESPONSE_CONTEXT,"contents":{"singleColumnWatchNextResults":{"results":{"results":{"contents":[${section(mixed(15, 1).mapIndexed { i, c -> card(R.COMPACT, i, c) }.plus(CONT))}]}}}}}""", 15)
        jsonCase("continuation append", """{$RESPONSE_CONTEXT,"onResponseReceivedActions":[{"appendContinuationItemsAction":{"continuationItems":[${(mixed(20, 2).mapIndexed { i, c -> card(R.GRID, i, c) } + CONT).joinToString(",")}]}}]}""", 20)
        jsonCase("grid answer", dataJson(R.GRID, mixed(30, 9), 3), 30)
        jsonCase("playlist answer", dataJson(R.PLAYLIST_VIDEO, mixed(18, 4), 1), 18)
    }
    @Test fun smallAndLargeJsonAnswers() {
        jsonCase("one card", dataJson(R.CONTEXT, kotlinCards.take(1).ifEmpty { other.take(1) }, 1), 1)
        jsonCase("3.9 MB answer", dataJson(R.CONTEXT, pick(141, 0, 35), 6), 141 * 35)
    }
}
