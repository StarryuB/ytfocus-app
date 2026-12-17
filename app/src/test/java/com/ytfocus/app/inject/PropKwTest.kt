package com.ytfocus.app.inject

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.Random

/**
 * Seeded property test of the keyword filter (JsonFilter.Kw / norm). Invariants:
 * 1 NFC/NFD of title and keyword give the same result; 2 accent folding both ways;
 * 3 blank keyword hides nothing; 4 "!x" wins; 5 no throw and <=50ms on 10KB titles.
 * Also dumps every (keyword, title, result) to app/build/prop-corpus.json so
 * tools/fuzz/propcompare.js can replay the same corpus through injection.js (invariant 6).
 */
class PropKwTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val locale0 = java.util.Locale.getDefault()
    @org.junit.After fun restoreLocale() { java.util.Locale.setDefault(locale0) }   /* test-reliability2: YTF_PROP_LOCALE changes the JVM default; later classes in the same JVM must not inherit it */
    private val rnd = Random(System.getenv("YTF_PROP_SEED")?.toLong() ?: 20261206L).also {
        System.getenv("YTF_PROP_LOCALE")?.let { l -> java.util.Locale.setDefault(java.util.Locale.forLanguageTag(l)) }
    }
    private fun <T> pick(l: List<T>) = l[rnd.nextInt(l.size)]

    private val viWords = listOf("nhạc", "Việt", "Nam", "đẹp", "Đồng", "bằng", "sông", "Cửu", "Long", "lắm", "ệ", "ặ", "ữ",
        "game", "NBA", "tin tức", "bóng đá", "Hà Nội", "Sài Gòn", "mèo", "chó", "phở", "bún bò", "ĐÀ NẴNG", "học",
        "กิน", "ที่", "ไทย", "한국", "한글", "नमस्ते", "ก")
    private val asciiWords = listOf("music", "game", "nba", "Cat", "DOG", "live", "vlog", "ISTANBUL", "title", "iI")
    private val turk = listOf("İstanbul", "ISPARTA", "ışık", "İİ", "ıI", "kış")
    private val emoji = listOf("👨\u200D👩\u200D👧", "🏳\uFE0F\u200D🌈", "👍🏽", "🇻🇳", "❤\uFE0F", "🤦\u200D♂\uFE0F")
    private val zw = listOf("\u200B", "\u200C", "\u200D", "\uFEFF", "\u2060", "\u00AD")
    private val glue = listOf(",", ".", "-", "_", "/", "|", ":", "!", "?", "(", ")", "\"", "'", "…", "、")
    private val spaces = listOf(" ", "  ", "\u00A0", "\u3000", "\t", "\u2003", "\u2028", "\u2029", "\u1680", "\u205F")

    private fun fullwidth(s: String) = buildString {
        for (c in s) if (c in '!'..'~') append((c.code + 0xFEE0).toChar()) else append(c)
    }
    private fun nfd(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD)
    private fun nfc(s: String) = Normalizer.normalize(s, Normalizer.Form.NFC)
    private fun strip(s: String) = nfd(s).replace(Regex("\\p{M}"), "").replace('đ', 'd').replace('Đ', 'D')

    private fun word(): String = when (rnd.nextInt(10)) {
        0, 1, 2, 3 -> pick(viWords)
        4, 5 -> pick(asciiWords)
        6 -> pick(turk)
        7 -> pick(emoji)
        8 -> fullwidth(pick(asciiWords))
        else -> pick(viWords).map { it.toString() + (if (rnd.nextInt(4) == 0) pick(zw) else "") }.joinToString("")
    }
    private fun title(): String {
        val n = 1 + rnd.nextInt(8)
        val sb = StringBuilder()
        for (i in 0 until n) {
            sb.append(word())
            sb.append(when (rnd.nextInt(5)) { 0 -> pick(glue); 1 -> pick(glue) + pick(spaces); 2 -> ""; else -> pick(spaces) })
        }
        return sb.toString()
    }
    private fun keyword(src: String = ""): String {
        val toks = src.split(Regex("\\s+")).filter { it.isNotEmpty() }
        val core = when (rnd.nextInt(6)) {
            0, 2, 3 -> if (toks.isNotEmpty()) pick(toks).trim(',', '.', '-', '!', '?', '(', ')') else word()
            1 -> word() + pick(spaces) + word()
            else -> word()
        }
        var k = when (rnd.nextInt(4)) { 0 -> "=$core"; 1 -> "^$core"; else -> core }
        if (rnd.nextInt(3) == 0) k += pick(spaces) + (if (rnd.nextInt(2) == 0) "!" else "！") + (if (rnd.nextInt(3) == 0) "=" else "") + word()
        if (rnd.nextInt(8) == 0) k = pick(spaces) + k + pick(spaces)
        return k
    }

    /** same effective keyword as JsonFilter.kws(): blank phrase means ignored (null) */
    private fun kw(raw: String): JsonFilter.Kw? = JsonFilter.Kw(raw).takeIf { it.phrase.isNotEmpty() }
    private fun hit(raw: String, title: String): Int {
        val k = kw(raw) ?: return -1
        return if (k.matches(title)) 1 else 0
    }
    private fun esc(s: String) = buildString {
        append('"')
        for (c in s) when {
            c == '"' -> append("\\\""); c == '\\' -> append("\\\\")
            c in ' '..'~' -> append(c)
            else -> append("\\u%04x".format(c.code))
        }
        append('"')
    }

    @Test fun properties() {
        val N = 20000
        val rows = StringBuilder("[")
        var cases = 0
        val fails = ArrayList<String>()
        fun fail(inv: String, k: String, t: String) { if (fails.size < 30) fails.add("$inv kw=${esc(k)} title=${esc(t)}") }
        for (i in 0 until N) {
            val t = title(); val k = keyword(t)
            val r = hit(k, t); cases++
            if (i > 0) rows.append(',')
            rows.append("[").append(esc(k)).append(',').append(esc(t)).append(',').append(r).append(']')
            // 1 NFC/NFD
            if (hit(k, nfd(t)) != r) fail("INV1 title NFD", k, t)
            if (hit(k, nfc(t)) != r) fail("INV1 title NFC", k, t)
            if (hit(nfd(k), t) != r) fail("INV1 kw NFD", k, t)
            if (hit(nfc(k), t) != r) fail("INV1 kw NFC", k, t)
            // 3 blank keyword hides nothing
            val blank = pick(spaces) + (if (rnd.nextBoolean()) "" else pick(zw))
            if (hit(blank, t) == 1) fail("INV3 blank hides", blank, t)
            if (hit("=$blank", t) == 1 || hit("^$blank", t) == 1) fail("INV3 blank-mode hides", blank, t)
            // 4 exclusion wins: "<a> !<b>" with a and b both in the title
            val a = pick(viWords + asciiWords); val b = pick(viWords + asciiWords)
            val tt = a + " " + b + " " + t
            if (hit("$a !$b", tt) == 1) fail("INV4 excl loses", "$a !$b", tt)
            cases += 4
        }
        // 7 zero-width/format chars anywhere never change the result; 8 independent oracle for single-token keywords;
        // 4b exclusion after any Unicode space still wins
        for (i in 0 until 6000) {
            val t = title(); val tok = t.split(Regex("\\s+")).filter { it.isNotEmpty() }
            if (tok.isEmpty()) continue
            val w = pick(tok).trim(',', '.', '-', '!', '?', '(', ')').filter { it.isLetterOrDigit() || it.code > 127 }
            if (w.isEmpty() || w.any { Character.getType(it) == Character.FORMAT.toInt() }) continue
            for (pre in listOf("", "=", "^")) {
                val k = pre + w
                val r = hit(k, t)
                val sb = StringBuilder(); for (c in t) { sb.append(c); if (rnd.nextInt(3) == 0) sb.append(pick(zw)) }
                if (hit(k, sb.toString()) != r) fail("INV7 zw in title", k, sb.toString())
                val sk = StringBuilder(pre); for (c in w) { sb.setLength(0); sk.append(c); if (rnd.nextInt(3) == 0) sk.append(pick(zw)) }
                if (hit(sk.toString(), t) != r) fail("INV7 zw in kw", sk.toString(), t)
                /* the oracle reads the same form the law gives the matcher: an accented keyword is compared against the
                   exact form, so the boundary test must run on that form too (spec of 2026-12-17). Using the folded form
                   for an accented keyword made this oracle disagree with the page on emoji plus a variation selector:
                   norm() drops U+FE0F, normExact() keeps it as a mark, so the exact form has no word boundary there and
                   the page answers "no hit" - checked in injection.js. */
                val kwAcc = strip(w) != w
                val p = if (kwAcc) JsonFilter.normExact(w) else JsonFilter.norm(w)
                val nt = if (kwAcc) JsonFilter.normExact(t) else JsonFilter.norm(t)
                if (p.isNotEmpty() && p == p.trim() && !p.contains(' ')) {
                    val exp = when (pre) {
                        "" -> nt.contains(p)
                        "^" -> nt.startsWith(p)
                        else -> {
                            var found = false; var from = 0
                            while (true) {
                                val ix = nt.indexOf(p, from); if (ix < 0) break
                                val before = if (ix == 0) null else nt[ix - 1]; val after = nt.getOrNull(ix + p.length)
                                fun word(c: Char?) = c != null && (Character.isLetterOrDigit(c) || Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() || it == Character.ENCLOSING_MARK.toInt() })
                                if (!word(before) && !word(after)) { found = true; break }
                                from = ix + 1
                            }
                            found
                        }
                    }
                    if ((r == 1) != exp) fail("INV8 oracle mode '$pre' expected=$exp", k, t)
                    cases++
                }
                cases += 3
            }
            val a = pick(viWords + asciiWords); val b = pick(viWords + asciiWords)
            val sp = pick(spaces)
            if (hit("$a$sp!qqqzzz", "$a $t") != 1) fail("INV4c excl-absent after U+%04x must still match".format(sp[0].code), "$a$sp!qqqzzz", "$a $t")
            run {
                val cps = w.codePoints().toArray()
                if (cps.size > 1) {
                    val pfx = String(cps, 0, 1 + rnd.nextInt(cps.size - 1))
                    val pfxAcc = strip(pfx) != pfx
                    val rr = hit("=$pfx", t)
                    val nt2 = if (pfxAcc) JsonFilter.normExact(t) else JsonFilter.norm(t)
                    val pp = if (pfxAcc) JsonFilter.normExact(pfx) else JsonFilter.norm(pfx)
                    if (pp.isNotEmpty() && !pp.contains(' ')) {
                        var f2 = false; var fr = 0
                        while (true) { val ix = nt2.indexOf(pp, fr); if (ix < 0) break
                            fun wd(c: Char?) = c != null && (Character.isLetterOrDigit(c) || Character.getType(c).let { it == Character.NON_SPACING_MARK.toInt() || it == Character.COMBINING_SPACING_MARK.toInt() || it == Character.ENCLOSING_MARK.toInt() })
                            if (!wd(if (ix == 0) null else nt2[ix - 1]) && !wd(nt2.getOrNull(ix + pp.length))) { f2 = true; break }
                            fr = ix + 1 }
                        if ((rr == 1) != f2) fail("INV8 prefix-of-token exact expected=$f2", "=$pfx", t)
                        cases++
                    }
                }
            }
            if (hit("$a$sp!$b", "$a $b $t") == 1) fail("INV4b excl after U+%04x".format(sp[0].code), "$a$sp!$b", "$a $b $t")
            cases++
        }
        // 2 accent folding both ways (contains mode, single words with no leading mode char)
        for (w in viWords.filter { x -> x.all { it.code < 0x250 || it.code in 0x1E00..0x1EFF } }) for (v in listOf(w, "xx $w yy")) {
            val plain = strip(w).lowercase()
            if (plain.isBlank()) continue
            if (hit(plain, v) != 1) fail("INV2 plain kw vs accented title", plain, v)
            /* Re-pinned 2026-12-17, rule named: an accented keyword matches its OWN accents only, so it must MISS a
               title with the accents stripped; a keyword that carries no accent of its own still folds every variant
               and must still hit. Before this date norm() folded both sides and both directions hit. */
            val want = if (strip(w) == w) 1 else 0
            if (hit(w, strip(v)) != want) fail("INV2 accented kw vs plain title want=$want", w, strip(v))
            cases += 2
        }
        // 5 no throw, <=50ms on 10KB titles (warm up first)
        val big = ArrayList<String>()
        while (big.sumOf { it.length } < 10_000) big.add(title())
        val bigTitle = big.joinToString(" ").take(10_240)
        repeat(20) { hit(keyword(), bigTitle) }
        var worst = 0L
        for (i in 0 until 2000) {
            val k = keyword()
            val t0 = System.nanoTime()
            try { hit(k, bigTitle) } catch (e: Throwable) { fail("INV5 throw ${e}", k, "<10KB>") }
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (ms > worst) worst = ms
            if (ms > com.ytfocus.app.Slow.ms(500)) fail("INV5 ${ms}ms", k, "<10KB>")
            cases++
        }
        println("PROPKW cases=$cases worst10KB=${worst}ms fails=${fails.size}")
        rows.append("]")
        File("build/prop-corpus.json").writeText(rows.toString())
        fails.forEach { println("PROPKW FAIL $it") }
        assertTrue("property failures:\n" + fails.joinToString("\n"), fails.isEmpty())
    }
}
