package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/* Seeded fuzz of stored-config JSON (Topics.fromJson/toJson/compile), KeywordText and Config.toJson. SYNTHETIC input only.
   Defaults: 3000 cases (FuzzSize: -Dytf.fuzz.cases or env FUZZ_CASES for a big run), seed 20261207 (-Dytf.fuzz.seed). Written RED first, NOT run (gradle paused). */
class ConfigJsonSeedFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private fun cp(s: String) = s.codePointCount(0, s.length)

    private val atoms = listOf("a", "b c", "  ", "\u00A0", "\uFEFF", "\u200B", "\u2028", "\u0085", "\u000B", "\u0000", "\u001F", "\u007F", "\u202E", "<!--<script>", "</script>", "\"", "\\", "\ud83d\ude00", "\ud83d", "\ude00",
        "\u00e9", "\u0301", "null", "true", "0", "-1", "1e999", "[", "]", "{", "}", ",", ":")

    /* at most 2 huge strings per generated document: a list of 3000 entries each with a 400,000 char string was ~1 GB of garbage per case and ran the test JVM out of heap */
    private var bigLeft = 2
    private fun rstr(r: Random): String {
        if (bigLeft > 0 && r.nextInt(60) == 0) { bigLeft--; return "x".repeat(1 + r.nextInt(400_000)) }
        val sb = StringBuilder(); repeat(r.nextInt(6)) { sb.append(atoms[r.nextInt(atoms.size)]) }; return sb.toString()
    }
    private fun jq(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) when {
            ch == '"' -> sb.append("\\\""); ch == '\\' -> sb.append("\\\\")
            ch < ' ' -> sb.append(String.format("\\u%04x", ch.code))
            else -> sb.append(ch)
        }
        return sb.append('"').toString()
    }
    private fun rvalue(r: Random, depth: Int): String = when (r.nextInt(if (depth > 3) 6 else 9)) {
        0 -> "null"; 1 -> "true"; 2 -> "false"; 3 -> r.nextInt(1000).toString(); 4 -> jq(rstr(r)); 5 -> "1e999"
        6 -> "[" + (0 until r.nextInt(5)).joinToString(",") { rvalue(r, depth + 1) } + "]"
        else -> "{" + (0 until r.nextInt(4)).joinToString(",") { jq(rstr(r)) + ":" + rvalue(r, depth + 1) } + "}"
    }
    private fun rlist(r: Random): String = if (r.nextInt(8) == 0) rvalue(r, 0) else "[" + (0 until (if (r.nextInt(50) == 0) 3000 else r.nextInt(8))).joinToString(",") { if (r.nextInt(6) == 0) rvalue(r, 1) else jq(rstr(r)) } + "]"
    private fun rtopic(r: Random): String {
        val f = mutableListOf<String>()
        if (r.nextInt(10) > 0) f += "\"name\":" + (if (r.nextInt(8) == 0) rvalue(r, 1) else jq(rstr(r)))
        if (r.nextInt(10) > 0) f += "\"show\":" + (if (r.nextInt(5) == 0) rvalue(r, 2) else r.nextBoolean().toString())
        if (r.nextInt(10) > 0) f += "\"enabled\":" + (if (r.nextInt(5) == 0) rvalue(r, 2) else r.nextBoolean().toString())
        if (r.nextInt(10) > 0) f += "\"keywords\":" + rlist(r)
        if (r.nextInt(10) > 0) f += "\"channels\":" + rlist(r)
        if (r.nextInt(10) > 0) f += "\"preset\":" + (if (r.nextInt(8) == 0) rvalue(r, 1) else jq(rstr(r)))
        if (r.nextInt(10) == 0) f += jq(rstr(r)) + ":" + rvalue(r, 1)
        return "{" + f.joinToString(",") + "}"
    }
    private fun rdoc(r: Random): String {
        bigLeft = 2
        var s = if (r.nextInt(12) == 0) rvalue(r, 0) else "[" + (0 until (if (r.nextInt(80) == 0) 400 else r.nextInt(6))).joinToString(",") { if (r.nextInt(10) == 0) rvalue(r, 1) else rtopic(r) } + "]"
        when (r.nextInt(8)) {
            0 -> s = "\uFEFF" + s
            1 -> if (s.isNotEmpty()) s = s.substring(0, r.nextInt(s.length))
            2 -> if (s.isNotEmpty()) { val i = r.nextInt(s.length); s = s.substring(0, i) + atoms[r.nextInt(atoms.size)] + s.substring(i) }
            3 -> s = "\u0000" + s
            4 -> s = " \n\t" + s + " \n"
            5 -> s = "[".repeat(1 + r.nextInt(20_000)) + s
        }
        return s
    }

    private fun checkTopics(i: Int, label: String, l: List<Topic>, fails: MutableList<String>) {
        fun f(m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i $label $m") }
        if (l.size > Topics.MAX_TOPICS) f("${l.size} topics")
        for (t in l) {
            if (t.keywords.size > KeywordText.MAX_LINES || t.channels.size > KeywordText.MAX_LINES) f("list over MAX_LINES")
            for (k in t.keywords + t.channels) { if (k.isEmpty()) f("empty entry"); if (cp(k) > KeywordText.MAX_LINE_CHARS) f("entry ${cp(k)} cp"); if (k != k.trim()) f("untrimmed entry") }
            if (cp(t.name) > 200) f("name ${cp(t.name)} cp (no cap on stored topic name)")
            if (cp(t.preset) > 64) f("preset ${cp(t.preset)} cp (no cap)")
            if (t.name == "null" ) { /* only legit if the JSON said so: not checked here */ }
        }
    }

    @Test fun topicsFromJsonSeeded() {
        val r = Random(seed); val fails = mutableListOf<String>()
        for (i in 0 until cases) {
            val doc = rdoc(r)
            val t0 = System.nanoTime()
            val l = try { Topics.fromJson(doc) } catch (e: Throwable) { if (fails.size < 20) fails.add("seed=$seed case=$i threw ${e.javaClass.simpleName} len=${doc.length}"); continue }
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (ms > com.ytfocus.app.Slow.ms(3000) && fails.size < 20) fails.add("seed=$seed case=$i took ${ms}ms len=${doc.length}")
            checkTopics(i, "fromJson", l, fails)
            val back = try { Topics.fromJson(Topics.toJson(l)) } catch (e: Throwable) { fails.add("seed=$seed case=$i roundtrip threw"); continue }
            if (back != l && fails.size < 20) fails.add("seed=$seed case=$i fromJson(toJson(x)) != x (${l.size} vs ${back.size} topics)")
            val c = Topics.compile(Config(keywords = listOf("u")), l)
            if (c.keywords.size > Topics.MAX_COMPILED || c.hideChannels.size > Topics.MAX_COMPILED || c.showKeywords.size > Topics.MAX_COMPILED || c.showChannels.size > Topics.MAX_COMPILED) fails.add("seed=$seed case=$i compile over cap")
            val js = c.toJson()
            if (js.contains('<')) fails.add("seed=$seed case=$i Config.toJson has raw '<'")
            try { org.json.JSONObject(js) } catch (e: Throwable) { fails.add("seed=$seed case=$i Config.toJson not valid JSON: ${e.javaClass.simpleName}") }
        }
        assertTrue("config JSON invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun bomPrefixedValidJsonStillLoads() {
        val j = Topics.toJson(listOf(Topic("A", keywords = listOf("k1", "k2"), channels = listOf("c"))))
        assertEquals("a UTF-8 BOM in front of valid stored JSON must not drop every topic", Topics.fromJson(j), Topics.fromJson("\uFEFF" + j))
        assertEquals(1, Topics.fromJson("\uFEFF" + j).size)
    }

    @Test fun keywordTextSeeded() {
        val r = Random(seed + 1); val fails = mutableListOf<String>()
        val seps = listOf("\n", "\r\n", "\r", "\u2028", "\u2029", "\u0085", "\u000B", "\u000C", " ", "\u00A0", "\uFEFF", "\u200B", "\u0000")
        for (i in 0 until cases) {
            bigLeft = 2
            val sb = StringBuilder()
            repeat(r.nextInt(if (r.nextInt(100) == 0) 5000 else 12)) { sb.append(rstr(r)); sb.append(seps[r.nextInt(seps.size)]) }
            val s = sb.toString()
            val l = try { KeywordText.lines(s) } catch (e: Throwable) { fails.add("seed=$seed case=$i lines threw ${e.javaClass.simpleName}"); continue }
            if (l.size > KeywordText.MAX_LINES) fails.add("seed=$seed case=$i ${l.size} lines")
            for (x in l) { if (x.isEmpty()) fails.add("seed=$seed case=$i empty line"); if (cp(x) > KeywordText.MAX_LINE_CHARS) fails.add("seed=$seed case=$i line ${cp(x)} cp"); if (x.any { it == '\n' || it == '\r' || it == '\u2028' || it == '\u2029' || it == '\u0085' }) fails.add("seed=$seed case=$i line holds a separator") }
            val c = KeywordText.clamp(s)
            if (KeywordText.lines(c) != l) fails.add("seed=$seed case=$i clamp not idempotent")
            if (!KeywordText.overLimit(s) && KeywordText.lines(s).size != KeywordText.rawLines(s).count { it.isNotBlank() && KeywordText.lines(it).isNotEmpty() }) fails.add("seed=$seed case=$i overLimit false but lines were dropped")
            if (fails.size >= 20) break
        }
        assertTrue("KeywordText invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
}
