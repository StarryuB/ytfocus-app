package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.Random

/* lane/ytf-parse-fuzz. Pure JVM fuzz (no Android) of the parsers that read outside data: FilterList.parse, FilterVerifier.verify, Topics.parse,
   KeywordText.lines and JsonFilter.Kw. Properties: never throws, finishes in bounded time, same input gives the same result, and parse results
   stay inside their documented bounds. Cases: FuzzSize.cases() (3000 by default, FUZZ_CASES / -Dytf.fuzz.cases for a big run), fixed seed 20261207.
   Written NOT run (gradle paused). Each failure message carries seed and case index, so one case replays from (seed, index). */
class YtfParseFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private val kp = KeyPairGenerator.getInstance("EC").apply { initialize(256) }.generateKeyPair()
    private fun sign(t: String): String = Base64.getEncoder().encodeToString(Signature.getInstance("SHA256withECDSA").apply { initSign(kp.private); update(t.toByteArray()) }.sign())

    private val odd = listOf("\u0000", "\u0001", "\u007F", "\u0085", "\u00A0", "\u200B", "\u200E", "\u200F", "\u202A", "\u202B", "\u202C", "\u202D", "\u202E", "\u2028", "\u2029", "\u2066", "\u2069", "\uFEFF", "\uFFFD",
        "\ud83d\ude00", "\ud83d", "\ude00", "\u0301", "\u00e9", "\u1ea1", "\u0e01", "\u05d0", "\u0627", "\\", "\"", "'", "<", ">", "</script>", "<!--", "-->", "{", "}", "[", "]", ",", ":", "=", "^", "*", "\n", "\r\n", "\t", " ")
    private fun rs(r: Random, max: Int): String { val sb = StringBuilder(); repeat(r.nextInt(max + 1)) { sb.append(if (r.nextInt(3) == 0) ('a' + r.nextInt(26)).toString() else odd[r.nextInt(odd.size)]) }; return sb.toString() }

    private fun timed(label: String, i: Int, fails: MutableList<String>, f: () -> Unit) {
        val t0 = System.nanoTime()
        try { f() } catch (e: Throwable) { if (fails.size < 20) fails.add("seed=$seed case=$i $label threw ${e.javaClass.simpleName}: ${e.message?.take(80)}") }
        val ms = (System.nanoTime() - t0) / 1_000_000
        if (ms > com.ytfocus.app.Slow.ms(15_000) && fails.size < 20) fails.add("seed=$seed case=$i $label took $ms ms")
    }

    // ---------------- FilterList.parse
    private fun mutate(r: Random, s: String): String = when (r.nextInt(9)) {
        0 -> s.substring(0, r.nextInt(s.length))
        1 -> { val i = r.nextInt(s.length); s.substring(0, i) + odd[r.nextInt(odd.size)] + s.substring(i) }
        2 -> { val i = r.nextInt(s.length); s.substring(0, i) + s.substring(minOf(s.length, i + 1 + r.nextInt(20))) }
        3 -> "\uFEFF" + s
        4 -> s.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": " + listOf("-1", "0", "-0", "1000001", "2147483647", "2147483648", "9223372036854775807", "1e999", "1.5", "\"5\"", "null", "true", "[]", "{}", "99999999999999999999").random(r))
        5 -> s.replaceFirst(Regex("\"schema\":\\s*\\d+"), "\"schema\": " + listOf("0", "2", "-1", "\"1\"", "null").random(r))
        6 -> s.replaceFirst("\"css\":", "\"css\": " + "\"" + rs(r, 30).replace("\\", "").replace("\"", "") + "\", \"x\":")
        7 -> s.replaceFirst(Regex("\"revoke\":\\s*\\[[^\\]]*\\]"), "\"revoke\": [" + (0 until r.nextInt(6)).joinToString(",") { listOf("-1", "0", "5", "1000001", "2147483648", "\"x\"", "null", "1.5").random(r) } + "]")
        else -> rs(r, 200)
    }
    private fun <T> List<T>.random(r: Random) = this[r.nextInt(size)]

    @Test fun filterListParseNeverThrowsHangsOrVaries() {
        val r = Random(seed); val fails = mutableListOf<String>()
        for (i in 0 until cases) {
            var doc = base; repeat(1 + r.nextInt(3)) { if (doc.isNotEmpty()) doc = mutate(r, doc) }
            var a: FilterList? = null
            timed("FilterList.parse", i, fails) { a = FilterList.parse(doc) }
            val b = if (i % 3 == 0) try { FilterList.parse(doc) } catch (e: Throwable) { null } else a   /* determinism on every 3rd case: parse of the 18 KB list costs ~1-3 ms */
            if (a != b && fails.size < 20) fails.add("seed=$seed case=$i parse is not deterministic (len=${doc.length})")
            a?.let { l ->
                if (l.version < 1 || l.version > FilterList.MAX_VERSION) fails.add("seed=$seed case=$i version ${l.version} out of 1..MAX_VERSION")
                if (l.revoke.any { it < 1 || it > FilterList.MAX_VERSION }) fails.add("seed=$seed case=$i revoke out of range ${l.revoke}")
                if (l.selectorsJson.contains('<')) fails.add("seed=$seed case=$i selectorsJson has a raw '<'")
                if (l.selectorsJson.contains("__YTF_")) fails.add("seed=$seed case=$i selectorsJson carries a template token")
            }
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("FilterList.parse invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
    @Test fun filterListParseOnPureNoise() {
        val r = Random(seed + 1); val fails = mutableListOf<String>()
        for (i in 0 until cases) {
            val s = when (r.nextInt(4)) { 0 -> rs(r, 400); 1 -> "{" + rs(r, 100); 2 -> "[".repeat(1 + r.nextInt(3000)); else -> "{\"version\":" + rs(r, 40) + "}" }
            timed("FilterList.parse(noise)", i, fails) { val l = FilterList.parse(s); assertNull("noise must not parse: ${s.take(40)}", l) }
        }
        timed("parse(null)", -1, fails) { assertNull(FilterList.parse(null)); assertNull(FilterList.parse("")) }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    // ---------------- FilterVerifier.verify
    @Test fun verifyNeverThrowsAndOnlyAcceptsTheRealSignature() {
        val r = Random(seed + 2); val fails = mutableListOf<String>()
        for (i in 0 until cases) {
            val text = if (r.nextInt(12) == 0) base else rs(r, 300)   /* signing the 18 KB list costs ~1-2 ms, so it is the exception */
            val good = sign(text)
            val sig: String? = when (r.nextInt(8)) {
                0 -> null; 1 -> ""; 2 -> rs(r, 100); 3 -> good.dropLast(1 + r.nextInt(8)); 4 -> good + rs(r, 5)
                5 -> { val c = good.toCharArray(); val k = r.nextInt(c.size); c[k] = if (c[k] == 'A') 'B' else 'A'; String(c) }
                6 -> "A".repeat(r.nextInt(20000)); else -> sign(rs(r, 20))
            }
            var ok = false; var ok2 = false
            timed("verify", i, fails) { ok = FilterVerifier.verify(text, sig, kp.public); ok2 = FilterVerifier.verify(text, sig, kp.public) }
            if (ok != ok2 && fails.size < 20) fails.add("seed=$seed case=$i verify is not deterministic")
            if (ok && sig != good && sign(text) != sig && !verifyEquivalent(text, sig) && fails.size < 20) fails.add("seed=$seed case=$i accepted a signature that is not for this text (sig len ${sig?.length})")
            timed("verify(embedded key)", i, fails) { assertFalse(FilterVerifier.verify(text, sig)) }
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("FilterVerifier invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
    /** ECDSA signatures are randomized, so "not equal to a fresh signature" does not prove a forgery: re-check with the JCA directly. */
    private fun verifyEquivalent(text: String, sig: String?): Boolean = try {
        Signature.getInstance("SHA256withECDSA").apply { initVerify(kp.public); update(text.toByteArray()) }.verify(Base64.getDecoder().decode(sig!!.trim()))
    } catch (_: Throwable) { false }

    // ---------------- Topics.parse
    private fun rtopicsJson(r: Random): String {
        fun q(s: String) = org.json.JSONObject.quote(s)
        fun list() = "[" + (0 until r.nextInt(6)).joinToString(",") { if (r.nextInt(5) == 0) listOf("null", "1", "{}", "[]", "true").random(r) else q(rs(r, 30)) } + "]"
        val topics = (0 until r.nextInt(5)).joinToString(",") { "{\"name\":${q(rs(r, 40))},\"show\":${r.nextBoolean()},\"keywords\":${list()},\"channels\":${list()},\"preset\":${q(rs(r, 10))}}" }
        return "[$topics]"
    }
    @Test fun topicsParseIsStableBoundedAndRoundTrips() {
        val r = Random(seed + 3); val fails = mutableListOf<String>()
        for (i in 0 until cases) {
            var s = rtopicsJson(r)
            when (r.nextInt(6)) { 0 -> if (s.isNotEmpty()) s = s.substring(0, r.nextInt(s.length)); 1 -> s = "\uFEFF" + s; 2 -> s = rs(r, 100); 3 -> s = " \n" + s; 4 -> s = s.replace("[", "[[", ignoreCase = false) }
            var a: List<Topic>? = null
            timed("Topics.parse", i, fails) { a = Topics.parse(s) }
            val b = try { Topics.parse(s) } catch (e: Throwable) { null }
            if (a != b && fails.size < 20) fails.add("seed=$seed case=$i Topics.parse is not deterministic")
            a?.let { l ->
                if (l.size > Topics.MAX_TOPICS) fails.add("seed=$seed case=$i ${l.size} topics")
                if (Topics.parse(Topics.toJson(l)) != l && fails.size < 20) fails.add("seed=$seed case=$i parse(toJson(x)) != x")
                for (t in l) if (t.keywords.size > KeywordText.MAX_LINES || t.channels.size > KeywordText.MAX_LINES) fails.add("seed=$seed case=$i list over MAX_LINES")
            }
            if (s.isBlank() && a != emptyList<Topic>() && fails.size < 20) fails.add("seed=$seed case=$i blank text must parse to an empty list")
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("Topics.parse invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    // ---------------- keyword box
    private fun rbox(r: Random): String {
        val sb = StringBuilder()
        repeat(r.nextInt(if (r.nextInt(150) == 0) 1000 else 12))   /* a 1000-line box of up to 3000-char lines is ~1.5 MB; lines() runs 4 times on it */ {
            when (r.nextInt(8)) {
                0 -> sb.append("=".repeat(1 + r.nextInt(50))); 1 -> sb.append("^".repeat(1 + r.nextInt(50)))
                2 -> sb.append("x".repeat(1 + r.nextInt(if (r.nextInt(30) == 0) 1500 else 300)))
                3 -> sb.append("\u0000"); 4 -> sb.append("\u202E").append(rs(r, 20)); else -> sb.append(rs(r, 30))
            }
            sb.append(listOf("\n", "\r\n", "\r", "\u2028", "\u000B", "\u0085", " ", "\u0000")[r.nextInt(8)])
        }
        return sb.toString()
    }
    private fun cp(s: String) = s.codePointCount(0, s.length)
    @Test fun keywordBoxLinesAreStableBoundedAndTrimmed() {
        val r = Random(seed + 4); val fails = mutableListOf<String>()
        for (i in 0 until cases) {
            val s = rbox(r)
            var l: List<String> = emptyList()
            timed("KeywordText.lines", i, fails) { l = KeywordText.lines(s) }
            if (l != KeywordText.lines(s) && fails.size < 20) fails.add("seed=$seed case=$i lines is not deterministic")
            if (l.size > KeywordText.MAX_LINES) fails.add("seed=$seed case=$i ${l.size} lines")
            if (l.any { it.isEmpty() || cp(it) > KeywordText.MAX_LINE_CHARS }) fails.add("seed=$seed case=$i empty or over-long line")
            if (l.any { it.any { c -> c == '\n' || c == '\r' || c == '\u2028' || c == '\u2029' } } && fails.size < 20) fails.add("seed=$seed case=$i a line still holds a line separator")
            if (KeywordText.lines(KeywordText.clamp(s)) != l && fails.size < 20) fails.add("seed=$seed case=$i clamp is not idempotent")
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("KeywordText invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
    @Test fun keywordMatcherNeverThrowsOnWhateverTheBoxHolds() {
        val r = Random(seed + 5); val fails = mutableListOf<String>()
        val titles = listOf("Nhạc Trẻ Hay Nhất", "kotlin tutorial", "", "\u202Eevil", "a".repeat(5000), "=^=^", "tiếng việt \u0000 x")
        for (i in 0 until cases) {
            val kw = when (r.nextInt(4)) { 0 -> "=" + rs(r, 20); 1 -> "^" + rs(r, 20); 2 -> "=".repeat(r.nextInt(30)) + "^".repeat(r.nextInt(30)) + rs(r, 5); else -> rs(r, 60) }
            val t = titles[r.nextInt(titles.size)]
            var a = false
            timed("Kw.matches", i, fails) { val k = JsonFilter.Kw(kw); a = k.matches(JsonFilter.norm(t)); if (JsonFilter.Kw(kw).matches(JsonFilter.norm(t)) != a) fails.add("seed=$seed case=$i Kw.matches is not deterministic") }
        }
        assertTrue("fuzz loop did not run (FuzzSize.cases() = $cases)", cases > 0)   /* test-reliability4: an empty loop leaves fails empty */
        assertTrue("keyword matcher invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
}
