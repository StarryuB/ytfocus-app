package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * The payload must land before the REAL </head> as an HTML parser sees it. Anything the parser reads as a comment
 * (empty comments, --!> endings, bogus comments such as CDATA / <? / <!x / </ x) hides a "</head>" from it.
 * Invariants for every document: no throw, the text outside the insertion is byte-identical, and the payload is inserted once.
 */
class HtmlRewriteFuzz2Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val P = "@@P@@"
    private val TRAP = "</head>"

    private fun expectBeforeReal(prefix: String, real: String = "</head><body>x</body>") {
        val html = "<!doctype html><html><head><title>t</title>$prefix$real"
        val out = PageInjector.splice(html, P)
        assertEquals("payload inserted once", 1, Regex(Regex.escape(P)).findAll(out).count())
        assertEquals("outside byte-identical", html, out.replace(P, ""))
        assertEquals("payload must sit before the real </head> for: $prefix", html.length - real.length, out.indexOf(P))
    }

    @Test fun cdataSectionIsABogusCommentInHtml() = expectBeforeReal("<![CDATA[ $TRAP ]]>")
    @Test fun processingInstructionIsABogusComment() = expectBeforeReal("<?php $TRAP ?>")
    @Test fun bangDeclarationIsABogusComment() = expectBeforeReal("<!x $TRAP >")
    @Test fun endTagWithNonLetterIsABogusComment() = expectBeforeReal("</ $TRAP >")
    @Test fun emptyCommentShortForm() = expectBeforeReal("<!-->", "</head><body><!-- later --></body>")
    @Test fun emptyCommentDashForm() = expectBeforeReal("<!--->", "</head><body><!-- later --></body>")
    @Test fun commentEndedByBangEnd() = expectBeforeReal("<!-- a --!>", "</head><body><!-- later --></body>")

    @Test fun ordinaryTrapsStillSkipped_regression() {
        expectBeforeReal("<!-- $TRAP -->")
        expectBeforeReal("<script>var s='$TRAP';</script>")
        expectBeforeReal("<style>/* $TRAP */</style>")
        expectBeforeReal("<meta content=\"$TRAP\">")
        expectBeforeReal("<title>$TRAP</title>")
    }

    /* <textarea> implicitly closes the head: the payload goes before it, still once, rest byte-identical */
    @Test fun textareaClosesTheHeadSoThePayloadGoesBeforeIt() {
        val prefix = "<textarea>$TRAP</textarea>"
        val html = "<!doctype html><html><head><title>t</title>$prefix</head><body>x</body>"
        val out = PageInjector.splice(html, P)
        assertEquals(1, Regex(Regex.escape(P)).findAll(out).count())
        assertEquals(html, out.replace(P, ""))
        assertEquals(html.indexOf(prefix), out.indexOf(P))
    }

    @Test fun hostileSoupNeverThrowsAndKeepsEveryOtherByte() {
        val rnd = java.util.Random(20261208)
        val bits = arrayOf("<", ">", "</", "<!", "<!--", "-->", "--!>", "<![CDATA[", "]]>", "<?", "?>", "\"", "'", "=", "</head>", "</HEAD ",
            "<head>", "<script>", "</script>", "<style>", "<title>", "\u0000", "\ufeff", "\ud800", "&lt;/head&gt;", "x", " ", "\n")
        val cases = com.ytfocus.app.FuzzSize.cases()
        for (n in 0 until cases) {
            val sb = StringBuilder()
            repeat(rnd.nextInt(60)) { sb.append(bits[rnd.nextInt(bits.size)]) }
            val html = sb.toString()
            val out = try { PageInjector.splice(html, P) } catch (e: Throwable) { fail("threw $e for ${html.take(200)}"); "" }
            assertEquals("one payload for ${html.take(200)}", 1, Regex(Regex.escape(P)).findAll(out).count())
            assertEquals("bytes outside the payload kept for ${html.take(200)}", html, out.replace(P, ""))
        }
    }

    @Test fun manyHeadsAndHugeInputStayLinear() {
        val big = "<head>".repeat(200000) + "<!--".repeat(1000) + "</head>"
        val t = System.nanoTime()
        val out = PageInjector.splice(big, P)
        assertTrue((System.nanoTime() - t) / 1_000_000 < com.ytfocus.app.Slow.ms(5000))
        assertEquals(big, out.replace(P, ""))
        val tags = "<a ".repeat(200000)
        val t2 = System.nanoTime()
        PageInjector.splice(tags, P)
        assertTrue((System.nanoTime() - t2) / 1_000_000 < com.ytfocus.app.Slow.ms(5000))
    }
}
