package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

/**
 * Seeded property tests of the HTML path (pure functions, no Android): PageInjector.splice/headClose and
 * EmbeddedJson.rewriteVar + JsonFilter on generated pages. Invariants: payload inserted exactly once at the real
 * </head> (never inside script/style/comment/attribute/title/textarea); page minus payload equals the input;
 * embedded JSON rewritten in place with the rest of the page byte-identical; matching cards gone, others kept;
 * a rewritten ytInitialData never contains raw "<!--", "<script" or "</script" (HTML script-data breakout).
 */
class HtmlPropTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val rnd = Random(System.getenv("YTF_PROP_SEED")?.toLong() ?: 20261206L)
    private fun <T> pick(l: List<T>) = l[rnd.nextInt(l.size)]
    private val P = "<style id=\"ytf-css\">/*P*/</style><script id=\"ytf-js\">/*P*/</script>\n"

    private val headItems = listOf(
        "<meta charset=\"utf-8\">", "<title>Video title</title>", "<link rel=\"icon\" href=\"/x.ico\">",
        "<script nonce=\"abc\">var s = \"</head>\"; var c = \"<!--\"; var d = '</HEAD>';</script>",
        "<script>if (a < b && c > d) { x = '</head >'; }</script>",
        "<script type=\"application/ld+json\">{\"a\":\"</head>\"}</script>",
        "<style>a{content:\"</head>\"} /* <!-- */</style>",
        "<!-- </head> -->", "<!-- <script> </head> <!-- -->", "<!---->", "<!--->-->",
        "<meta content=\"a</head>b\">", "<meta content='x</head>y' name=z>", "<link href=\"</head>\">",
        "<title></head></title>", "<textarea></head></textarea>",
        "<noscript><link href=\"/n.css\"></noscript>",
        "</header>", "</heading>", "<headx>", "<a href=\"#\">x</a>", "x < y"
    )
    private val closes = listOf("</head>", "</HEAD>", "</Head >", "</head\n>", "</head\t>", "</head >")

    private fun count(s: String, n: String): Int { var c = 0; var i = s.indexOf(n); while (i >= 0) { c++; i = s.indexOf(n, i + 1) }; return c }

    @Test fun spliceInsertsOnceAtTheRealHeadClose() {
        var cases = 0; val fails = ArrayList<String>()
        for (i in 0 until 20000) {
            val sb = StringBuilder(pick(listOf("", "<!doctype html>", "<!DOCTYPE html>\n<html lang=vi>")))
            sb.append("<head>")
            /* PageInjector.headClose inserts before the first element that implicitly closes the head (textarea, headx, a) */
            var closedAt: Int? = null
            for (j in 0..rnd.nextInt(6)) {
                val item = pick(headItems)
                if (closedAt == null && Regex("^<(textarea|headx|a)[ >]").containsMatchIn(item)) closedAt = sb.length
                sb.append(item).append(pick(listOf("", "\n", " ")))
            }
            val at = closedAt ?: sb.length
            sb.append(pick(closes)).append("<body><p>hi</p></body></html>")
            val html = sb.toString()
            val out = PageInjector.splice(html, P); cases++
            val fail = when {
                count(out, "/*P*/") != 2 -> "payload count ${count(out, "/*P*/")}"
                out.replace(P, "") != html -> "page changed beyond payload"
                !out.startsWith(html.substring(0, at) + P) -> "inserted at ${out.indexOf(P)} expected $at"
                else -> null
            }
            if (fail != null && fails.size < 25) fails.add("$fail :: ${html.take(300).replace("\n", "\\n")}")
        }
        println("HTMLPROP splice cases=$cases fails=${fails.size}")
        fails.forEach { println("HTMLPROP FAIL $it") }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun spliceWithoutRealCloseIsSafe() {
        for (h in listOf("", "<html>", "<!-- unterminated </head>", "<script>var a='</head>'", "<style>", "<title>", "</header>", "x".repeat(100000))) {
            val out = PageInjector.splice(h, P)
            assertTrue(count(out, "/*P*/") == 2 && out.replace(P, "") == h)
        }
    }

    // ---- embedded JSON ----
    private val matching = listOf("nhạc lofi", "game hay", "Nhac <!-- <script>", "game </script><img src=x onerror=alert(1)>", "NHẠC \u2028 </SCRIPT>")
    private val keeping = listOf("mèo cute", "<!-- <script> </script> <!--", "</head>", "a<b>c&d", "x</SCRIPT >y", "<SCRIPT src=x>", "\u003c!-- \u003cscript", "phở \u2028\u2029", "{\"}{\"")
    private var nid = 0; private val keep = ArrayList<String>(); private val gone = ArrayList<String>()
    private val keepTitle = HashMap<String, String>()
    private fun jstr(s: String, lt: Boolean) = buildString {
        append('"')
        for (c in s) when {
            c == '"' -> append("\\\""); c == '\\' -> append("\\\\")
            c == '<' && lt -> append("\\u003c"); c == '>' && lt -> append("\\u003e"); c == '&' && lt -> append("\\u0026")
            c.code < 0x20 || c.code > 0x7e -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
        append('"')
    }
    private fun cardJson(lt: Boolean): String {
        val m = rnd.nextInt(3) == 0
        val id = (if (m) "G" else "K") + (nid++)
        val t = pick(if (m) matching else keeping)
        if (m) gone.add(id) else { keep.add(id); keepTitle[id] = t }
        return "{\"videoRenderer\":{\"videoId\":\"$id\",\"title\":{\"runs\":[{\"text\":${jstr(t, lt)}}]}}}"
    }
    private fun dataJson(lt: Boolean) = "{\"responseContext\":{\"x\":\"\\u003c/script\\u003e\"},\"contents\":[" + (0..rnd.nextInt(6)).joinToString(",") { cardJson(lt) } + "]}"
    private fun ids(n: Any?, o: MutableSet<String>) { when (n) {
        is JSONObject -> for (k in n.keys()) { if (k == "videoId") o.add(n.optString(k)); ids(n.opt(k), o) }
        is JSONArray -> for (i in 0 until n.length()) ids(n.opt(i), o) } }
    private fun titleOf(n: Any?, id: String): String? { when (n) {
        is JSONObject -> { if (n.optString("videoId") == id) return n.optJSONObject("title")?.optJSONArray("runs")?.optJSONObject(0)?.optString("text")
            for (k in n.keys()) titleOf(n.opt(k), id)?.let { return it } }
        is JSONArray -> for (i in 0 until n.length()) titleOf(n.opt(i), id)?.let { return it } }
        return null }

    @Test fun embeddedInitialDataIsRewrittenInPlaceAndStaysScriptSafe() {
        FilterConfig.update(Config(keywords = listOf("nhac", "=game")))
        val fails = ArrayList<String>(); var cases = 0; var cards = 0; var rewritten = 0
        fun fail(m: String) { if (fails.size < 25) fails.add(m) }
        for (i in 0 until 4000) {
            keep.clear(); gone.clear(); keepTitle.clear()
            val literal = i % 4 == 0
            val json = dataJson(lt = true)
            val pre = "<!doctype html><html><head><script nonce=\"n\">window.a=1;</script><script nonce=\"n\">" + pick(listOf("", "\n", "var x = 1;\n"))
            val post = pick(listOf(";</script>", ";\n</script><script>var ytInitialDataLater = 1;</script>", " ;window.z = \"</head>\";</script></head><body></body></html>"))
            val html: String; val start: Int
            if (literal) { val enc = JsLiteral.encode(json); html = "$pre" + "var ytInitialData = '" + enc + "'" + post; start = pre.length }
            else { html = pre + "var ytInitialData = " + json + post; start = pre.length }
            val out = try { EmbeddedJson.rewriteVar(html, "ytInitialData") { JsonFilter.processInitialData(it) } } catch (e: Throwable) { fail("THROW $e"); continue }
            cases++; cards += keep.size + gone.size
            if (out != html) rewritten++
            if (gone.isEmpty() && out != html) fail("changed with nothing to remove (literal=$literal)")
            val tail = post
            if (!out.startsWith(pre) || !out.endsWith(tail)) { fail("outside JSON changed (literal=$literal)"); continue }
            var body = out.substring(pre.length, out.length - tail.length).removePrefix("var ytInitialData = ")
            if (literal) { body = JsLiteral.decode(body.removePrefix("'").removeSuffix("'")) ?: run { fail("literal undecodable"); continue } }
            val root = try { JSONObject(body) } catch (e: Throwable) { fail("invalid JSON after rewrite (literal=$literal): $e"); continue }
            val got = HashSet<String>(); ids(root, got)
            for (g in gone) if (g in got) fail("matching $g not removed (literal=$literal)")
            for (k in keep) if (k !in got) fail("kept card $k removed") else if (titleOf(root, k) != keepTitle[k]) fail("title of $k changed")
            val region = out.substring(pre.length, out.length - tail.length)
            if (Regex("<!--|<script|</script", RegexOption.IGNORE_CASE).containsMatchIn(region))
                fail("script breakout: rewritten ytInitialData holds raw <!-- / <script / </script (literal=$literal): ${Regex(".{0,20}(<!--|<script|</script).{0,20}", RegexOption.IGNORE_CASE).find(region)?.value}")
        }
        println("HTMLPROP embedded cases=$cases cards=$cards rewritten=$rewritten fails=${fails.size}")
        fails.forEach { println("HTMLPROP FAIL $it") }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }
}
