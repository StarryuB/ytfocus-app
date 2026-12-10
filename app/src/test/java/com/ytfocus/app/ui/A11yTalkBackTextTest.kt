package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What TalkBack speaks comes from the same strings the screen shows (live regions, stateDescription, contentDescription, Text).
 * Pins the cases that read wrong for certain: arrows and ellipsis characters, a "/" (read as "slash"), and a glyph-only value ("✓", "!", "…")
 * that would be silent. Wording is not touched: docs/a11y-talkback-text.md lists the strings whose spoken form is a guess. Source and resource scans.
 */
class A11yTalkBackTextTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val app = listOf(File("src/main"), File("app/src/main")).first { it.isDirectory }

    private fun load(dir: String): Map<String, String> {
        val xml = File(app, "res/$dir/strings.xml").readText()
        val out = linkedMapOf<String, String>()
        for (m in Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(xml)) out[m.groupValues[1]] = m.groupValues[2]
        for (p in Regex("<plurals name=\"([^\"]+)\">(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL).findAll(xml))
            for (i in Regex("<item quantity=\"([^\"]+)\">(.*?)</item>", RegexOption.DOT_MATCHES_ALL).findAll(p.groupValues[2])) out[p.groupValues[1] + "#" + i.groupValues[1]] = i.groupValues[2]
        return out
    }
    private val langs get() = mapOf("en" to load("values"), "vi" to load("values-vi"))

    @Test fun noArrowOrEllipsisCharacterInAnyString() {
        for ((lang, d) in langs) for ((k, v) in d)
            assertTrue("$lang $k has an arrow or ellipsis (TalkBack says the name of the character, or nothing): $v", !Regex("->|→|←|⇒|…|\\.\\.\\.").containsMatchIn(v))
    }

    @Test fun slashOnlyInTheChromeFlagsAddress() {
        for ((lang, d) in langs) {
            val withSlash = d.filter { it.value.contains("/") }.keys
            assertEquals("$lang: strings with a slash", setOf("cert_cromite_hint"), withSlash)
            assertTrue("$lang cert_cromite_hint: the slash is only in chrome://flags", d.getValue("cert_cromite_hint").replace("chrome://flags", "").indexOf('/') < 0)
        }
    }

    @Test fun enAndViAgreeOnWhichStringsHaveASlash() {
        assertEquals(langs.getValue("en").filter { it.value.contains("/") }.keys, langs.getValue("vi").filter { it.value.contains("/") }.keys)
    }

    @Test fun noDigitGluedToLetterOutsidePlaceholdersAndLineBreaks() {
        for ((lang, d) in langs) for ((k, v) in d) {
            // IPv4 / IPv6 are protocol names, TalkBack reads them as words; allowed.
            val w = v.replace("\\n", " ").replace(Regex("%\\d?\\$?[sd]"), "").replace(Regex("IPv[46]"), "IP")
            assertTrue("$lang $k has a digit glued to a letter: $v", !Regex("\\d\\p{L}|\\p{L}\\d").containsMatchIn(w))
        }
    }

    /** Entry speaks only letters and digits of its value unless state= is given: a value made of glyphs needs a state or a radio role. */
    @Test fun glyphOnlyValuesHaveAStateOrRadioRole() {
        val glyph = Regex("\"(✓|\\+|!|…)")
        var seen = 0
        for (f in File(app, "java/com/ytfocus/app/ui").listFiles { x -> x.extension == "kt" }!!) {
            val src = f.readText()
            for (m in Regex("\\bEntry\\(").findAll(src)) {
                var i = m.range.last + 1; var depth = 1
                while (depth > 0 && i < src.length) { if (src[i] == '(') depth++ else if (src[i] == ')') depth--; i++ }
                val call = src.substring(m.range.first, i)
                if (call.startsWith("Entry(title")) continue
                if (!glyph.containsMatchIn(call)) continue
                seen++
                val ok = call.contains("state =") || call.contains("Role.RadioButton") || call.contains("R.string.topics_add")
                assertTrue("${f.name}: a glyph-only Entry value is silent in TalkBack and has no state: ${call.take(120)}", ok)
            }
        }
        assertTrue("the scan found the glyph rows (cert, presets, language, topic modes)", seen >= 6)
    }
}
