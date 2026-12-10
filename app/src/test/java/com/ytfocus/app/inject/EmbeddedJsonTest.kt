package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random
import java.util.zip.GZIPInputStream

class EmbeddedJsonTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun card(title: String, ch: String, id: String) =
        """{"videoWithContextRenderer":{"headline":{"runs":[{"text":"$title"}]},"shortBylineText":{"runs":[{"text":"$ch"}]},"videoId":"$id"}}"""
    private fun data(vararg c: String) = """{"contents":{"sectionListRenderer":{"contents":[${c.joinToString(",")}]}}}"""
    private fun literalPage(json: String) = "<html><head></head><script>var ytInitialData = '" + JsLiteral.encode(json) + "';</script><body>x</body></html>"
    private fun cfg(vararg kw: String) = FilterConfig.update(Config(hideShorts = false, hideMixes = false, hidePlaylist = false, keywords = kw.toList()))
    private fun filter(html: String): String = EmbeddedJson.rewriteVar(html, "ytInitialData") { JsonFilter.processInitialData(it) }
    private val texts = HashMap<String, String>()
    private fun runs(o: JSONObject?): String { val a = o?.optJSONArray("runs") ?: return ""; return (0 until a.length()).joinToString("") { a.getJSONObject(it).optString("text") } }
    private fun ids(html: String): List<String> {
        val i = html.indexOf("ytInitialData = '"); val s = i + "ytInitialData = '".length
        val out = ArrayList<String>()
        fun walk(n: Any?) {
            when (n) {
                is JSONObject -> for (k in n.keys()) {
                    if (k == "videoWithContextRenderer") { val c = n.getJSONObject(k); out.add(c.getString("videoId")); texts[c.getString("videoId")] = runs(c.optJSONObject("headline")) + " " + runs(c.optJSONObject("shortBylineText")) } else walk(n.get(k))
                }
                is JSONArray -> for (j in 0 until n.length()) walk(n.get(j))
            }
        }
        walk(JSONObject(JsLiteral.decode(html.substring(s, html.indexOf('\'', s)))!!))
        return out
    }

    @Test fun mobileCardIsRecognisedByJsonFilter() {
        cfg("minecraft")
        val out = JsonFilter.process(data(card("Minecraft hay", "A", "1"), card("Kotlin", "B", "2")))
        assertFalse(out.contains("\"1\"")); assertTrue(out.contains("\"2\""))
    }
    @Test fun literalPayloadIsFilteredAndStaysALiteral() {
        cfg("minecraft")
        val out = filter(literalPage(data(card("Minecraft hay", "A", "1"), card("Kotlin \\\"q\\\" \\\\ é 😀", "B", "2"))))
        assertEquals(listOf("2"), ids(out))
        assertTrue(out.startsWith("<html><head></head><script>var ytInitialData = '"))
        assertTrue(out.endsWith("';</script><body>x</body></html>"))
        assertFalse(out.substringAfter("ytInitialData = '").substringBefore("';").contains('"'))
    }
    @Test fun unchangedPayloadIsLeftByteForByte() {
        cfg("zzzqqq")
        val p = literalPage(data(card("a", "b", "1")))
        assertEquals(p, filter(p))
    }
    @Test fun badLiteralLeavesPageAlone() {
        cfg("a")
        for (p in listOf("var ytInitialData = '\\x7b\\xZZ';", "var ytInitialData = '\\x7b", "var ytInitialData = 'not json';", "var ytInitialData = '\\x7b\\x22a\\x22\\x3a\\x31';"))
            assertEquals("<script>$p</script>", filter("<script>$p</script>"))
    }
    @Test fun objectFormStillWorks() {
        cfg("minecraft")
        val out = filter("<script>var ytInitialData = " + data(card("Minecraft", "A", "1"), card("K", "B", "2")) + ";</script>")
        assertFalse(out.contains("\"1\"")); assertTrue(out.contains("\"2\""))
    }
    @Test fun doubleQuotedLiteral() {
        cfg("minecraft")
        val out = filter("<script>window.ytInitialData = \"" + JsLiteral.encode(data(card("Minecraft", "A", "1"), card("K", "B", "2"))) + "\";</script>")
        assertFalse(out.contains("1\\x22")); assertTrue(out.contains("K"))
    }

    @Test fun literalFuzzRoundTrip() {
        val r = Random(7)
        val pool = "ab\"'\\/\n\r\t\u0000\u2028\u2029é😀\ud83d{}<>/script ".toCharArray()
        repeat(3000) {
            val sb = StringBuilder(); repeat(r.nextInt(40)) { sb.append(if (r.nextInt(5) == 0) r.nextInt(0x3000).toChar() else pool[r.nextInt(pool.size)]) }
            val s = sb.toString()
            val enc = JsLiteral.encode(s)
            assertFalse(enc.any { it == '\'' || it == '"' || it == '\n' || it == '\r' || it == '<' || it == '\u2028' || it == '\u2029' })
            assertEquals(s, JsLiteral.decode(enc))
        }
    }
    @Test fun decodeYoutubeStyle() {
        assertEquals("{\"a\":\"b/c\\\\d\"}", JsLiteral.decode("\\x7b\\x22a\\x22\\x3a\\x22b\\/c\\\\\\\\d\\x22\\x7d"))
        assertEquals("é😀", JsLiteral.decode("\\u00e9\\u{1F600}"))
        listOf("\\", "\\x4", "\\xg1", "\\u12", "\\u{110000}", "\\1").forEach { assertNull(it, JsLiteral.decode(it)) }
    }

    /** Real captured m.youtube.com search page (ytInitialData is a JS string literal there). */
    @Test fun realMobileSearchFixture() {
        val f = File("../tests/dom-regression/fixtures/search.html.gz")
        assertTrue("fixture is in the repo: ${f.absolutePath}", f.exists())
        val html = GZIPInputStream(f.inputStream()).readBytes().toString(Charsets.UTF_8)
        cfg("zzzqqq")
        assertEquals(html, filter(html))
        val all = ids(html)
        assertTrue(all.size >= 15)
        cfg("chill")
        val out = filter(html)
        val kept = ids(out)
        assertTrue(kept.size < all.size && kept.isNotEmpty())
        /* oracle: kept = exactly the cards whose title and channel do not contain the word */
        assertEquals(all.filter { !texts.getValue(it).lowercase().contains("chill") }, kept)
        assertTrue(all.any { texts.getValue(it).lowercase().contains("chill") })
        File(System.getProperty("java.io.tmpdir"), "hl-search-filtered.html").writeText(out)
        File(System.getProperty("java.io.tmpdir"), "hl-search-ids.txt").writeText("${all.size} ${kept.size}\n" + kept.joinToString("\n"))
    }
}
