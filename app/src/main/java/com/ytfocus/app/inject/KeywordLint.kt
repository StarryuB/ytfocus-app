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
        DOUBLE_MARKER
    }

    private const val WS = "\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF"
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
        if (head.isEmpty() && parts.drop(1).any { it.trim().removePrefix("=").isNotBlank() }) out += Issue.EXCLUSION_ONLY
        if (DOUBLE.containsMatchIn(head)) out += Issue.DOUBLE_MARKER
        return out
    }

    /** Line numbers (1-based, counting blank lines) with their issues, for the editor. */
    fun lintText(text: String): List<Pair<Int, Issue>> =
        KeywordText.rawLines(text).flatMapIndexed { i, l -> lint(l).map { (i + 1) to it } }
}
