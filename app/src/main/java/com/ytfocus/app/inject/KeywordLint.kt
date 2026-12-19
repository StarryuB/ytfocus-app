package com.ytfocus.app.inject

import java.text.Normalizer

/**
 * Typing mistakes in a keyword line that the matcher accepts silently (see tools/start-excl-matrix-test.js).
 * Same normalisation and exclusion marker as [JsonFilter.Kw]; this only reports, it never changes a line.
 */
object KeywordLint {
    enum class Issue {
        /** "remix!sĩ": "!" without a space before it is plain text, not an exclusion. */
        GLUED_BANG,
        /** "!sĩ" or "!=sĩ": no keyword before the exclusion, so the line is dropped. */
        EXCLUSION_ONLY,
        /** "^^x", "^=x", "=^x", "==x": a second marker right after the first is literal text. */
        DOUBLE_MARKER,
        /** The matcher can do nothing with the line: a bang that stayed inside the phrase with something other than a
         *  bang after it ("=a !nba !^" keeps the phrase "a !^"), or nothing left to match once "=" / "^" is taken off
         *  ("=", "!"). The box used to accept those silently. */
        NO_EFFECT
    }

    private const val WS = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"
    /* "a letter or a digit": the same two categories the bang rule uses in JsonFilter.Kw and in injection.js parseKw */
    private val LETTER_OR_DIGIT = Regex("[\\p{L}\\p{N}]")
    private val SPLIT = Regex("(?:^|[$WS])!")
    /* "!" glued to the previous character and followed by more text; a trailing "wow!" is not flagged */
    private val GLUED = Regex("[^$WS]![^$WS]")
    private val DOUBLE = Regex("^[=^][=^]")

    fun lint(line: String): List<Issue> {
        val s = Normalizer.normalize(line, Normalizer.Form.NFKC).replace(Regex("\\p{Cf}"), "").trim()
        if (s.isEmpty()) return emptyList()
        val parts = s.split(SPLIT)
        val head = parts[0].trim()
        val out = ArrayList<Issue>(3)
        if (GLUED.containsMatchIn(s)) out += Issue.GLUED_BANG
        val exclOnly = head.isEmpty() && parts.drop(1).any { it.trim().removePrefix("=").isNotBlank() }
        if (exclOnly) out += Issue.EXCLUSION_ONLY
        if (DOUBLE.containsMatchIn(head)) out += Issue.DOUBLE_MARKER
        /* A bang that is not an exclusion stays inside the phrase. When something other than a bang follows it, the
           user almost certainly meant an exclusion, and the matcher can now only match that literal text ("=a !nba !^"
           keeps the phrase "a !^"). A line whose phrase is empty after "=" / "^" is taken off ("=", "!") is the same
           story from the other side: the matcher drops it. Both used to be accepted without a word. */
        val bangInPhrase = parts.drop(1).any { p ->
            val t = p.trim().removePrefix("=")
            t.isNotEmpty() && !LETTER_OR_DIGIT.containsMatchIn(t) && t.any { it != '!' }
        }
        val nothingLeft = JsonFilter.Kw(s).phrase.isEmpty()
        if (!exclOnly && (bangInPhrase || nothingLeft)) out += Issue.NO_EFFECT
        return out
    }

    /** Line numbers (1-based, counting blank lines) with their issues, for the editor. */
    fun lintText(text: String): List<Pair<Int, Issue>> =
        KeywordText.rawLines(text).flatMapIndexed { i, l -> lint(l).map { (i + 1) to it } }
}
