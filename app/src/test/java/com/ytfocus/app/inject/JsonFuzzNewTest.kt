package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.util.Random

/**
 * N2 fuzz pass: 5000 malformed bodies through JsonFilter.process.
 *
 * The contract under test is processChecked's own: a body it cannot use comes back byte-identical ("Returns the original
 * text on any failure"), and a body it does rewrite comes back as text that parses. So every case asserts three things:
 * no throwable escapes, the result is non-null text, and either out === input or out parses as JSON. Nothing here may
 * crash the proxy thread, and the whole run must stay under 2 s of filter time.
 */
class JsonFuzzNewTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private val cfg = Config(
        keywords = listOf("nhac", "=game"), hideChannels = listOf("badchan"),
        hideShorts = true, hideMixes = true, hidePlaylist = true
    )

    private fun vid(t: String, ch: String = "Chan A"): String =
        """{"richItemRenderer":{"content":{"videoRenderer":{"videoId":"v1234567890","title":{"runs":[{"text":"$t"}]},""" +
            """"ownerText":{"runs":[{"text":"$ch"}]},"viewCountText":{"simpleText":"1,234 views"}}}}}"""

    private fun baseBody(n: Int = 6): String =
        """{"responseContext":{"visitorData":"Cgt2aXNpdG9y"},"contents":[""" +
            (0 until n).joinToString(",") { vid(if (it % 2 == 0) "Nhạc lofi chill $it" else "calm piano $it") } + "]}"

    private val base = baseBody()

    /* ---------- body generators: one per malformation class ---------- */

    private fun truncated(rnd: Random): String {
        val at = rnd.nextInt(base.length + 1)
        return base.substring(0, at)
    }

    private fun hugeNumber(rnd: Random): String {
        val digits = when (rnd.nextInt(4)) {
            0 -> 320 + rnd.nextInt(200)          // mantissa over 300 digits: org.json refuses it
            1 -> 4 + rnd.nextInt(6)              // exponent of 4+ digits
            2 -> 1 + rnd.nextInt(3)              // small exponent, large mantissa
            else -> 5000                         // one very long number
        }
        val num = when (rnd.nextInt(4)) {
            0 -> "1e" + "9".repeat(digits)
            1 -> "-" + "9".repeat(digits) + ".5e+12"
            2 -> "0." + "0".repeat(digits) + "1e-" + digits
            else -> "9".repeat(digits)
        }
        val card = """{"videoRenderer":{"title":{"runs":[{"text":"calm piano"}]},"videoId":"v1","lengthSeconds":$num}}"""
        return """{"contents":[${vid("Nhạc lofi huge")},$card],"stats":{"n":$num}}"""
    }

    private fun wrongType(rnd: Random): String {
        val shapes = listOf(
            """{"videoRenderer":{"title":123}}""",
            """{"videoRenderer":{"title":null}}""",
            """{"videoRenderer":{"title":{"runs":null}}}""",
            """{"videoRenderer":{"title":{"runs":{}}}}""",
            """{"videoRenderer":{"title":{"runs":[null,1,"x",{},[]]}}}""",
            """{"videoRenderer":{"title":{"simpleText":["a","b"]}}}""",
            """{"videoRenderer":{"title":{"runs":[{"text":{"a":1}}]}}}""",
            """{"videoRenderer":{"ownerText":{"runs":"Chan A"},"title":{"runs":[{"text":"Nhạc lofi"}]}}}""",
            """{"contents":"not an array"}""",
            """{"contents":{"videoRenderer":{"title":{"runs":[{"text":"Nhạc lofi"}]}}}}""",
            """{"continuationItems":[{"continuationItemRenderer":[]},1,"x",null]}""",
            """{"playlistRenderer":{"title":{"runs":[{"text":"Nhạc lofi mix"}]},"videos":[null,7]}}"""
        )
        val pick = shapes[rnd.nextInt(shapes.size)]
        return if (rnd.nextBoolean()) """{"responseContext":{},"contents":[$pick,${vid("calm piano")}]}""" else pick
    }

    /* A proxy sees bytes: invalid UTF-8 reaches the filter either as U+FFFD replacements (strict decoder with REPLACE)
       or as the raw high characters of a lenient one. Both are built here from real byte sequences. */
    private fun brokenUtf8(rnd: Random): String {
        val bad = listOf(
            byteArrayOf(0xC3.toByte(), 0x28),                                  // truncated 2-byte sequence
            byteArrayOf(0xE0.toByte(), 0x80.toByte(), 0x41),                    // overlong 3-byte start
            byteArrayOf(0xED.toByte(), 0xA0.toByte(), 0x80.toByte()),           // UTF-16 surrogate encoded as UTF-8
            byteArrayOf(0xF5.toByte(), 0x80.toByte(), 0x80.toByte(), 0x80.toByte()), // beyond U+10FFFF
            byteArrayOf(0xFF.toByte(), 0xFE.toByte()),                          // not UTF-8 at all
            byteArrayOf(0x80.toByte(), 0xBF.toByte())                           // stray continuation bytes
        )
        val head = """{"contents":[{"videoRenderer":{"title":{"runs":[{"text":""".toByteArray(Charsets.UTF_8)
        val tail = (if (rnd.nextBoolean()) "," + vid("Nhạc lofi") else "") + "]}}]}"
        val out = ByteArrayOutputStream()
        out.write(head)
        out.write('"'.code)
        repeat(1 + rnd.nextInt(4)) { out.write(bad[rnd.nextInt(bad.size)]) }
        out.write("calm piano".toByteArray(Charsets.UTF_8))
        repeat(rnd.nextInt(3)) { out.write(bad[rnd.nextInt(bad.size)]) }
        out.write('"'.code)
        out.write(tail.toByteArray(Charsets.UTF_8))
        val bytes = out.toByteArray()
        return if (rnd.nextBoolean()) String(bytes, Charsets.UTF_8)
        else String(bytes, Charset.forName("ISO-8859-1"))
    }

    private fun structural(rnd: Random): String {
        return when (rnd.nextInt(8)) {
            0 -> "{".repeat(1 + rnd.nextInt(300)) + "\"a\":1" + "}".repeat(rnd.nextInt(300))
            1 -> """{"contents":[${vid("Nhạc lofi")}],"contents":[${vid("calm piano")}]}"""
            2 -> """{"a\u0000b":1,"contents":[${vid("Nhạc lofi")}],"\u0007":2}"""
            3 -> "\uFEFF" + baseBody(3)
            4 -> ")]}'\n" + baseBody(3)
            5 -> """{"contents":[""" + (0 until 40).joinToString(",") { "null" } + "]}"
            6 -> """{"ytInitialData":{"contents":[[[[${vid("Nhạc lofi")}]]]]}}"""
            else -> """{"contents":[{"richSectionRenderer":{"content":{"shelfRenderer":{"content":{"horizontalListRenderer":{"items":[]}}}}}}]}"""
        }
    }

    private val ALPHABET = "{}[]\",:\\ 0e-.nulltrue\u0000\uD800\u202E\n"

    private fun mutated(rnd: Random): String {
        val sb = StringBuilder(base)
        repeat(1 + rnd.nextInt(8)) {
            when (rnd.nextInt(3)) {
                0 -> if (sb.isNotEmpty()) sb.deleteCharAt(rnd.nextInt(sb.length))
                1 -> sb.insert(rnd.nextInt(sb.length + 1), ALPHABET[rnd.nextInt(ALPHABET.length)])
                else -> if (sb.isNotEmpty()) sb.setCharAt(rnd.nextInt(sb.length), ALPHABET[rnd.nextInt(ALPHABET.length)])
            }
        }
        return sb.toString()
    }

    private fun body(i: Int, rnd: Random): String = when (i) {
        in 0 until 1200 -> truncated(rnd)
        in 1200 until 2000 -> hugeNumber(rnd)
        in 2000 until 3000 -> wrongType(rnd)
        in 3000 until 3800 -> brokenUtf8(rnd)
        in 3800 until 4500 -> structural(rnd)
        else -> mutated(rnd)
    }

    /* ---------- assertions ---------- */

    private fun parses(t: String): Boolean {
        try { JSONObject(t); return true } catch (e: Throwable) { }
        try { JSONArray(t); return true } catch (e: Throwable) { }
        val n = try { JsonFilter.neutralizeHugeNumbers(t) } catch (e: Throwable) { null } ?: return false
        return try { JSONObject(n); true } catch (e: Throwable) { false }
    }

    private fun check(label: String, input: String, out: String) {
        assertNotNull("$label: null result", out)
        if (out === input) return
        assertTrue("$label: rewritten output is not JSON (len ${out.length}): ${out.take(160)}", parses(out))
    }

    @Test fun fiveThousandMalformedBodiesNeverCrashAndAlwaysGiveBackJson() {
        FilterConfig.update(cfg)
        val rnd = Random(20261213)
        var rewrites = 0
        var passthrough = 0
        val per = DoubleArray(5000)
        val cat = DoubleArray(6)
        val names = arrayOf("truncated", "huge-number", "wrong-type", "broken-utf8", "structural", "mutated")
        val total0 = System.nanoTime()
        for (i in 0 until 5000) {
            val b = body(i, rnd)
            JsonFilter.resetEmptyStreak()
            val t0 = System.nanoTime()
            val out = JsonFilter.process(b)
            per[i] = (System.nanoTime() - t0) / 1e6
            cat[when (i) { in 0 until 1200 -> 0; in 1200 until 2000 -> 1; in 2000 until 3000 -> 2; in 3000 until 3800 -> 3; in 3800 until 4500 -> 4; else -> 5 }] += per[i]
            check("case $i", b, out)
            if (out === b) passthrough++ else rewrites++
            if (i % 10 == 0) {
                check("case $i initialData", b, JsonFilter.processInitialData(b))
                check("case $i player", b, JsonFilter.processPlayer(b))
            }
        }
        val harnessMs = (System.nanoTime() - total0) / 1e6
        val filterMs = per.sum()
        per.sort()
        println("FUZZ bodies=5000 rewrites=$rewrites passthrough=$passthrough filter=%.0fms harness=%.0fms p50=%.3fms p95=%.3fms max=%.3fms"
            .format(filterMs, harnessMs, per[2500], per[4750], per[4999]))
        println("FUZZ by-class " + names.indices.joinToString(" ") { "%s=%.0fms".format(names[it], cat[it]) })
        assertTrue("no malformed body was rewritten: the rewrite path never ran", rewrites > 0)
        assertTrue("filter time %.0f ms over the 2 s budget".format(filterMs), filterMs < com.ytfocus.app.Slow.ms(2000))
    }

    /** The 1200 truncation cases alone: the common real failure (a response cut mid-flight) must always fail open. */
    @Test fun everyTruncationFailsOpen() {
        FilterConfig.update(cfg)
        val rnd = Random(7)
        for (i in 0 until 1200) {
            val b = base.substring(0, i % (base.length + 1))
            val out = JsonFilter.process(b)
            check("trunc $i", b, out)
            if (b != base) assertEquals("a cut body must come back untouched: $i", b, out)
        }
    }

    /**
     * The "huge number" class is the slowest fuzz class (63% of the 5000-body filter time) because such a body makes
     * org.json refuse the answer and the filter re-scans the text with neutralizeHugeNumbers. No real YouTube answer
     * does that: every captured body in the repo (1898 JSON files under /work/ytf, including all wire captures)
     * has no number outside the double range. This pins it on the fixture corpus, so the day a real capture starts
     * carrying one, the corpus says so instead of the number staying a note in a report.
     */
    @Test fun realBodiesNeverCarryAnOutOfRangeNumber() {
        val dir = java.io.File("../tests/fixtures/json-corpus")
        val files = dir.listFiles()?.filter { it.name.endsWith(".json.gz") }?.sortedBy { it.name } ?: emptyList()
        assertTrue("fixtures missing", files.size >= 10)
        var scanned = 0
        for (f in files) {
            val text = java.util.zip.GZIPInputStream(f.inputStream()).readBytes().toString(Charsets.UTF_8)
            val neutralized = JsonFilter.neutralizeHugeNumbers(text)
            assertNull("${f.name} carries a number the platform parser refuses: ${neutralized?.take(80)}", neutralized)
            scanned++
        }
        println("HUGE-NUMBER real fixtures scanned=$scanned withOutOfRange=0")
    }
}
