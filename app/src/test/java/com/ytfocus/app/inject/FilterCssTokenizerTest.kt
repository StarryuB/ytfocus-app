package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random

/**
 * lane/fuzz-list-r5. cssOk tokenizer (strings, url(), escapes, comments), matchesEverything without the exponential regex, selectorsJson shape.
 * SYNTHETIC input, NOT run (gradle paused). Differential tests compare with a copy of the old regex implementation (OldCss below).
 */
class FilterCssTokenizerTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun withCss(t: String) = org.json.JSONObject(base).also { it.put("css", it.getString("css") + "\n" + t) }.toString()
    private fun accepts(t: String) = FilterList.parse(withCss(t)) != null

    /** The implementation before the tokenizer, kept here as the oracle (regexes and all). Only fed short inputs: its NOT_OR_ATTR backtracks exponentially. */
    private object OldCss {
        private val EVERYTHING = Regex("^(\\*|html|body|head|:root|ytd-app|ytm-app|ytd-page-manager)$", RegexOption.IGNORE_CASE)
        private val GENERIC = Regex("^(div|span|a|p|li|ul|ol|img|section|main|header|footer|nav|button|input|svg|path)$", RegexOption.IGNORE_CASE)
        private val COMMENT = Regex("/\\*[\\s\\S]*?\\*/")
        private val RULE_PRELUDE = Regex("([^{}]+)\\{")
        private val NOT_OR_ATTR = Regex("(:not\\([^)]*\\)|\\[[^\\]]*\\]|:[a-zA-Z-]+(\\([^)]*\\))?)+$")
        private fun matchesEverything(sel: String): Boolean {
            if (EVERYTHING.matches(sel)) return true
            val last = sel.split(Regex("[\\s>+~]+")).lastOrNull { it.isNotEmpty() } ?: return false
            val core = last.replace(NOT_OR_ATTR, "")
            val segs = sel.split(Regex("[\\s>+~]+")).filter { it.isNotEmpty() }   /* the GENERIC_TAG rule of FilterList (bare tags only hide most of the page) */
            return core.isNotEmpty() && core != last && EVERYTHING.matches(core) || (core.isEmpty() && last.startsWith(":")) || EVERYTHING.matches(last) ||
                (segs.isNotEmpty() && segs.all { GENERIC.matches(it) || EVERYTHING.matches(it) })
        }
        fun rejects(css: String): Boolean {
            val bare = COMMENT.replace(css, " ")
            for (m in RULE_PRELUDE.findAll(bare)) {
                val pre = m.groupValues[1].trim()
                if (pre.startsWith("@")) continue
                if (pre.split(',').any { matchesEverything(it.trim()) }) return true
            }
            return false
        }
    }

    // ---------------- quoted braces must not confuse the scan
    @Test fun quotedBracesDoNotHideAMatchEverythingRule() {
        for (c in listOf("a{content:\"{\"}*{display:none}", "a{content:\"}\"}*{display:none}", "x{b:\"{ \"} html{display:none}",
            "a{content:'{'}*{display:none}", "a{content:'}'}body{display:none}", "a{b:url(\"}\")}*{display:none}", "a{b:url(})}*{display:none}", "a{b:url( '{' )}html{x:y}"))
            assertFalse("'$c'", accepts(c))
    }
    @Test fun aQuotedBraceInsideALegitimateRuleIsAccepted() {
        assertTrue(accepts("ytd-thing[title=\"{x}\"]{display:none}"))
        assertTrue(accepts("ytd-thing::after{content:\"}{\"}"))
        assertTrue(accepts("ytd-thing{background:url(data:image/png;base64,AAA{}BBB)}"))
    }
    @Test fun anUnterminatedStringEndsAtTheNewline() {
        assertFalse(accepts("a{content:\"x\n}*{display:none}"))
        assertFalse(accepts("a{content:'unterminated"+"\n}html{x:y}"))
    }
    @Test fun escapesInAPreludeAreDecoded() {
        for (c in listOf("\\2a{display:none}", "h\\74ml{display:none}", "\\68 tml{display:none}", "\\62ody{x:y}", "a,\\2a {x:y}", "\\000068tml{x:y}", "ht\\ml{x:y}"))
            assertFalse("'$c'", accepts(c))
        assertTrue(accepts("ytd-th\\69ng{display:none}"))
    }

    // ---------------- pinned behaviour (the cases from the review)
    @Test fun pinnedRejections() {
        for (c in listOf("@media print{*{display:none}}", "@font-face{a:b}*{}", "*/*x*/{}", "a,/*c*/*{}", "}*{}", "a{}*{}", "/* *{display:none}",
            "a{}\n*\n{}", "a{b:c}  body  {x:y}", "html>body{x:y}", "a b *{x:y}", "body:not(.x){x:y}", "html[lang]{x:y}", ":root{x:y}", "*:not(a):not(b){x:y}", "a{} :hover{x:y}"))
            assertFalse("'$c'", accepts(c))
    }
    @Test fun pinnedAcceptances() {
        for (c in listOf("ytd-x{display:none}", "ytd-x,ytd-y{display:none}", "@media print{ytd-x{display:none}}", "/* *{display:none} */ ytd-x{a:b}", "ytd-x:not(.a){a:b}", "ytd-x a{color:red}", "ytd-x /* body */ {a:b}"))
            assertTrue("'$c'", accepts(c))
    }
    @Test fun anUnterminatedCommentOpenerKeepsItsTextAndIsRejectedWhenItHidesAMatchEverything() {
        assertFalse(accepts("/* *{display:none}"))
        assertTrue(accepts("/* ytd-x{display:none}"))
    }

    // ---------------- matchesEverything: exponential backtracking
    @Test fun repeatedNotGroupsAreFast() {
        for (k in listOf(20, 40, 200, 2000)) {
            val sel = "html" + ":not(a)".repeat(k) + "x"
            val t0 = System.nanoTime()
            val ok = accepts("$sel{display:none}")
            val ms = (System.nanoTime() - t0) / 1_000_000
            assertTrue(ok); assertTrue("$k groups took $ms ms", ms < com.ytfocus.app.Slow.ms(2_000) + k)  /* exponential backtracking at k=40 would take hours, so a loose bound still catches it; 100 ms was flaky under load */
        }
    }
    @Test fun repeatedAttributeAndPseudoGroupsAreFast() {
        val t0 = System.nanoTime()
        accepts("ytd-x" + "[a]:b(c)".repeat(3000) + "{x:y}")
        accepts("ytd-x" + ":not(".repeat(5000) + "{x:y}")
        accepts("ytd-x" + "[".repeat(5000) + "{x:y}")
        assertTrue((System.nanoTime() - t0) / 1_000_000 < com.ytfocus.app.Slow.ms(3_000))
    }
    @Test fun threeHundredFiftyKilobytesOfOpenersIsLinear() {
        val t0 = System.nanoTime()
        accepts("ytd-x" + ":not(".repeat(70_000) + "{x:y}")
        accepts("ytd-x" + "[a".repeat(120_000) + "{x:y}")
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertTrue("took $ms ms", ms < com.ytfocus.app.Slow.ms(4_000))
    }
    @Test fun trailingGroupsStartMatchesTheOldRegexOnShortInputs() {
        val old = Regex("(:not\\([^)]*\\)|\\[[^\\]]*\\]|:[a-zA-Z-]+(\\([^)]*\\))?)+$")
        val parts = listOf("html", "a", ":not(", ")", ":hover", "[x]", "[", "]", "(", ":", "-", "::", ":a(b)", ".c", "*", "#i")
        val r = Random(21)
        repeat(30_000) {
            val s = (0 until 1 + r.nextInt(7)).joinToString("") { parts[r.nextInt(parts.size)] }
            val m = old.find(s)
            val expected = if (m == null) s.length else m.range.first
            assertEquals("'$s'", expected, FilterList.trailingGroupsStart(s))
        }
    }

    // ---------------- differential against the old implementation on text with no strings, url() or escapes
    @Test fun sameVerdictAsTheOldRegexesOnRandomRulesWithoutStringsUrlsOrEscapes() {
        val toks = listOf("a", "b", "html", "body", "*", ",", " ", ">", "+", "~", ":not(a)", ":hover", "[x]", "{", "}", ";", "x:y", "/*", "*/", "/*c*/", "@media p", "\n", "head", ":root", ".k", "#i", ":a(b)", "ytd-app")
        val r = Random(4)
        var disagreements = 0
        repeat(15_000) {
            val css = (0 until 1 + r.nextInt(14)).joinToString("") { toks[r.nextInt(toks.size)] }
            val expectedReject = OldCss.rejects(css)
            val got = FilterList.cssPreludes(css).filterNot { it.startsWith("@") }.any { p -> p.split(',').any { FilterList.matchesEverything(it.trim()) } }
            if (expectedReject != got) { disagreements++; fail("old=$expectedReject new=$got for: ${css.replace("\n", "\\n")}") }
        }
        assertEquals(0, disagreements)
    }

    // ---------------- critique 9 E1/E2: escapes in at-keywords and function names, explicit differential cases
    @Test fun escapedImportAndRemoteUrlAreRejected() {
        for (c in listOf("@\\69mport \"//x\";", "a{background:\\75rl(//evil/x)}", "a{background:u\\72l(//evil/x)}", "@\\000069mport url(x);",
            "a{b:url(\\2f\\2f evil/x)}", "a{b:u\\72l( \"https://evil/x\")}", "a{width:expr\\65ssion(alert(1))}", "a{b:\\55RL(//evil)}", "@\\49MPORT 'x';"))
            assertFalse("'$c'", accepts(c))
    }
    @Test fun escapesThatAreNotDangerousAreStillAccepted() {
        assertTrue(accepts("ytd-th\\69ng{display:none}"))
        assertTrue(accepts("ytd-x{background:u\\72l(data:image/png;base64,AAAA)}"))
        assertTrue(accepts("ytd-x{content:\"\\\\69mport\"}"))
    }
    @Test fun decodeCssEscapesCases() {
        assertEquals("@import", FilterList.decodeCssEscapes("@\\69mport")); assertEquals("url(", FilterList.decodeCssEscapes("u\\72l("))
        assertEquals("ab", FilterList.decodeCssEscapes("a\\\nb")); assertEquals("x", FilterList.decodeCssEscapes("\\x")); assertEquals("i", FilterList.decodeCssEscapes("\\69 "))
        assertEquals("plain", FilterList.decodeCssEscapes("plain")); assertEquals("", FilterList.decodeCssEscapes("\\"))
        assertEquals("\uFFFD", FilterList.decodeCssEscapes("\\0")); assertEquals("\uFFFD", FilterList.decodeCssEscapes("\\110000"))
    }
    @Test fun decodeIsLinearOnHugeEscapeRuns() { val s = "\\".repeat(300_000) + "a"; assertTrue(FilterList.decodeCssEscapes(s).isNotEmpty()) }
    @Test fun explicitDifferentialAgainstTheOldRegex() {
        val old = Regex("(:not\\([^)]*\\)|\\[[^\\]]*\\]|:[a-zA-Z-]+(\\([^)]*\\))?)+$")
        for (s in listOf(":not(a):hover", "html:not(.x)", "a[b]c", ":is(:not(a))", "*:not(")) {
            val m = old.find(s); val expected = if (m == null) s.length else m.range.first
            assertEquals("trailingGroupsStart '$s'", expected, FilterList.trailingGroupsStart(s))
            val css = s + "{x:y}"
            assertEquals("verdict '$css'", OldCss.rejects(css), FilterList.cssPreludes(css).filterNot { it.startsWith("@") }.any { p -> p.split(',').any { FilterList.matchesEverything(it.trim()) } })
        }
    }
    @Test fun anUnclosedCommentOpenerPinned() {
        /* an unclosed comment swallows the rest in a browser, so what follows would never apply (harmless); the list keeps the old, stricter rule and rejects when the text after the opener would hide everything */
        assertFalse(accepts("/* *{display:none}"))
        assertTrue(accepts("/* ytd-x{display:none}"))
        assertTrue(accepts("ytd-x{a:b} /* unclosed"))
    }

    // ---------------- selectorsJson shape
    private fun obj() = org.json.JSONObject(base)
    @Test fun aMissingNullOrWronglyTypedRequiredGroupIsRejected() {
        for (k in FilterList.REQUIRED) {
            for (v in listOf<Any?>(null, "x", 5, org.json.JSONObject(), org.json.JSONArray(), org.json.JSONObject.NULL, org.json.JSONArray().put(JSONNULL), org.json.JSONArray().put(5), org.json.JSONArray().put(org.json.JSONArray()))) {
                val o = obj(); val s = o.getJSONObject("selectors")
                if (v == null) s.remove(k) else s.put(k, v)
                assertNull("$k=$v", FilterList.parse(o.toString()))
            }
        }
        assertNull(FilterList.parse(obj().also { it.remove("selectors") }.toString()))
        assertNull(FilterList.parse(obj().also { it.put("selectors", "x") }.toString()))
        assertNull(FilterList.parse(obj().also { it.put("selectors", org.json.JSONArray()) }.toString()))
    }
    private val JSONNULL = org.json.JSONObject.NULL
    @Test fun noClosingScriptTagInTheInjectedTextForAnyGroupValue() {
        for (k in FilterList.REQUIRED) for (v in listOf("a</script>b", "a</SCRIPT >", "<!--<script>", "a<b")) {
            val o = obj(); o.getJSONObject("selectors").getJSONArray(k).put(v)
            val l = FilterList.parse(o.toString())
            if (l != null) { assertFalse(l.selectorsJson.contains("</script", true)); assertFalse(l.selectorsJson.contains("<")) }
        }
    }
    @Test fun unknownSelectorKeysAreDropped_pin() {
        val o = obj(); o.getJSONObject("selectors").put("futureGroup", org.json.JSONArray().put("ytd-x")).put("alsoNew", "whatever")
        val l = FilterList.parse(o.toString())!!
        val keys = org.json.JSONObject(l.selectorsJson).keys().asSequence().toSet()
        /* REQUIRED, plus the optional groups the list itself carries: commentText is a selector group injection.js reads (it kept
           its own copy before, so the group never reached the page) and events is the SPA event-name object. A key nobody
           validates is still dropped, which is the point of this test. */
        val sel = o.getJSONObject("selectors")
        val expected = FilterList.REQUIRED.toSet() +
            FilterList.OPTIONAL_SELECTOR_KEYS.filter { sel.has(it) }.toSet() +
            (if (sel.has("events")) setOf("events") else emptySet())
        assertEquals(expected, keys)
        assertFalse(keys.contains("futureGroup")); assertFalse(keys.contains("alsoNew"))
    }
}
