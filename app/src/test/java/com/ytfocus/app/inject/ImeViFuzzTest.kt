package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.Random

/**
 * Seeded fuzz, plain JVM, no Android: the Vietnamese keyword path (KeywordText.lines -> JsonFilter.Kw -> JsonFilter.norm).
 * Properties: norm never throws and is idempotent; accents, case, NFC / NFD / mixed forms, tone-mark order, zero-width and
 * bidi characters do not change the result; Kw agrees with an independent model (ASCII fold written here, not the code
 * under test) in contains, exact-word and starts-with modes, with "!" exclusions; the 2000-line box limits hold.
 * Cases: FuzzSize.cases() (3000 default). The same strings are dumped to app/build/ime-vi-*.json for tools/fuzz/ime-vi-compare.js,
 * which replays them through injection.js (Kotlin / JS parity).
 */
class ImeViFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val rnd = Random(20261208L)
    private val n = com.ytfocus.app.FuzzSize.cases()
    private fun <T> pick(l: List<T>): T = l[rnd.nextInt(l.size)]

    private val words = listOf(
        "Tiếng", "Việt", "nhạc", "bóng", "đá", "Đường", "người", "ươn", "quỳnh", "khuyến", "thuở", "ngoằn", "Nguyễn", "Hồ", "Chí", "Minh",
        "tin", "tức", "trường", "đẹp", "ảnh", "xưa", "Ơi", "ồ", "hoà", "hòa", "thủy", "thuỷ", "Đà", "Nẵng", "Huế", "game", "Nba", "remix",
        "2024", "ăn", "ắ", "ặ", "ỵ", "ỹ", "Ý", "Ữ", "ỦY", "ĐỜI", "đ", "Đ",
        "Stra\u00DFe", "STRASSE", "\u039F\u0394\u039F\u03A3", "\u03BF\u03B4\u03BF\u03C2", "\u03BF\u03B4\u03BF\u03C3")

    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
    private fun nfd(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    /** Shape mark (ê ô ơ ư ă â) precomposed, tone as a separate combining mark: what Telex / VNI keyboards can produce. */
    private fun mixed(s: String): String {
        val d = nfd(s); val sb = StringBuilder(); var i = 0
        while (i < d.length) {
            val c = d[i]; val next = if (i + 1 < d.length) d[i + 1] else '\u0000'
            if ((next == '\u0302' || next == '\u0306' || next == '\u031B') && c.isLetter()) { sb.append(nfc("" + c + next)); i += 2 } else { sb.append(c); i++ }
        }
        return sb.toString()
    }
    private fun form(s: String): String = when (rnd.nextInt(4)) {
        0 -> nfc(s)
        1 -> nfd(s)
        2 -> mixed(s)
        else -> { val sb = StringBuilder(); var i = 0; while (i < s.length) { val cp = s.codePointAt(i); val ch = String(Character.toChars(cp)); sb.append(if (rnd.nextBoolean()) nfd(ch) else ch); i += Character.charCount(cp) }; sb.toString() }
    }
    private fun cs(s: String): String = when (rnd.nextInt(5)) { 0 -> s.uppercase(); 1 -> s.lowercase(); else -> s }

    /* The reference model. It is independent in HOW it computes the answer (its own fold, its own boundary test), not in
       WHAT the law is: it follows the owner's rules of 2026-12-17, so when a rule changes the model changes with it and
       this note says why.
         spec updated 2026-12-17: an accented keyword (or exclusion) is compared against the exact form, so it matches its
         own accents only; an unaccented one folds every variant. Tone position is free within oa/oe/uy for all tones
         (hoa/hoà, khoe/khoẻ, thuy/thuỷ), so the exact form moves that tone to the second vowel. Invisible characters
         (Unicode category Cf: ZWSP, ZWNJ, BOM, the bidi controls) are stripped before comparison, as both layers do. */
    private val TONES = "\u0300\u0301\u0303\u0309\u0323"
    private val CF = Regex("\\p{Cf}")
    private val SPACES = Regex("[\\s\u00A0\u2000-\u200A\u3000]+")
    private fun ref(s: String): String =
        nfd(CF.replace(s, "")).replace(Regex("\\p{M}+"), "").replace('đ', 'd').replace('Đ', 'd').lowercase().replace("\u00DF", "ss").replace('\u03C2', '\u03C3').replace('\u0131', 'i').replace(SPACES, " ").trim()
    /** The exact form: accents kept, the tone of oa/oe/uy moved to the second vowel so both spellings agree. */
    private fun refExact(s: String): String {
        var d = nfd(CF.replace(s, ""))
        d = Regex("([oO])([$TONES])([aAeEyY])").replace(d) { m -> m.groupValues[1] + m.groupValues[3] + m.groupValues[2] }
        d = Regex("([uU])([$TONES])([yY])").replace(d) { m -> m.groupValues[1] + m.groupValues[3] + m.groupValues[2] }
        return SPACES.replace(nfc(d).lowercase().replace("\u00DF", "ss").replace('\u03C2', '\u03C3').replace('\u0131', 'i'), " ").trim()
    }
    /** Does the text carry an accent of its own: a combining mark after a base, or a d-stroke. */
    private fun accented(s: String) = s.any { it == 'đ' || it == 'Đ' } || Regex("\\p{M}").containsMatchIn(nfd(s))
    /** A letter, digit or mark in any script: the boundary the matcher uses (not ASCII-only). */
    private fun isWord(c: Int): Boolean {
        if (Character.isLetterOrDigit(c)) return true
        val t = Character.getType(c).toByte()
        return t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK || t == Character.COMBINING_SPACING_MARK
    }
    private fun refHit(kw: String, mode: Int, t: String): Boolean {
        if (kw.isEmpty()) return false
        if (mode == 0) return t.contains(kw)
        if (mode == 2) return t.startsWith(kw)
        var from = 0
        while (true) {
            val at = t.indexOf(kw, from); if (at < 0) return false
            val e = at + kw.length
            if ((at == 0 || !isWord(t.codePointBefore(at))) && (e >= t.length || !isWord(t.codePointAt(e)))) return true
            from = at + 1
        }
    }

    private val noise = listOf("", "", "", " 🎮", "\u200B", " \u00A0 4:20", "\u200D", "\u202E", " \u2066", "\uFEFF")
    private val seps = listOf(" ", " ", " ", ", ", " - ", "|", "\u00A0")

    private class Row(val kwLine: String, val title: String, val expect: Boolean)

    private fun genRow(): Row {
        val k = 1 + rnd.nextInt(6)
        val ws = (0 until k).map { pick(words) }
        val title = ws.joinToString(pick(seps)) { cs(form(it)) } + pick(noise)
        val s0 = rnd.nextInt(k); val l = 1 + rnd.nextInt(k - s0)
        val sub = if (rnd.nextInt(4) == 0) listOf(pick(words)) else ws.subList(s0, s0 + l)
        val kwTxt = sub.joinToString(" ") { cs(form(it)) }
        val mode = rnd.nextInt(3)
        val ex = if (rnd.nextInt(3) == 0) pick(words) else null
        val line = arrayOf("", "=", "^")[mode] + kwTxt + (if (ex != null) " !" + form(ex) else "")
        /* both sides of the comparison take the form the law picks: exact for an accented keyword, folded for an
           unaccented one (spec of 2026-12-17, see refExact) */
        val kwAcc = accented(kwTxt)
        val exp = refHit(if (kwAcc) refExact(kwTxt) else ref(kwTxt), mode, if (kwAcc) refExact(title) else ref(title)) &&
            !(ex != null && (if (accented(ex)) refExact(title).contains(refExact(ex)) else ref(title).contains(ref(ex))))
        return Row(line, title, exp)
    }

    @Test fun vietnameseKeywordAgreesWithIndependentModel() {
        val bad = ArrayList<String>()
        for (i in 0 until n) {
            val r = genRow()
            val kw = JsonFilter.Kw(r.kwLine)
            val got = kw.phrase.isNotEmpty() && kw.matches(r.title)
            if (got != r.expect && bad.size < 10) bad.add("kw=${r.kwLine.map { it.code.toString(16) }} title=${r.title.map { it.code.toString(16) }} expect=${r.expect} got=$got")
        }
        assertEquals("keyword vs model mismatches: $bad", 0, bad.size)
    }

    @Test fun accentCaseAndUnicodeFormDoNotChangeNorm() {
        val bad = ArrayList<String>()
        for (i in 0 until n) {
            val k = 1 + rnd.nextInt(6)
            val plain = (0 until k).joinToString(pick(seps)) { pick(words) }
            val a = JsonFilter.norm(plain)
            val variants = listOf(nfc(plain), nfd(plain), mixed(plain), form(plain), cs(form(plain)), plain.uppercase(), plain.lowercase(), " \t" + plain + "\u3000\n")
            for (v in variants) if (JsonFilter.norm(v) != a && bad.size < 10) bad.add("${plain.map { it.code.toString(16) }} vs ${v.map { it.code.toString(16) }}")
            if (a != ref(plain) && bad.size < 10) bad.add("model ${plain.map { it.code.toString(16) }} norm=$a ref=${ref(plain)}")
            assertFalse("d-stroke left in: $a", a.contains('đ') || a.contains('Đ'))
            // tone mark and shape mark in the other order: canonical ordering must make them the same letter
            val swapped = nfd(plain).replace("\u0302\u0301", "\u0301\u0302").replace("\u031B\u0323", "\u0323\u031B")
            if (JsonFilter.norm(swapped) != a && bad.size < 10) bad.add("order ${swapped.map { it.code.toString(16) }}")
        }
        assertEquals("norm variants differ: $bad", 0, bad.size)
    }

    private val alphabet = listOf(
        "a", "e", "o", "u", "i", "d", "D", "đ", "Đ", "ạ", "ế", "ữ", "Ở", "\u0301", "\u0323", "\u0302", "\u031B", "\u0309", "\u0303", "\u0300", " ", "\u00A0", "\u200B", "\u200D",
        "\u202E", "\u202C", "\u2066", "\u2069", "\u200F", "🎮", "👨‍👩‍👧", "🇻🇳", "x", "١", "ا", "ل", "ל", "한", "か", "\u3099", "ก", "\u0E39", "ǆ", "ﬁ", "Ｇ", "ⓐ", "\u2126", "\u212B",
        "\u00AD", "\u2028", "\u0085", "\u180E", "\uD800", "\uDC00", "\t", "\n", "=", "^", "!", "！", "\\", "(", "[", "*")

    @Test fun normIsTotalAndIdempotentOnHostileText() {
        val bad = ArrayList<String>()
        for (i in 0 until n) {
            val len = 1 + rnd.nextInt(12)
            val s = (0 until len).joinToString("") { pick(alphabet) }
            val a = JsonFilter.norm(s)
            val b = JsonFilter.norm(a)
            if (a != b && bad.size < 10) bad.add("not idempotent ${s.map { it.code.toString(16) }} -> ${a.map { it.code.toString(16) }} -> ${b.map { it.code.toString(16) }}")
            if ((a.startsWith(" ") || a.endsWith(" ") || a.contains("  ")) && bad.size < 10) bad.add("spaces ${s.map { it.code.toString(16) }}")
            if (a.any { it == '\u200B' || it == '\u200D' || it == '\u202E' || it == '\u00AD' } && bad.size < 10) bad.add("format char kept ${s.map { it.code.toString(16) }}")
            // a Kw built from the same hostile line never throws and never matches the empty title
            val kw = JsonFilter.Kw(s)
            if (kw.phrase.isNotEmpty()) kw.matches(a)
            if (kw.phrase.isNotEmpty()) assertFalse(kw.matches(""))
        }
        assertEquals("norm properties: $bad", 0, bad.size)
    }

    /** A keyword line with a long run of combining marks or a 10 000-character title stays fast and does not throw. */
    @Test fun longMarkRunsAndLongTitlesAreBounded() {
        val t0 = System.nanoTime()
        val marks = "\u0301\u0323\u0302".repeat(30000)
        for (base in listOf("a", "d", "ạ", "한", "ก")) {
            val s = base + marks
            val a = JsonFilter.norm(s); assertEquals(a, JsonFilter.norm(a))
            JsonFilter.Kw(s).matches(a); JsonFilter.Kw("=$s !$s").matches(a)
        }
        val big = StringBuilder(); while (big.length < 10_000) big.append(form(pick(words))).append(' ')
        val title = JsonFilter.norm(big.toString())
        assertTrue(title.isNotEmpty())
        assertTrue("took ${(System.nanoTime() - t0) / 1_000_000} ms", (System.nanoTime() - t0) < com.ytfocus.app.Slow.ms(60_000) * 1_000_000L)
    }

    private val seps2 = listOf("\n", "\r\n", "\r", "\u2028", "\u2029", "\u0085", "\u000B", "\u000C")
    private fun hasLineSep(l: String) = l.any { it == '\n' || it == '\r' || it == '\u2028' || it == '\u2029' || it == '\u0085' || it == '\u000B' || it == '\u000C' }

    @Test fun keywordBoxLimitsAndIdempotence() {
        val bad = ArrayList<String>()
        val counts = listOf(0, 1, 2, 1999, 2000, 2001, 2600)
        for (i in 0 until maxOf(1, n / 30)) {
            val lines = pick(counts) + (if (rnd.nextInt(4) == 0) rnd.nextInt(50) else 0)
            val sb = StringBuilder()
            for (j in 0 until lines) {
                val kind = rnd.nextInt(8)
                val line = when (kind) {
                    0 -> ""
                    1 -> " \u00A0\u200B "
                    2 -> (0 until 70).joinToString("") { form(pick(words)) }            // longer than 200 code points
                    3 -> "🎮".repeat(150 + rnd.nextInt(120))                             // surrogate pairs across the cut
                    4 -> "Tiếng Việt $j"
                    else -> form(pick(words)) + pick(listOf("", " ", "\u200B"))
                }
                sb.append(line).append(pick(seps2))
            }
            val s = sb.toString()
            val ls = KeywordText.lines(s)
            if (ls.size > KeywordText.MAX_LINES) bad.add("too many lines ${ls.size}")
            for (l in ls) {
                if (l.isEmpty() || hasLineSep(l)) bad.add("bad line ${l.take(20).map { it.code.toString(16) }}")
                if (l.codePointCount(0, l.length) > KeywordText.MAX_LINE_CHARS) bad.add("long line ${l.length}")
                if (l.last().isHighSurrogate()) bad.add("cut surrogate pair")
            }
            val c = KeywordText.clamp(s)
            if (KeywordText.lines(c) != ls) bad.add("lines(clamp(s)) != lines(s)")
            if (KeywordText.clamp(c) != c) bad.add("clamp not idempotent")
            if (KeywordText.overLimit(c)) bad.add("overLimit(clamp) is true")
            val dd = KeywordText.dedupe(ls)
            if (KeywordText.dedupe(dd) != dd || dd.map { it.lowercase() }.toSet().size != dd.size) bad.add("dedupe")
            // every kept line builds a Kw without throwing
            for (l in ls) JsonFilter.Kw(l).phrase
            if (bad.size > 10) break
        }
        assertEquals("keyword box: ${bad.take(10)}", 0, bad.size)
    }

    @Test fun twoThousandLinesExactBoundary() {
        val text2000 = (1..2000).joinToString("\n") { "từ khoá $it" }
        assertEquals(2000, KeywordText.lines(text2000).size)
        assertFalse(KeywordText.overLimit(text2000))
        val text2001 = text2000 + "\nthừa"
        assertEquals(2000, KeywordText.lines(text2001).size)
        assertTrue(KeywordText.overLimit(text2001))
        assertEquals("từ khoá 2000", KeywordText.lines(text2001).last())
        val line200 = "đ".repeat(200); val line201 = "đ".repeat(201)
        assertEquals(listOf(line200), KeywordText.lines(line200)); assertFalse(KeywordText.overLimit(line200))
        assertEquals(listOf(line200), KeywordText.lines(line201)); assertTrue(KeywordText.overLimit(line201))
    }

    /** Writes the strings above for tools/fuzz/ime-vi-compare.js (JS replay). Runs last by name; the dump is rebuilt here so it does not depend on test order. */
    @Test fun zzDumpForJsReplay() {
        val out = StringBuilder("[")
        var cnt = 0
        fun esc(s: String) = buildString { append('"'); for (c in s) when { c == '"' -> append("\\\""); c == '\\' -> append("\\\\"); c in ' '..'~' -> append(c); else -> append("\\u%04x".format(c.code)) }; append('"') }
        for (i in 0 until n) {
            val r = genRow()
            val kw = JsonFilter.Kw(r.kwLine)
            val res = if (kw.phrase.isEmpty()) -1 else if (kw.matches(r.title)) 1 else 0
            if (cnt++ > 0) out.append(','); out.append('[').append(esc(r.kwLine)).append(',').append(esc(r.title)).append(',').append(res).append(']')
        }
        File("build/ime-vi-corpus.json").writeText(out.append("]").toString())
        val nrm = StringBuilder("["); var m = 0
        for (i in 0 until n) {
            val len = 1 + rnd.nextInt(12)
            val s = (0 until len).joinToString("") { pick(alphabet) }.replace("\uD800", "").replace("\uDC00", "")   // JSON text cannot carry lone surrogates
            if (m++ > 0) nrm.append(','); nrm.append('[').append(esc(s)).append(',').append(esc(JsonFilter.norm(s))).append(']')
        }
        File("build/ime-vi-norm.json").writeText(nrm.append("]").toString())
        println("IMEVI corpus=$cnt norm=$m")
        assertTrue(cnt > 0)
    }
}
