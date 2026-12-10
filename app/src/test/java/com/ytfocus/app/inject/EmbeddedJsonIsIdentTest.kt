package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * EmbeddedJson.isIdent (private): a name counts as the variable only when the chars next to it are not identifier chars (letter, digit, '_', '$', any
 * Unicode letter or digit). Checked through firstAssignment and rewriteVar, which apply it to the char before and the char after the name. SYNTHETIC data.
 * NOT COMPILED, NOT RUN.
 */
class EmbeddedJsonIsIdentTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val name = "ytInitialData"
    private val identChars = listOf("a", "Z", "7", "_", "$", "\u00e9", "\u4e2d")
    private val otherChars = listOf(" ", ";", ".", "(", "-", "\n", "=", "\u00b7", "\u2603")

    @Test fun isIdent_aLetterDigitUnderscoreDollarOrUnicodeLetterBeforeTheNameMakesItAnotherVariable() {
        for (c in identChars) {
            assertEquals("before '$c'", -1, EmbeddedJson.firstAssignment("var $c$name = {};", name))
            val html = "var $c$name = {\"a\":1};"
            assertEquals("not rewritten after '$c'", html, EmbeddedJson.rewriteVar(html, name) { "{\"r\":1}" })
        }
    }

    @Test fun isIdent_anyOtherCharBeforeTheNameLeavesItTheVariable() {
        for (c in otherChars) {
            val prefix = "var $c"
            assertEquals("before '$c'", prefix.length, EmbeddedJson.firstAssignment("$prefix$name = {};", name))
            assertEquals("rewritten after '$c'", "var ${c}$name = {\"r\":1};", EmbeddedJson.rewriteVar("var $c$name = {\"a\":1};", name) { "{\"r\":1}" })
        }
    }

    @Test fun isIdent_theSameHoldsForTheCharRightAfterTheName() {
        for (c in identChars) {
            assertEquals("after '$c'", -1, EmbeddedJson.firstAssignment("$name$c= {};", name))
            val html = "var $name$c = {\"a\":1};"
            assertEquals(html, EmbeddedJson.rewriteVar(html, name) { "{\"r\":1}" })
        }
        for (c in listOf(".", "-", " ", ";", "\u00b7")) assertEquals("after '$c'", 0, EmbeddedJson.firstAssignment("$name$c= {};", name))
    }
}
