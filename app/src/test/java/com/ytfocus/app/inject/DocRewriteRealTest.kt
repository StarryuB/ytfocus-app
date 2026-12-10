package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.zip.GZIPInputStream

/**
 * A real m.youtube.com/results document (517,571 B, fetched anonymously with a mobile UA, 12 videoWithContextRenderer,
 * 7 compactPlaylistRenderer): the embedded-JSON rewrite must stay valid and touch nothing but the ytInitialData value.
 */
class DocRewriteRealTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val doc: String by lazy {
        GZIPInputStream(javaClass.getResourceAsStream("/real-search-m.html.gz")!!).readBytes().toString(Charsets.UTF_8)
    }
    private val cfg = Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("freecodecamp"))

    private fun count(n: Any?, key: String): Int = when (n) {
        is JSONObject -> n.keys().asSequence().sumOf { k -> (if (k == key) 1 else 0) + count(n.opt(k), key) }
        is JSONArray -> (0 until n.length()).sumOf { count(n.opt(it), key) }
        else -> 0
    }
    /** (start,end) of the ytInitialData literal body: the text between the quotes. */
    private fun literalSpan(h: String): Pair<Int, Int> {
        val a = h.indexOf("var ytInitialData = '") + 21
        var k = a
        while (h[k] != '\'') { if (h[k] == '\\') k++; k++ }
        return a to k
    }
    private fun rewrite(h: String): String { FilterConfig.update(cfg); return EmbeddedJson.rewriteVar(h, "ytInitialData") { JsonFilter.processInitialData(it) } }

    @Test fun fixtureShape() {
        assertEquals(517571, doc.toByteArray().size)
        val (a, b) = literalSpan(doc)
        val json = JSONObject(JsLiteral.decode(doc.substring(a, b))!!)
        assertEquals(12, count(json, "videoWithContextRenderer"))
        assertEquals(7, count(json, "compactPlaylistRenderer"))
    }

    @Test fun onlyTheLiteralChangesAndStaysValid() {
        val out = rewrite(doc)
        val (a, b) = literalSpan(doc); val (a2, b2) = literalSpan(out)
        assertEquals("everything before the literal is byte-identical", doc.substring(0, a), out.substring(0, a2))
        assertEquals("everything after the literal is byte-identical", doc.substring(b), out.substring(b2))
        val lit = out.substring(a2, b2)
        assertFalse(lit.contains('<')); assertFalse(lit.contains('\n')); assertFalse(lit.contains('\r'))
        assertFalse(lit.contains('\u2028')); assertFalse(lit.contains('\u2029')); assertFalse(lit.contains('\''))
        assertTrue("ascii only", lit.all { it.code < 0x80 })
        val json = JSONObject(JsLiteral.decode(lit)!!)
        assertEquals("freeCodeCamp videos removed", 8, count(json, "videoWithContextRenderer"))
        assertEquals("playlists untouched when hidePlaylist is off and no playlist title or channel holds the keyword (checked by reading the 7 titles/bylines of the fixture)", 7, count(json, "compactPlaylistRenderer"))
        assertTrue("output must be smaller", out.length < doc.length)
    }

    /** lane json-existing-tests: a hide keyword is judged on playlist cards even with hidePlaylist off (db422038). The fixture has 2 playlists by "Smartherd" (title or byline), none by other
     *  keyword-less channels. By reading: RED before db422038 (7 stay), GREEN after (5 stay). NOT RUN. */
    @Test fun hideKeywordHitsPlaylistCardsWhenPlaylistSwitchIsOff() {
        FilterConfig.update(Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = listOf("=smartherd")))
        val out = EmbeddedJson.rewriteVar(doc, "ytInitialData") { JsonFilter.processInitialData(it) }
        val (a, b) = literalSpan(out)
        val json = JSONObject(JsLiteral.decode(out.substring(a, b))!!)
        assertEquals("the 2 Smartherd playlists are gone, the other 5 stay", 5, count(json, "compactPlaylistRenderer"))
    }

    @Test fun noKeywordsNoChangeWhenNothingToFilter() {
        FilterConfig.update(Config(hideShorts = false, hideMixes = false, hidePlaylist = false, disableAutoplay = false))
        val out = EmbeddedJson.rewriteVar(doc, "ytInitialData") { JsonFilter.processInitialData(it) }
        assertEquals("nothing filtered: the page is returned untouched", doc, out)
    }

    @Test fun otherScriptsAndPlayerResponseUntouched() {
        FilterConfig.update(cfg)
        val out = EmbeddedJson.rewriteVar(doc, "ytInitialPlayerResponse") { JsonFilter.processPlayer(it) }
        assertEquals("var ytInitialPlayerResponse = null is not an object: no change", doc, out)
    }

    @Test fun firstAssignmentIgnoresNullAndFindsObjects() {
        assertEquals(-1, EmbeddedJson.firstAssignment("<script>var ytInitialPlayerResponse = null;</script>", "ytInitialPlayerResponse"))
        assertEquals(-1, EmbeddedJson.firstAssignment("window['ytInitialData'] = JSON.parse(x)", "ytInitialData"))
        assertEquals(-1, EmbeddedJson.firstAssignment("myytInitialData = {}", "ytInitialData"))
        assertEquals(4, EmbeddedJson.firstAssignment("var ytInitialData = {\"a\":1}", "ytInitialData"))
        assertEquals(4, EmbeddedJson.firstAssignment("var ytInitialData='\\x7b'", "ytInitialData"))
        assertEquals(4, EmbeddedJson.firstAssignment("var ytInitialData =\n  \"{}\"", "ytInitialData"))
        /* the first mention is not an assignment, the second one is */
        val s = "var ytInitialData = null; var ytInitialData = {}"
        assertEquals(s.lastIndexOf("ytInitialData"), EmbeddedJson.firstAssignment(s, "ytInitialData"))
        assertEquals("cut mid-assignment: hold", 4, EmbeddedJson.firstAssignment("var ytInitialData =", "ytInitialData"))
    }

    @Test fun specialCharsRoundTrip() {
        val tricky = "{\"t\":\"a</script><!-- <script>\\u2028\\u2029'\\\"\\\\ \u00fc \ud83d\ude00 \u4e2d\"}"
        val enc = JsLiteral.encode(tricky)
        assertEquals(tricky, JsLiteral.decode(enc))
        val page = "<script>var ytInitialData = '$enc';</script>"
        val out = EmbeddedJson.rewriteVar(page, "ytInitialData") { it.replace("\"t\"", "\"u\"") }
        assertFalse(out.substring(40).contains("</script><"))
        val (a, b) = literalSpan(out)
        assertTrue(JSONObject(JsLiteral.decode(out.substring(a, b))!!).has("u"))
    }

    @Test fun timing() {
        FilterConfig.update(cfg)
        val (a, b) = literalSpan(doc)
        fun med(f: () -> Unit): Double { repeat(5) { f() }; val r = (0 until 15).map { val t = System.nanoTime(); f(); (System.nanoTime() - t) / 1e6 }.sorted(); return r[7] }
        val dec = med { JsLiteral.decode(doc.substring(a, b)) }
        val txt = JsLiteral.decode(doc.substring(a, b))!!
        val flt = med { JsonFilter.processInitialData(txt) }
        val enc = med { JsLiteral.encode(JsonFilter.processInitialData(txt)) }
        val all = med { rewrite(doc) }
        val whole = med { PageInjector.headClose(doc) }
        println("DOCREWRITE_MS decode=$dec filter=$flt filter+encode=$enc rewriteVar=$all headClose=$whole docBytes=${doc.length}")
    }
    /** Bytes the current thread allocates in [f] (HotSpot). -1 when the JVM cannot say. Median of 5 after 3 warmups. */
    private fun alloc(f: () -> Unit): Long {
        val m: (Long) -> Long = try {
            val mx = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
            val g = Class.forName("com.sun.management.ThreadMXBean").getMethod("getThreadAllocatedBytes", java.lang.Long.TYPE);
            val fn: (Long) -> Long = { id: Long -> g.invoke(mx, id) as Long }
            fn
        } catch (_: Throwable) { return -1 }
        val id = Thread.currentThread().id
        repeat(3) { f() }
        val r = (0 until 5).map { val a = m(id); f(); m(id) - a }.sorted()
        return r[2]
    }

    /** Numbers only (no threshold): allocation of each step of the streamed tail rewrite on the real 517 KB page; the tail after </head> is ~231 KB. */
    @Test fun allocationPerTailRewrite() {
        FilterConfig.update(cfg)
        val bytes = doc.toByteArray(Charsets.UTF_8)
        val headEnd = doc.indexOf("</head>").let { doc.substring(0, it).toByteArray(Charsets.UTF_8).size }
        val tail = bytes.copyOfRange(headEnd, bytes.size)           /* what Tail.toByteArray() returns (plus the part copies before it) */
        val (a, b) = literalSpan(doc)
        val lit = doc.substring(a, b)
        val decoded = JsLiteral.decode(lit)!!
        val filtered = JsonFilter.processInitialData(decoded)
        val payload = "<style id=\"ytf-css\">" + "x".repeat(9000) + "</style><script id=\"ytf-js\">" + "y".repeat(40000) + "</script>\n"
        val proc = { h: String -> PageInjector.splice(EmbeddedJson.rewriteVar(h, "ytInitialData") { JsonFilter.processInitialData(it) }, payload) }
        val s0 = proc("</head>")
        var out = ByteArray(0)
        val m = linkedMapOf(
            "toByteArray(tail copy)" to alloc { tail.copyOf() },
            "String(tb)" to alloc { String(tail, Charsets.UTF_8) },
            "</head>+String" to alloc { "</head>" + String(tail, Charsets.UTF_8) },
            "literal substring" to alloc { doc.substring(a, b) },
            "JsLiteral.decode" to alloc { JsLiteral.decode(lit) },
            "JsonFilter.processInitialData" to alloc { JsonFilter.processInitialData(decoded) },
            "JsLiteral.encode" to alloc { JsLiteral.encode(filtered) },
            "rewriteVar(html)" to alloc { EmbeddedJson.rewriteVar("</head>" + String(tail, Charsets.UTF_8), "ytInitialData") { JsonFilter.processInitialData(it) } },
            "process(full tail step)" to alloc { val res = proc("</head>" + String(tail, Charsets.UTF_8)); out = res.substring(s0.length).toByteArray(Charsets.UTF_8) }
        )
        println("ALLOC_BYTES tailBytes=${tail.size} literalChars=${lit.length} decodedChars=${decoded.length} outBytes=${out.size} " + m.entries.joinToString(" ") { "${it.key}=${it.value}" })
        assertTrue(out.isNotEmpty())
    }
}
