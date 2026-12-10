package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/fuzz-ytf. JsonFilter / EmbeddedJson / JsLiteral fuzz, in its own file (JsonRobustTest and the json-shelf lane stay untouched).
 * SYNTHETIC input. Written from reading the code, NOT yet run (gradle paused). Tests named *_regression are expected to pass today.
 * RED by reading: (1) Android's org.json throws on a non-finite number (1e999), so ONE such number anywhere makes process() return the
 * text unfiltered (the JVM json.org lib does the same through testValidity); (2) JsLiteral.decode("\u{-1}") throws IllegalArgumentException
 * and accepts non-ASCII digits as hex; (3) EmbeddedJson scans quadratically on many mentions or many unterminated assignments.
 */
class JsonFuzzTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword")))
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun doc(items: String, extra: String = "") = """{$extra"contents":[$items]}"""

    // ---------------- JsonFilter.process
    @Test fun nonFiniteNumberDoesNotSwitchTheFilterOff() {
        cfg()
        for (n in listOf("1e999", "-1e999", "9".repeat(400) + ".5e5000")) {
            val s = doc(vr("badword clip") + "," + vr("fine"), "\"n\":$n,")
            val out = JsonFilter.process(s)
            assertFalse("a '$n' next to the data must not make the blocked title survive", out.contains("badword"))
            assertTrue(out.contains("fine"))
        }
    }
    @Test fun nonFiniteNumberInsideAStringIsNotTouched_regression() {
        cfg()
        val s = doc(vr("1e999 fine"))
        assertSame(s, JsonFilter.process(s))
    }
    @Test fun nonFiniteNumberInsideAnArray() {
        cfg()
        val out = JsonFilter.process(doc(vr("badword") + "," + vr("ok"), "\"a\":[1,2,1e400,3],"))
        assertFalse(out.contains("badword"))
    }
    @Test fun nestingJustUnderTheParserLimitStillFilters_regression() {
        cfg()
        val d = 100
        val s = "{\"w\":".repeat(d) + doc(vr("badword") + "," + vr("ok")) + "}".repeat(d)
        val out = JsonFilter.process(s)
        assertFalse(out.contains("badword")); assertTrue(out.contains("\"ok\""))
    }
    @Test fun nestingAcrossTheDepthLimitsNeverThrows_regression() {
        cfg()
        for (d in listOf(13, 15, 64, 65, 200, 600, 1500)) {
            val s = "{\"w\":".repeat(d) + doc(vr("badword")) + "}".repeat(d)
            assertNotNull("depth $d", JsonFilter.process(s))
        }
    }
    @Test fun loneSurrogatesNeverThrowAndKeepTheOtherItems_regression() {
        cfg()
        val s = doc(vr("a\\ud800b badword") + "," + vr("lone \\udc00 title") + "," + vr("ok"))
        val out = JsonFilter.process(s)
        assertFalse(out.contains("badword")); assertTrue(out.contains("lone")); assertTrue(out.contains("ok"))
        JsonFilter.process(doc(vr("x\\ud800")))
    }
    @Test fun surrogatePairBetweenLettersStillBlocksTheWordAroundIt_regression() {
        cfg()
        val out = JsonFilter.process(doc(vr("clip \\ud83d\\ude00 badword \\ud83d\\ude00") + "," + vr("ok")))
        assertFalse(out.contains("badword"))
    }
    @Test fun fiveMegabyteStringsInTitleAndOtherField_regression() {
        cfg()
        val big = "a".repeat(5_000_000)
        val t0 = System.nanoTime()
        val out = JsonFilter.process("""{"d":"$big","contents":[${vr(big + " badword")},${vr("ok")}]}""")
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertFalse(out.contains("badword")); assertTrue("5 MB took $ms ms", ms < com.ytfocus.app.Slow.ms(10_000))
    }
    @Test fun fiveMegabytesOfMarksAndInvisiblesInATitle() {
        cfg()
        for (unit in listOf("e\\u0301", "\\u200b", "a\\u0300\\u0301")) {
            val t = unit.repeat(900_000)
            val t0 = System.nanoTime()
            val out = JsonFilter.process(doc(vr(t + " badword") + "," + vr("ok")))
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertTrue("unit '$unit' took $ms ms", ms < com.ytfocus.app.Slow.ms(15_000)); assertNotNull(out)
        }
    }
    @Test fun oneMillionElementArrayWithoutBlockedItemsComesBackAsTheSameText() {
        cfg()
        val s = "{\"a\":[" + "1,".repeat(1_000_000) + "1]," + "\"contents\":[" + vr("ok") + "]}"
        val t0 = System.nanoTime(); val out = JsonFilter.process(s); val ms = (System.nanoTime() - t0) / 1_000_000
        assertSame(s, out); assertTrue("1M elements took $ms ms", ms < com.ytfocus.app.Slow.ms(10_000))
    }
    @Test fun twoHundredThousandItemsHalfOfThemBlocked() {
        cfg()
        val n = 200_000
        val sb = StringBuilder("{\"contents\":["); for (i in 0 until n) { if (i > 0) sb.append(','); sb.append(vr(if (i % 2 == 0) "badword $i" else "fine $i")) }
        sb.append("]}")
        val t0 = System.nanoTime(); val out = JsonFilter.process(sb.toString()); val ms = (System.nanoTime() - t0) / 1_000_000
        assertFalse(out.contains("badword")); assertTrue("200k items took $ms ms", ms < com.ytfocus.app.Slow.ms(20_000))
    }
    @Test fun randomMutationsOfARealisticDocNeverThrow_regression() {
        cfg()
        val base = doc(vr("badword a") + "," + vr("fine") + ",{\"continuationItemRenderer\":{\"x\":1}}", "\"continuationItems\":[],\"n\":12345,\"f\":1.5e3,")
        val rnd = Random(20261207)
        repeat(20_000) {
            val m = base.toCharArray(); repeat(1 + rnd.nextInt(5)) { m[rnd.nextInt(m.size)] = "{}[]\",:\\0e-\u0000\uD800x".random(rnd) }
            val s = String(m); assertNotNull(JsonFilter.process(s)); JsonFilter.processInitialData(s); JsonFilter.processPlayer(s)
        }
    }
    private fun String.random(r: Random) = this[r.nextInt(length)]

    // ---------------- EmbeddedJson
    @Test fun manyMentionsWithoutAnAssignmentAreLinear() {
        val html = "ytInitialData ".repeat(150_000)
        val t0 = System.nanoTime()
        assertEquals(-1, EmbeddedJson.firstAssignment(html, "ytInitialData"))
        assertSame(html, EmbeddedJson.rewriteVar(html, "ytInitialData") { it + "x" })
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("2 MB of mentions took $ms ms", ms < com.ytfocus.app.Slow.ms(5_000))
    }
    @Test fun manyUnterminatedAssignmentsAreLinear() {
        val html = "var ytInitialData = {".repeat(40_000)
        val t0 = System.nanoTime()
        assertSame(html, EmbeddedJson.rewriteVar(html, "ytInitialData") { it + "x" })
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("800 KB of unterminated assignments took $ms ms", ms < com.ytfocus.app.Slow.ms(5_000))
    }
    @Test fun braceAndQuoteTrapsInsideStringsAreRespected_regression() {
        val json = """{"a":"}{\"}","b":"\\","c":[1]}"""
        val html = "<script>var ytInitialData = $json;</script>"
        assertEquals(html.replace("\"c\":[1]", "\"c\":[2]"), EmbeddedJson.rewriteVar(html, "ytInitialData") { it.replace("[1]", "[2]") })
    }
    @Test fun wholeIdentifierOnly_regression() {
        val html = "var ytInitialDataLegacy = {\"a\":1}; var myytInitialData = {\"a\":1};"
        assertSame(html, EmbeddedJson.rewriteVar(html, "ytInitialData") { "{}" })
    }
    @Test fun brokenLiteralsLeaveThePageAlone_regression() {
        for (lit in listOf("'\\x7b\\x22a\\x22:1", "'\\u{110000}'", "'\\x7'", "'\\u{}'", "'\\u{zz}'", "'\\u{-1}'", "'\\u{+1}'", "'\\x\uFF11\uFF12'", "'{\"a\":1}\n'", "'\\1{}'")) {
            val html = "var ytInitialData = $lit;"
            assertSame("literal $lit", html, EmbeddedJson.rewriteVar(html, "ytInitialData") { "{}" })
        }
    }

    // ---------------- JsLiteral
    @Test fun negativeOrSignedBraceEscapeIsRefusedNotAThrow() {
        for (e in listOf("\\u{-1}", "\\u{+1}", "\\u{-0}", "\\u{ 1}", "\\u{1 }")) assertNull(e, JsLiteral.decode(e))
    }
    @Test fun nonAsciiDigitsAreNotHex() {
        assertNull(JsLiteral.decode("\\x\uFF11\uFF12")); assertNull(JsLiteral.decode("\\u\u0661\u0662\u0663\u0664")); assertNull(JsLiteral.decode("\\u{\uFF11}"))
    }
    @Test fun roundTripOfEveryBmpCharAndSupplementaryOnes_regression() {
        val sb = StringBuilder(); for (c in 0..0xFFFF) sb.append(c.toChar())
        sb.appendCodePoint(0x1F600).appendCodePoint(0x10FFFF).append('\uD800').append('a').append('\uDC00')
        val s = sb.toString()
        assertEquals(s, JsLiteral.decode(JsLiteral.encode(s)))
    }
    @Test fun randomEscapeSoupNeverThrows() {
        val rnd = Random(99); val alphabet = "\\xu{}0123456789abcdefABCDEFgG-+ \n\r\u2028'\"nrtbfv"
        repeat(50_000) {
            val s = String(CharArray(rnd.nextInt(30)) { alphabet[rnd.nextInt(alphabet.length)] })
            JsLiteral.decode(s)
        }
    }
}
