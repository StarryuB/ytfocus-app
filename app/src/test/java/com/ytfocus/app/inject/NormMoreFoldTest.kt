package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Kotlin norm() against injection.js norm() on every code point (alone, between letters, before a combining mark; run on a JVM and in Node):
 * the two agreed everywhere except (1) U+001C..U+001F at the edge of a string (Kotlin trim() removes them, JS trim() kept them) and
 * (2) curly quotes, which neither folded, so "don't" typed with a straight apostrophe missed the curly one YouTube titles use.
 * Everything else in the list below is pinned so a later change on one side shows up here. The JS cases run in tools/norm-more-test.js.
 */
class NormMoreFoldTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun m(kw: String, title: String) = JsonFilter.Kw(kw).matches(JsonFilter.norm(title))

    @Test fun separatorControlsAtTheEdgeAreTrimmedInsideTheyStay() {
        assertEquals("game", JsonFilter.norm("\u001Cgame\u001F"))
        assertEquals("", JsonFilter.norm("\u001D"))
        assertEquals("a\u001Cb", JsonFilter.norm("a\u001Cb"))
        assertEquals("game", JsonFilter.Kw("\u001Cgame").phrase)
        assertEquals("game", JsonFilter.Kw("=\u001Egame\u001E").phrase)
        assertTrue(m("game !\u001Cnba", "game highlights"))
    }

    @Test fun curlyQuotesFoldToStraight() {
        assertEquals("don't stop", JsonFilter.norm("Don\u2019t stop"))
        assertEquals("don't stop", JsonFilter.norm("DON\u2018T stop"))
        assertEquals("don't", JsonFilter.norm("don\u201Bt"))
        assertEquals("5'", JsonFilter.norm("5\u2032"))
        assertEquals("say \"hi\"", JsonFilter.norm("say \u201Chi\u201D"))
        assertEquals("say \"hi\"", JsonFilter.norm("say \u201Fhi\u201D"))
        assertTrue(m("don't", "Don\u2019t Stop Me Now"))
        assertTrue(m("don\u2019t", "don't stop"))
        assertTrue(m("=don\u2019t", "Please don't go"))
        assertTrue(m("\u201Chi\u201D", "say \"hi\" to me"))
    }

    @Test fun otherFoldsAreUnchangedAndAgreeWithJs() {
        assertEquals("istanbul", JsonFilter.norm("\u0130stanbul"))
        assertEquals("isi", JsonFilter.norm("\u0131s\u0131"))                    // 38bef8c4: dotless i folds to i on both sides (a keyword typed with it must match the capital I)
        assertEquals("dz", JsonFilter.norm("\u01C5"))                           // titlecase Dz: NFKD then the caron folds
        assertEquals("fi", JsonFilter.norm("\uFB01"))
        assertEquals("fl", JsonFilter.norm("\uFB02"))
        assertEquals("d", JsonFilter.norm("\u0110"))
        assertEquals("d", JsonFilter.norm("\u0111"))
        assertEquals("ss", JsonFilter.norm("\u1E9E"))
        assertEquals("game 2024", JsonFilter.norm("\uFF27\uFF21\uFF2D\uFF25 \uFF12\uFF10\uFF12\uFF14"))
        assertEquals("a", JsonFilter.norm("a\u0301\u0323\u0302"))
        assertEquals("", JsonFilter.norm("\u0301\u0323"))
        assertEquals("\u0e01\u0e39", JsonFilter.norm("\u0e01\u0e39"))             // Thai marks stay
    }

    @Test fun injectionJsHasTheSameTrimAndQuoteFold() {
        val js = File("src/main/assets/injection.js").readText().filter { !it.isWhitespace() }
        assertTrue("injection.js must trim U+001C..001F like Kotlin", js.contains("functionjtrim("))
        assertTrue("injection.js must fold curly single quotes", js.contains(".replace(/[\\u2018\\u2019\\u201B\\u2032]/g,\"'\")"))
        assertTrue("injection.js must fold curly double quotes", js.contains(".replace(/[\\u201C\\u201D\\u201F]/g,'\"')"))
    }
}
