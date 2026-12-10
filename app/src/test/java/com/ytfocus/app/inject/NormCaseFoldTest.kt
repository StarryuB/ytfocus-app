package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * norm() folds case. toLowerCase keeps German sharp s (U+00DF, "STRASSE" lower-cases to "strasse" but "Strasse" with sharp s stays)
 * and gives Greek sigma two lower-case forms (final U+03C2 at the end of a word, U+03C3 elsewhere), so "ODOS" typed in capitals and the
 * same word typed in small letters did not match. Both fold now: sharp s -> "ss", final sigma -> sigma. Found by ImeViFuzzTest's model check.
 * The JS copy (injection.js norm) must do the same; tools/norm-fold-test.js runs the same cases there.
 */
class NormCaseFoldTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val sharpS = "\u00DF"
    private val capSharpS = "\u1E9E"
    private val finalSigma = "\u03C2"
    private val sigma = "\u03C3"
    private fun m(kw: String, title: String) = JsonFilter.Kw(kw).matches(JsonFilter.norm(title))

    @Test fun sharpSFoldsToSs() {
        assertEquals("strasse", JsonFilter.norm("Stra${sharpS}e"))
        assertEquals("strasse", JsonFilter.norm("STRASSE"))
        assertEquals("strasse", JsonFilter.norm("Stra${capSharpS}e"))
        assertEquals("ss", JsonFilter.norm(capSharpS))
    }

    @Test fun finalSigmaFoldsToSigma() {
        val upper = "\u039F\u0394\u039F\u03A3"            // capital letters, sigma at the end
        val typedFinal = "\u03BF\u03B4\u03BF$finalSigma"   // small letters with final sigma
        val typedPlain = "\u03BF\u03B4\u03BF$sigma"        // small letters with plain sigma at the end
        assertEquals(JsonFilter.norm(typedPlain), JsonFilter.norm(upper))
        assertEquals(JsonFilter.norm(typedPlain), JsonFilter.norm(typedFinal))
        assertEquals(false, JsonFilter.norm(upper).contains(finalSigma))
    }

    @Test fun keywordsMatchAcrossTheTwoSpellings() {
        assertTrue(m("strasse", "Stra${sharpS}e sperrung"))
        assertTrue(m("stra${sharpS}e", "STRASSE sperrung"))
        assertTrue(m("=stra${sharpS}e", "Die STRASSE ist gesperrt"))
        assertTrue(m("^stra${sharpS}e", "STRASSE gesperrt"))
        assertTrue(m("\u03BF\u03B4\u03BF$finalSigma", "\u039F\u0394\u039F\u03A3 \u0391\u0398\u0397\u039D\u03A9\u039D"))
        assertTrue(m("=\u03BF\u03B4\u03BF\u03A3", "\u03BF\u03B4\u03BF$finalSigma \u03B1\u03B8\u03B7\u03BD\u03C9\u03BD"))
    }

    @Test fun vietnameseAndPlainAsciiAreUnchanged() {
        assertEquals("nhac", JsonFilter.norm("NH\u1EA0C"))
        assertEquals("bong da", JsonFilter.norm("B\u00F3ng \u0110\u00E1"))
        assertEquals("ss", JsonFilter.norm("SS"))
        assertEquals(JsonFilter.norm(JsonFilter.norm("Stra${sharpS}e \u039F\u0394\u039F\u03A3")), JsonFilter.norm("Stra${sharpS}e \u039F\u0394\u039F\u03A3"))
    }

    @Test fun injectionJsDoesTheSameFold() {
        val js = File("src/main/assets/injection.js").readText().filter { !it.isWhitespace() }
        assertTrue("injection.js norm must fold sharp s", js.contains(".replace(/\\u00DF/g,'ss')"))
        assertTrue("injection.js norm must fold final sigma", js.contains(".replace(/\\u03C2/g,'\\u03C3')"))
    }
}
