package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Behavior tests for functions no test names: EmbeddedJson.eqAfter, rewriteAt, rewriteLiteral and KeywordText.trimPad, dedupeSeq.
 * eqAfter, rewriteAt and rewriteLiteral are private: firstAssignment (eqAfter) and rewriteVar (all three) are what apply them.
 * SYNTHETIC data. NOT COMPILED, NOT RUN.
 */
class EmbeddedKeywordFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val n = "ytInitialData"
    private val one2two: (String) -> String = { it.replace("1", "2") }
    private fun lit(json: String) = JsLiteral.encode(json)

    // ---- eqAfter: the '=' must sit within 8 characters of the name
    @Test fun eqAfter_findsTheEqualsWithinEightCharacters() {
        assertEquals(0, EmbeddedJson.firstAssignment("ytInitialData        = {}", n))
    }

    @Test fun eqAfter_givesUpBeyondEightCharacters() {
        assertEquals(-1, EmbeddedJson.firstAssignment("ytInitialData         = {}", n))
    }

    @Test fun eqAfter_takesTheFirstEqualsAndAllowsOtherCharactersBefore() {
        assertEquals(0, EmbeddedJson.firstAssignment("ytInitialData a = {}", n))
        assertEquals("first '=' wins: the next char is '=' not a value", -1, EmbeddedJson.firstAssignment("ytInitialData == {}", n))
    }

    @Test fun eqAfter_doesNotScanTheRestOfThePage() {
        val html = "ytInitialData;" + " ".repeat(50) + "= {}"
        assertEquals(-1, EmbeddedJson.firstAssignment(html, n))
        assertEquals(html, EmbeddedJson.rewriteVar(html, n, one2two))
    }

    // ---- rewriteAt: object assignment
    @Test fun rewriteAt_rewritesTheObjectAndKeepsTheRest() {
        assertEquals("var x=1; ytInitialData = {\"a\":2}; y=1;", EmbeddedJson.rewriteVar("var x=1; ytInitialData = {\"a\":1}; y=1;", n, one2two))
    }

    @Test fun rewriteAt_bracesAndEscapedQuotesInsideStringsDoNotEndTheObject() {
        val html = "ytInitialData = {\"s\":\"}\\\"{\",\"b\":{\"c\":1}};z"
        assertEquals("ytInitialData = {\"s\":\"}\\\"{\",\"b\":{\"c\":2}};z", EmbeddedJson.rewriteVar(html, n, one2two))
    }

    @Test fun rewriteAt_escapesLessThanInTheReplacement() {
        val out = EmbeddedJson.rewriteVar("ytInitialData = {\"t\":1}", n) { "{\"t\":\"<b>\"}" }
        assertEquals("ytInitialData = {\"t\":\"\\u003cb>\"}", out)
    }

    @Test fun rewriteAt_unchangedValueLeavesThePageAndMovesOn() {
        val html = "ytInitialData = {\"a\":0}; ytInitialData = {\"a\":1}"
        assertEquals("ytInitialData = {\"a\":0}; ytInitialData = {\"a\":2}", EmbeddedJson.rewriteVar(html, n, one2two))
    }

    @Test fun rewriteAt_unterminatedObjectIsLeftAloneAndTheNextAssignmentStillWorks() {
        assertEquals("ytInitialData = {\"a\":1", EmbeddedJson.rewriteVar("ytInitialData = {\"a\":1", n, one2two))
        val html = "// ytInitialData = {\nytInitialData = {\"a\":1}"
        assertEquals("// ytInitialData = {\nytInitialData = {\"a\":2}", EmbeddedJson.rewriteVar(html, n, one2two))
    }

    @Test fun rewriteAt_notAnObjectIsLeftAlone() {
        for (h in listOf("ytInitialData = [1]", "ytInitialData = null;", "ytInitialData =", "ytInitialData = 1")) assertEquals(h, EmbeddedJson.rewriteVar(h, n, one2two))
    }

    @Test fun rewriteAt_theRewrittenValueIsNeverScannedAgain() {
        var calls = 0
        val out = EmbeddedJson.rewriteVar("ytInitialData = {\"a\":1}", n) { calls++; "{\"s\":\"ytInitialData = {1}\"}" }
        assertEquals(1, calls)
        assertEquals("ytInitialData = {\"s\":\"ytInitialData = {1}\"}", out)
    }

    // ---- rewriteLiteral: quoted, escaped JSON
    @Test fun rewriteLiteral_rewritesSingleAndDoubleQuotedLiterals() {
        val j = "{\"a\":1}"; val k = "{\"a\":2}"
        assertEquals("ytInitialData = '" + lit(k) + "';", EmbeddedJson.rewriteVar("ytInitialData = '" + lit(j) + "';", n, one2two))
        assertEquals("ytInitialData = \"" + lit(k) + "\";", EmbeddedJson.rewriteVar("ytInitialData = \"" + lit(j) + "\";", n, one2two))
    }

    @Test fun rewriteLiteral_anEscapedQuoteDoesNotEndTheLiteral() {
        val html = "ytInitialData = '\\x7b\\x22a\\x22:\\x22it\\'s\\x22}';"
        val out = EmbeddedJson.rewriteVar(html, n) { it.replace("it", "IT") }
        assertEquals("ytInitialData = '" + lit("{\"a\":\"IT's\"}") + "';", out)
    }

    @Test fun rewriteLiteral_doubtLeavesThePageAsItIs() {
        val bad = listOf(
            "ytInitialData = '{\"a\":1}\n';",
            "ytInitialData = '{\"a\":1}\r';",
            "ytInitialData = '{\"a\":1}",
            "ytInitialData = '[1]';",
            "ytInitialData = '\\x7z{1}';",
        )
        for (h in bad) assertEquals(h, EmbeddedJson.rewriteVar(h, n, one2two))
    }

    @Test fun rewriteLiteral_unchangedAndRewrittenLiteralsMoveOn() {
        val html = "ytInitialData = '" + lit("{\"a\":0}") + "'; ytInitialData = '" + lit("{\"a\":1}") + "'; ytInitialData = '" + lit("{\"a\":1}") + "';"
        val want = "ytInitialData = '" + lit("{\"a\":0}") + "'; ytInitialData = '" + lit("{\"a\":2}") + "'; ytInitialData = '" + lit("{\"a\":2}") + "';"
        assertEquals(want, EmbeddedJson.rewriteVar(html, n, one2two))
    }

    // ---- trimPad
    @Test fun trimPad_trimsBothEndsOfPaddingAndKeepsTheInside() {
        assertEquals("a \u200B b", KeywordText.trimPad("\u200B\uFEFF\u2060 \u00A0a \u200B b\u00A0\u202F\u2007 \u200D"))
    }

    @Test fun trimPad_trimsControlAndFormatCharacters() {
        assertEquals("abc", KeywordText.trimPad("\u0001\u007Fabc\u0000"))
        assertEquals("abc", KeywordText.trimPad("\u00ADabc\u200E"))
    }

    @Test fun trimPad_trimsOneEndAtATime() {
        assertEquals("abc", KeywordText.trimPad("\u200Babc"))
        assertEquals("abc", KeywordText.trimPad("abc\u200B"))
    }

    @Test fun trimPad_paddingOnlyBecomesEmptyAndLettersAreKept() {
        assertEquals("", KeywordText.trimPad(" \u00A0\u200B\uFEFF\u0001"))
        assertEquals("", KeywordText.trimPad(""))
        assertEquals("\u1EBFa\u0301", KeywordText.trimPad(" \u1EBFa\u0301 "))
    }

    // ---- dedupeSeq
    private fun dd(vararg s: String) = KeywordText.dedupeSeq(sequenceOf(*s)).toList()

    @Test fun dedupeSeq_keepsTheFirstSpellingOfEachFoldedKey() {
        assertEquals(listOf("Tieng"), dd("Tieng", "tieng", "TIENG"))
        assertEquals(listOf("\u00E9"), dd("\u00E9", "e\u0301"))
        assertEquals(listOf("Stra\u00DFe"), dd("Stra\u00DFe", "STRASSE"))
        assertEquals(listOf("it's"), dd("it's", "it\u2019s", "it\u2018s", "it\u201Bs", "it\u2032s"))
        assertEquals(listOf("a b"), dd("a b", "a   b", "a\tb"))
        assertEquals(listOf("AB"), dd("AB", "\uFF21\uFF22"))
        assertEquals(listOf("\u03BF\u03B4\u03BF\u03C3"), dd("\u03BF\u03B4\u03BF\u03C3", "\u039F\u0394\u039F\u03A3", "\u03BF\u03B4\u03BF\u03C2"))
        assertEquals(listOf("i"), dd("i", "\u0131"))
    }

    @Test fun dedupeSeq_stillTellsAccentsApart() {
        assertEquals(listOf("tieng", "ti\u1EBFng"), dd("tieng", "ti\u1EBFng", "Ti\u1EBFng"))
    }

    @Test fun dedupeSeq_agreesWithDedupeAndIsLazy() {
        val src = listOf("a", "A", "b", "B", "c", "d")
        assertEquals(KeywordText.dedupe(src), KeywordText.dedupeSeq(src.asSequence()).toList())
        var pulled = 0
        val got = KeywordText.dedupeSeq(src.asSequence().onEach { pulled++ }).take(2).toList()
        assertEquals(listOf("a", "b"), got)
        assertTrue("stops after the second distinct line, pulled=$pulled", pulled <= 3)
    }
}
