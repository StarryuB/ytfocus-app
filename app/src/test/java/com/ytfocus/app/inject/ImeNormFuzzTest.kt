package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.text.Normalizer
import java.util.Random

/**
 * lane/fuzz-ime-vi. Seeded fuzz (3000 cases, plain JVM, SYNTHETIC strings) of JsonFilter.norm, the accent folding both keyword layers share with injection.js.
 * Alphabet: Vietnamese NFC and NFD, d-stroke, stacked combining marks, Turkish dotted I, full-width and circled forms, ligatures, Hangul and Indic (marks kept),
 * Hebrew and Arabic (RTL), emoji ZWJ and flags and skin tones, format characters, NBSP and ideographic space, lone surrogates, NUL, BOM.
 * Properties: 1 never throws; 2 norm is idempotent; 3 NFC and NFD of the input give the same result; 4 the result has no leading or trailing
 * Unicode space and no run of two spaces; 5 a 400-part line finishes in time. Also dumps (input, norm) as \\u escapes to app/build/ime-norm-corpus.json so
 * tools/fuzz/imenorm.js can replay the same corpus through injection.js norm (property 6: Kotlin and JS agree).
 * Expected result when this was written: NO failure found. That came from a Java replica of norm (same java.util.regex and java.text.Normalizer calls, Kotlin trim
 * replaced by an isWhitespace/isSpaceChar trim) run over 3000 cases of a similar generator plus node over injection.js: 0 thrown, 0 non-idempotent,
 * 0 Kotlin/JS differences. This Kotlin test itself is NOT compiled or run.
 */
class ImeNormFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val parts = listOf("nhạc", "Việt", "Nam", "đẹp", "Đồng", "bằng", "sông", "Cửu", "Long", "ệ", "ặ", "ữ", "game", "NBA", "tin tức", "bóng đá", "Hà Nội", "ĐÀ NẴNG", "học",
        "İstanbul", "ISPARTA", "ışık", "ǅ", "ﬁ", "Ａｂｃ", "①", "𝐇𝐢", "한글", "ก", "नमस्ते", "שלום", "مرحبا", "עברית", "👨\u200D👩\u200D👧", "🏳\uFE0F\u200D🌈", "👍🏽", "🇻🇳",
        "\u0301", "\u0323\u0302", "\u200B", "\u200E", "\u202E", "\u00A0", "\u3000", "\t", "\n", " ", "e\u0301", "o\u031B\u0301", "A\u030A", "Å", "ǰ", "ß", "ŉ", "ǆ", "ꙮ",
        "ᄀ\u1161", "가", "\uD800", "\uDC00", "\u0000", "\uFEFF", "!", "=", "^")
    private fun esc(s: String) = "\"" + s.map { "\\u%04x".format(it.code) }.joinToString("") + "\""
    private fun isSp(c: Char) = Character.isWhitespace(c) || Character.isSpaceChar(c)

    @Test fun normIsTotalIdempotentAndFormIndependent() {
        val r = Random(20261207L)
        val fails = ArrayList<String>(); val dump = StringBuilder("[")
        for (i in 0 until 3000) {
            val n = if (i >= 2900) 400 else 1 + r.nextInt(8)
            var s = (0 until n).joinToString("") { parts[r.nextInt(parts.size)] }
            if (r.nextInt(4) == 0) s = Normalizer.normalize(s, Normalizer.Form.NFD)
            val t0 = System.nanoTime()
            val a = try { JsonFilter.norm(s) } catch (e: Throwable) { fails.add("throws $e on ${esc(s).take(120)}"); continue }
            val ms = (System.nanoTime() - t0) / 1_000_000
            if (ms > com.ytfocus.app.Slow.ms(500)) fails.add("slow ${ms} ms on a ${s.length}-char input")
            if (JsonFilter.norm(a) != a) fails.add("not idempotent: ${esc(s).take(100)} -> ${esc(a).take(100)}")
            val nfc = JsonFilter.norm(Normalizer.normalize(s, Normalizer.Form.NFC)); val nfd = JsonFilter.norm(Normalizer.normalize(s, Normalizer.Form.NFD))
            if (nfc != nfd) fails.add("NFC/NFD differ: ${esc(s).take(100)}")
            if (a.isNotEmpty() && (isSp(a.first()) || isSp(a.last()))) fails.add("untrimmed: ${esc(a).take(80)}")
            if (a.contains("  ")) fails.add("double space: ${esc(a).take(80)}")
            dump.append(if (i > 0) "," else "").append("[").append(esc(s)).append(",").append(esc(a)).append("]")
        }
        dump.append("]")
        try { File("build").mkdirs(); File("build/ime-norm-corpus.json").writeText(dump.toString()) } catch (_: Exception) {}
        assertTrue("${fails.size} failures, first: ${fails.take(8)}", fails.isEmpty())
    }
}
