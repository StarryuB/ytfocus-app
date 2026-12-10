package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * Behavior tests for the PageInjector.kt functions no test names: filterEmbedded, nameAt, rawTextTag, scriptEnd, tagEnd. Each test is named after the
 * function it checks. nameAt, tagEnd and rawTextTag are private: headClose (internal) is what applies them, so the inputs are pages whose head-close
 * index changes with each rule. scriptEnd is internal and called directly. filterEmbedded is a private instance method that touches no instance field:
 * it is called on an instance made without the constructor (it needs an Android Context). SYNTHETIC data. NOT COMPILED, NOT RUN.
 */
class PageInjectorFunctionsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun hc(h: String) = PageInjector.headClose(h)

    // ---------------- nameAt ----------------

    @Test fun nameAt_readsLettersDigitsColonUnderscoreAndDashAsOneTagName() {
        /* a name outside HEAD_OK closes the explicit head at its start: the whole name must be read for it to be judged */
        for (t in listOf("link:x", "meta1", "meta_x", "meta-x", "Custom-Style")) {
            val h = "<html><head><$t><meta></head><body>"
            assertEquals(t, h.indexOf("<$t"), hc(h))
        }
    }

    @Test fun nameAt_lowerCasesTheNameSoUpperCaseHeadElementsStayInTheHead() {
        for (t in listOf("META", "Base", "LINK")) {
            val h = "<html><head><$t></head><body>"
            assertEquals(t, h.indexOf("</head>"), hc(h))
        }
    }

    @Test fun nameAt_matchesAnEndTagNameCaseInsensitivelyWhenLeavingNoscript() {
        val h = "<html><head><noscript><b></b></NOSCRIPT><custom></head>"
        assertEquals("after the noscript closed, <custom> closes the head", h.indexOf("<custom"), hc(h))
        val nested = "<html><head><noscript><noscript></noscript><x></noscript><custom></head>"
        assertEquals("nested noscript needs two ends", nested.indexOf("<custom"), hc(nested))
        val inside = "<html><head><noscript><custom></noscript></head>"
        assertEquals("inside noscript nothing closes the head", inside.indexOf("</head>"), hc(inside))
    }

    // ---------------- tagEnd ----------------

    @Test fun tagEnd_skipsAQuotedValueOnlyWhenTheQuoteFollowsAnEqualsSign() {
        val dq = "<html><head><meta content=\"a>b\"><title>t</title></head><body>"
        assertEquals(dq.indexOf("</head>"), hc(dq))
        val sq = "<html><head><meta content='a</head>b'><title>t</title></head><body>"
        assertEquals("a </head> inside a value is data", sq.lastIndexOf("</head>"), hc(sq))
        val ws = "<html><head><meta content = \"a</head>b\"><title>t</title></head><body>"
        assertEquals("whitespace between = and the quote", ws.lastIndexOf("</head>"), hc(ws))
        val ws2 = "<html><head><meta content = \"a><zz>\"></head><body>"
        assertEquals("a tag inside the value is not seen", ws2.indexOf("</head>"), hc(ws2))
        val stray = "<html><head><meta a b\"c><title>x</title></head><body>"
        assertEquals("a quote that does not follow = is plain text, the tag ends at the first >", stray.indexOf("</head>"), hc(stray))
    }

    @Test fun tagEnd_isMinusOneForAnUnterminatedTagOrQuote() {
        assertEquals(-1, hc("<html><head><meta a=\"x"))
        assertEquals(-1, hc("<html><head><meta"))
    }

    // ---------------- rawTextTag ----------------

    @Test fun rawTextTag_aHeadCloseInsideScriptStyleTextareaTitleXmpIframeNoembedNoframesIsData() {
        for (t in listOf("script", "style", "textarea", "title", "xmp", "iframe", "noembed", "noframes")) {
            val h = "<body><$t>x</head>y</$t></head><body>"
            assertEquals(t, h.lastIndexOf("</head>"), hc(h))
        }
    }

    @Test fun rawTextTag_aLongerNameOrOtherCaseAndSpacingIsDecidedByTheDelimiter() {
        for (t in listOf("scripts", "titles", "textareax", "stylex", "xmpx")) {
            val h = "<body><$t>x</head>y</$t></head>"
            assertEquals("$t is not a raw text tag", h.indexOf("</head>"), hc(h))
        }
        for (t in listOf("<SCRIPT>", "<script >", "<script/>", "<STYLE>")) {
            val n = t.trim('<', '>', '/', ' ').lowercase()
            val h = "<body>${t}x</head>y</$n></head>"
            assertEquals(t, h.lastIndexOf("</head>"), hc(h))
        }
    }

    // ---------------- scriptEnd ----------------

    @Test fun scriptEnd_findsTheClosingTagByDelimiterAndCase() {
        assertEquals(4, PageInjector.scriptEnd("a=1;</script>x", 0))
        assertEquals(-1, PageInjector.scriptEnd("a=1;", 0))
        assertEquals(1, PageInjector.scriptEnd("a</SCRIPT>", 0))
        assertEquals("</scripty> is not the end", "a</scripty>b".length, PageInjector.scriptEnd("a</scripty>b</script>", 0))
        assertEquals(1, PageInjector.scriptEnd("a</script >", 0))
        assertEquals(1, PageInjector.scriptEnd("a</script/>", 0))
        assertEquals("end of text is a delimiter", 1, PageInjector.scriptEnd("a</script", 0))
        assertEquals("from skips what is before it", 10, PageInjector.scriptEnd("</script>x</script>", 3))
    }

    @Test fun scriptEnd_followsTheScriptDataEscapeStates() {
        val pre = "<!-- <script> </script> -->"
        assertEquals("a double-escaped </script> does not end it", pre.length, PageInjector.scriptEnd(pre + "</script>tail", 0))
        assertEquals("a single escape does end at </script>", 5, PageInjector.scriptEnd("<!-- </script>x", 0))
        assertEquals("escape never closed", -1, PageInjector.scriptEnd("<!-- <script> </script>", 0))
        assertEquals("--> outside an escape means nothing", 6, PageInjector.scriptEnd("a --> </script>", 0))
        assertEquals("<script outside an escape is not a double escape", 8, PageInjector.scriptEnd("<script></script></script>", 0))
        val empty = "<!--><script></script></script>"
        assertEquals("<!--> is an empty comment, no escape", empty.indexOf("</script>"), PageInjector.scriptEnd(empty, 0))
    }

    // ---------------- filterEmbedded ----------------

    private fun injector(): Any {
        val uc = Class.forName("sun.misc.Unsafe")
        val f = uc.getDeclaredField("theUnsafe"); f.isAccessible = true
        return uc.getMethod("allocateInstance", Class::class.java).invoke(f.get(null), PageInjector::class.java)!!
    }
    private fun filterEmbedded(html: String): String {
        val m = PageInjector::class.java.getDeclaredMethod("filterEmbedded", String::class.java, Boolean::class.javaPrimitiveType)
        m.isAccessible = true
        return m.invoke(injector(), html, false) as String
    }
    private fun cfg() = FilterConfig.update(Config(keywords = listOf("badword"), hideShorts = false, hideMixes = false, hidePlaylist = false))
    private fun vr(t: String) = """{"videoRenderer":{"title":{"simpleText":"$t"}}}"""
    private fun skipped() = InjectEvidence.tracker.snapshot(0).skipped

    @Test fun filterEmbedded_filtersTheInitialDataAndCountsNothingWhenItRan() {
        cfg()
        val html = "<html><script>var ytInitialData = {\"contents\":[${vr("badword x")},${vr("fine")}]};</script></html>"
        val out = filterEmbedded(html)
        assertFalse(out.contains("badword")); assertTrue(out.contains("fine"))
        assertEquals(0, skipped())
    }

    @Test fun filterEmbedded_countsOneSkipForATooDeepOrUnfinishedAssignmentButNoneForAMention() {
        cfg()
        val deep = "{\"w\":".repeat(250) + """{"contents":[${vr("badword")}]}""" + "}".repeat(250)
        val out = filterEmbedded("<script>var ytInitialData = $deep;</script>")
        assertTrue("too deep: left untouched", out.contains("badword"))
        assertEquals(1, skipped())
        filterEmbedded("<script>var ytInitialData = {\"a\":</script>")
        assertEquals("a real assignment that could not be filtered", 2, skipped())
        filterEmbedded("<script>var ytInitialData = null; // ytInitialData mention</script>")
        assertEquals("a mere mention is not a skip", 2, skipped())
    }

    @Test fun filterEmbedded_leavesThePageAloneWhenNoJsonFilterIsNeededAndWhenThereIsNoInitialData() {
        FilterConfig.update(Config(hideShorts = false, hideMixes = false, hidePlaylist = false))
        val html = "<script>var ytInitialData = {\"contents\":[${vr("badword")}]};</script>"
        assertEquals(html, filterEmbedded(html))
        cfg()
        val plain = "<html><body>no data here badword</body></html>"
        assertEquals(plain, filterEmbedded(plain))
        assertEquals(0, skipped())
    }
}
