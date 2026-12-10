package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.Random

/**
 * Seeded property test of JsonFilter.process on generated youtubei / ytInitialData-like documents:
 * unknown renderers, nesting up to 50 levels, \uXXXX escapes, huge numbers, trailing garbage.
 * Invariants: no exception; output is valid JSON; matching cards removed; non-matching cards kept with
 * their title intact. Dumps app/build/jsonprop-corpus.json for tools/fuzz/jsoncheck.js (independent JSON.parse).
 */
class JsonPropTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val rnd = Random(System.getenv("YTF_PROP_SEED")?.toLong() ?: 20261206L)
    private fun <T> pick(l: List<T>) = l[rnd.nextInt(l.size)]
    private val cfg = Config(keywords = listOf("nhac", "=game", "tin tuc !=bong da"))

    private val matching = listOf("nhạc lofi", "NHẠC", "Nhac chill", "Mix nhạc", "game hay nhất", "GAME", "ｇａｍｅ", "gam\u200Be over",
        "Top game!", "tin tức hôm nay", "TIN TỨC 24h", "nhạc 🎵 \u200D", "N\u200Bhạc")
    private val keeping = listOf("mèo cute", "phở bò", "gamer", "gaming", "games", "Đà Nẵng", "bún bò Huế", "tin tức bóng đá", "TIN TỨC BÓNG ĐÁ", "học tiếng Việt",
        "😀 emoji", "İstanbul", "한국어", "ไทย", "a\\b\"c", "\uD83D\uDE00")
    private fun variant(s: String) = if (rnd.nextBoolean()) Normalizer.normalize(s, Normalizer.Form.NFD) else Normalizer.normalize(s, Normalizer.Form.NFC)

    private fun jstr(s: String): String {
        val raw = rnd.nextInt(3) == 0
        val sb = StringBuilder("\"")
        for (c in s) when {
            c == '"' -> sb.append("\\\""); c == '\\' -> sb.append("\\\\")
            c == '\n' -> sb.append("\\n"); c.code < 0x20 -> sb.append("\\u%04x".format(c.code))
            c.code in 0x20..0x7e -> sb.append(c)
            raw && !Character.isSurrogate(c) -> sb.append(c)
            else -> sb.append("\\u%04X".format(c.code))
        }
        return sb.append('"').toString()
    }

    private val keepIds = ArrayList<String>(); private val goneIds = ArrayList<String>()
    private val keepTitles = HashMap<String, String>()
    private var nid = 0

    private fun card(): String {
        val match = rnd.nextInt(3) == 0
        val id = (if (match) "G" else "K") + (nid++)
        val title = variant(pick(if (match) matching else keeping)).let { if (rnd.nextBoolean()) it else pick(listOf("", "x ", "【", "- ")) + it + pick(listOf("", " ", " |", "!")) }
        if (match) goneIds.add(id) else { keepIds.add(id); keepTitles[id] = title }
        val ttl = when (rnd.nextInt(3)) { 0 -> "{\"simpleText\":${jstr(title)}}"; else -> "{\"runs\":[{\"text\":${jstr(title)}}]}" }
        val extra = StringBuilder()
        if (rnd.nextInt(3) == 0) extra.append(",\"viewCount\":").append(pick(listOf("1e308", "-0", "123456789012345678901234567890", "0.1e-400", "9007199254740993", "1E5")))
        if (rnd.nextInt(4) == 0) extra.append(",\"thumbnail\":{\"thumbnails\":[{\"url\":\"https://i.ytimg.com/vi/$id/hq.jpg\",\"width\":${rnd.nextInt(2000)}}]}")
        if (rnd.nextInt(4) == 0) extra.append(",\"unknownField\":null,\"flag\":true")
        val kind = pick(listOf("videoRenderer", "compactVideoRenderer", "gridVideoRenderer", "videoWithContextRenderer"))
        val inner = "{\"$kind\":{\"videoId\":\"$id\",\"title\":$ttl$extra}}"
        return if (rnd.nextInt(3) == 0) "{\"richItemRenderer\":{\"content\":${inner}}}" else inner
    }

    private fun node(depth: Int, maxDepth: Int): String {
        if (depth >= maxDepth) return card()
        return when (rnd.nextInt(8)) {
            0, 1 -> card()
            2 -> "{\"${pick(listOf("fooRenderer", "itemSectionRenderer", "shelfRenderer", "continuationItemRenderer", "adSlotRenderer"))}\":{\"contents\":[${(0..rnd.nextInt(4)).joinToString(",") { node(depth + 1, maxDepth) }}],\"trackingParams\":\"CAAQ\"}}"
            3 -> "[${(0..rnd.nextInt(3)).joinToString(",") { node(depth + 1, maxDepth) }}]"
            4 -> "{\"contents\":[${node(depth + 1, maxDepth)}],\"n\":${pick(listOf("1", "-1.5e3", "99999999999999999999", "1e999"))}}"
            5 -> pick(listOf("null", "true", "17", "\"str\"", "{}", "[]", "\"\\ud83d\\ude00\"", "{\"title\":{\"runs\":[{\"text\":\"stray\"}]}}"))
            6 -> "{\"sectionListRenderer\":{\"contents\":[${(0..rnd.nextInt(3)).joinToString(",") { node(depth + 1, maxDepth) }}]}}"
            else -> "{\"lockupViewModel\":{\"contentId\":\"x\",\"metadata\":{\"lockupMetadataViewModel\":{\"title\":{\"content\":\"random lockup\"}}}}}"
        }
    }
    private fun doc(maxDepth: Int): String {
        val sb = StringBuilder("{\"responseContext\":{\"visitorData\":\"abc\"},\"contents\":[")
        sb.append((0..rnd.nextInt(5)).joinToString(",") { node(0, maxDepth) })
        return sb.append("]}").toString()
    }
    private fun ids(n: Any?, out: MutableSet<String>) {
        when (n) {
            is JSONObject -> for (k in n.keys()) { if (k == "videoId") out.add(n.optString(k)); ids(n.opt(k), out) }
            is JSONArray -> for (i in 0 until n.length()) ids(n.opt(i), out)
        }
    }
    private fun titleOf(n: Any?, id: String): String? {
        when (n) {
            is JSONObject -> {
                if (n.optString("videoId") == id) { val t = n.optJSONObject("title") ?: return null; return t.optString("simpleText").ifEmpty { t.optJSONArray("runs")?.optJSONObject(0)?.optString("text") ?: "" } }
                for (k in n.keys()) titleOf(n.opt(k), id)?.let { return it }
            }
            is JSONArray -> for (i in 0 until n.length()) titleOf(n.opt(i), id)?.let { return it }
        }
        return null
    }

    @Test fun properties() {
        FilterConfig.update(cfg)
        val fails = ArrayList<String>(); var cases = 0; var cards = 0; var removedDocs = 0; var worstMs = 0L
        val corpus = StringBuilder("[")
        fun fail(m: String) { if (fails.size < 30) fails.add(m) }
        val N = 3000
        for (i in 0 until N) {
            keepIds.clear(); goneIds.clear(); keepTitles.clear()
            val maxDepth = if (i % 10 == 0) 50 else 1 + rnd.nextInt(8)
            val d = doc(maxDepth)
            val out: String
            val t0 = System.nanoTime()
            try { out = JsonFilter.process(d) } catch (e: Throwable) { fail("doc#$i THROW $e"); continue }
            val ms = (System.nanoTime() - t0) / 1_000_000; if (ms > worstMs) worstMs = ms
            cases++; cards += keepIds.size + goneIds.size
            val root = try { JSONObject(out) } catch (e: Throwable) { fail("doc#$i output invalid JSON: $e"); continue }
            val got = HashSet<String>(); ids(root, got)
            for (g in goneIds) if (g in got) fail("doc#$i matching card $g NOT removed (len ${d.length})")
            for (k in keepIds) {
                if (k !in got) fail("doc#$i non-matching card $k REMOVED")
                else if (titleOf(root, k) != keepTitles[k]) fail("doc#$i card $k title changed: ${titleOf(root, k)} vs ${keepTitles[k]}")
            }
            if (out != d) removedDocs++
            if (goneIds.isEmpty() && out != d) fail("doc#$i changed although nothing matched")
            if (i > 0) corpus.append(',')
            corpus.append("{\"out\":").append(JSONObject.quote(out)).append(",\"keep\":[").append(keepIds.joinToString(",") { "\"$it\"" })
                .append("],\"gone\":[").append(goneIds.joinToString(",") { "\"$it\"" }).append("]}")
        }
        corpus.append("]")
        File("build/jsonprop-corpus.json").writeText(corpus.toString())
        println("JSONPROP docs=$cases cards=$cards docsRewritten=$removedDocs worstMs=$worstMs fails=${fails.size}")
        fails.forEach { println("JSONPROP FAIL $it") }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    /** Trailing garbage and truncation: record the policy (filtered or passed through unchanged); must never throw. */
    @Test fun trailingGarbageAndTruncation() {
        FilterConfig.update(cfg)
        val base = "{\"contents\":[{\"videoRenderer\":{\"videoId\":\"G1\",\"title\":{\"runs\":[{\"text\":\"nhạc\"}]}}},{\"videoRenderer\":{\"videoId\":\"K1\",\"title\":{\"runs\":[{\"text\":\"mèo\"}]}}}]}"
        val variants = linkedMapOf(
            "plain" to base, "trailing-space" to "$base  \n", "trailing-semicolon" to "$base;", "trailing-garbage" to "$base garbage{{",
            "trailing-second-doc" to "$base$base", "bom" to "\uFEFF$base", "xssi-prefix" to ")]}'\n$base", "truncated" to base.dropLast(5),
            "truncated-mid-string" to base.take(base.indexOf("mèo") + 1), "nul-suffix" to "$base\u0000")
        for ((name, s) in variants) {
            val out = try { JsonFilter.process(s) } catch (e: Throwable) { fail2("$name THROW $e"); continue }
            if (name == "plain") { assertFalse("plain: the matching card (nhac) is removed", "nhạc" in out); assertTrue("plain: the other card stays", "mèo" in out) }
            println("JSONPROP TRAILING $name -> ${if (out == s) "unchanged (fail-open: G1 NOT removed)" else if ("G1" in out) "changed but G1 present" else "G1 removed"}")
        }
    }
    private fun fail2(m: String) { throw AssertionError(m) }
}
