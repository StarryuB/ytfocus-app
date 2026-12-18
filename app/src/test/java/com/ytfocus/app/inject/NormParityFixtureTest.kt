package com.ytfocus.app.inject

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * JS (injection.js, real) vs Kotlin (JsonFilter, real). The expectations in the two fixtures were produced by running injection.js in node:
 *   node tests/dom-regression/kotlin-js-norm-parity-fuzz.mjs --emit tests/fixtures
 * tests/fixtures/norm-pairs.tsv      keyword, title, jsMatch 0/1, jsMode (-1 = line dropped), jsNormTitle   (7938 rows: real titles + hard strings)
 * tests/fixtures/norm-codepoints.tsv code point, JsonFilter.norm("a" + cp + "b") expected (every code point whose norm is not just lowercase, plus controls)
 * Strings are UTF-16 code units in hex (4 digits), space separated, "-" = empty. Not run when written (no JVM on the rig): the coordinator runs it.
 * A failure lists the first rows that differ. A difference means the two layers disagree: decide which one is right, then fix the other.
 */
class NormParityFixtureTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun dec(h: String): String {
        if (h == "-") return ""
        val sb = StringBuilder()
        for (u in h.split(' ')) sb.append(u.toInt(16).toChar())
        return sb.toString()
    }
    private fun show(s: String) = s.map { String.format("%04x", it.code) }.joinToString(" ")
    private fun rows(name: String): List<List<String>> =
        File("../tests/fixtures/$name").readLines().filter { it.isNotEmpty() && !it.startsWith("#") }.map { it.split('\t') }

    @Test fun pairsMatchJs() {
        val bad = ArrayList<String>()
        var n = 0
        for (r in rows("norm-pairs.tsv")) {
            n++
            val kw = dec(r[0]); val title = dec(r[1]); val wantMatch = r[2] == "1"; val wantMode = r[3].toInt(); val wantNorm = dec(r[4])
            val k = JsonFilter.Kw(kw)
            val dropped = k.phrase.isEmpty()
            val mode = if (dropped) -1 else when (k.mode) { 0 -> 0; 1 -> 1; else -> 2 }
            val nt = JsonFilter.norm(title)
            /* the page hands every text in both forms; matching the folded text alone would make an accented keyword miss
               on this side and hit on the JS side for scripts whose marks norm() keeps (Thai, Devanagari, Katakana) */
            val got = !dropped && k.matches(title)
            if (mode != wantMode || got != wantMatch || nt != wantNorm)
                bad.add("kw=[${show(kw)}] title=[${show(title)}] mode kt=$mode js=$wantMode match kt=$got js=$wantMatch norm kt=[${show(nt)}] js=[${show(wantNorm)}]")
        }
        assertTrue("$n pairs, ${bad.size} differ from the JS result. First: " + bad.take(20).joinToString("\n  ", "\n  "), n > 7000 && bad.isEmpty())
    }

    @Test fun codePointsNormMatchJs() {
        val bad = ArrayList<String>()
        var n = 0
        for (r in rows("norm-codepoints.tsv")) {
            n++
            val cp = r[0].toInt(16)
            val s = "a" + String(Character.toChars(cp)) + "b"
            val got = JsonFilter.norm(s)
            val want = dec(r[1])
            if (got != want) bad.add("U+${r[0].uppercase()} kt=[${show(got)}] js=[${show(want)}]")
        }
        assertTrue("$n code points, ${bad.size} differ from the JS result. First: " + bad.take(30).joinToString("\n  ", "\n  "), n > 8000 && bad.isEmpty())
    }
}
