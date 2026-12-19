package com.ytfocus.app.inject

/**
 * Keyword / channel text box -> lines. Kotlin's String.lines() only splits on CR and LF, so text pasted from a web page or a
 * document with U+2028, U+2029, U+0085, VT or FF stayed on ONE line: two keywords became one phrase. Also trims no-break and
 * zero-width spaces that String.trim() keeps, so a pasted " \u00A0 " line does not count as a keyword.
 */
object KeywordText {
    private val SPLIT = Regex("\\r\\n|[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]")
    private fun pad(c: Char) = c.isWhitespace() || c == '\u00A0' || c == '\u2007' || c == '\u202F' || c == '\u200B' || c == '\uFEFF' || c == '\u2060' ||
        c.category == CharCategory.CONTROL || c.category == CharCategory.FORMAT
    /** A keyword box holds at most this many lines of this many characters (code points); the rest is cut when it is saved. */
    const val MAX_LINES = 2000
    const val MAX_LINE_CHARS = 200
    /** A code point that continues the letter or emoji before it: combining marks (NFD Vietnamese), ZWJ, variation selectors, skin tones, tag characters. */
    private fun joins(cp: Int): Boolean {
        val t = Character.getType(cp)
        return t == Character.NON_SPACING_MARK.toInt() || t == Character.ENCLOSING_MARK.toInt() || t == Character.COMBINING_SPACING_MARK.toInt() ||
            cp == 0x200D || cp in 0xFE00..0xFE0F || cp in 0x1F3FB..0x1F3FF || cp in 0xE0020..0xE007F
    }
    /** The cut never leaves half a letter or half an emoji sequence: it backs off to the start of the cluster (the whole cluster is dropped). */
    internal fun cut(l: String, max: Int = MAX_LINE_CHARS): String {
        if (l.length <= max || l.codePointCount(0, l.length) <= max) return l
        val hard = l.offsetByCodePoints(0, max)
        var e = hard
        while (e > 0 && e < l.length && (joins(l.codePointAt(e)) || l.codePointBefore(e) == 0x200D)) e = l.offsetByCodePoints(e, -1)
        return l.substring(0, if (e == 0) hard else e)
    }
    internal fun trimPad(s: String): String = s.trim(::pad)
    /* Every entry point composes first. A PDF or a web page hands the box NFD text, and the 200-code-point cap counts code
       points, so the same visible line was cut (and called over the limit) only because it arrived decomposed: "Tiếng Việt"
       x14 is 153 code points in NFC and 209 in NFD (2026-12-19). NFC leaves the matcher's answer alone - parseKw and
       normExact compose and norm folds marks, measured on both layers - it only makes the box measure what the user sees. */
    private fun nfc(s: String): String = java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFC)
    private val NAME_BREAKS = Regex("[\\r\\n\\t\\u000B\\u000C\\u0085\\u2028\\u2029\\u00A0\\u2007\\u202F]+")
    /** One stored line (a keyword, channel or name): trimmed like [lines], cut at a cluster boundary to [max] code points. Topics read and write text through this, so the box and the stored topic agree. */
    fun line(s: String, max: Int = MAX_LINE_CHARS): String = cut(nfc(s).trim(::pad), max).trim(::pad)
    /** One box never holds more than one compiled list can carry (Topics.MAX_COMPILED_CHARS, each line counted as length + 3): a larger box was saved whole and its tail silently ignored by the filter. Cut at save, and [overLimit] says so. */
    const val MAX_BOX_CHARS = 256 * 1024
    private fun budget(l: List<String>): List<String> { var used = 0L; var n = 0; for (x in l) { used += x.length + 3; if (used > MAX_BOX_CHARS) break; n++ }; return if (n == l.size) l else l.subList(0, n) }
    fun lines(s: String): List<String> = nfc(s).split(SPLIT).map { it.trim(::pad) }.filter { it.isNotEmpty() }.take(MAX_LINES).map { cut(it).trim(::pad) }.filter { it.isNotEmpty() }.let(::budget)
    /** True when [lines] would drop or cut something: the UI says so. */
    fun overLimit(s: String): Boolean { val all = nfc(s).split(SPLIT).map { it.trim(::pad) }.filter { it.isNotEmpty() }; return all.size > MAX_LINES || all.any { cut(it) != it } || budget(all.map { cut(it) }).size < all.size /* MAX_BOX_CHARS */ }
    /** Text to store: the non-empty lines within the limits. */
    fun clamp(s: String): String = lines(s).joinToString("\n")
    /** Same split, empty lines kept, for the line numbers KeywordLint shows. */
    fun rawLines(s: String): List<String> = s.split(SPLIT)
    /** Same keyword twice counts once; the first spelling stays. The key folds what the filter folds and still tells accents apart (tieng and tieng with a tone stay two lines: the user may want both):
     *  NFKC (NFC/NFD, full-width, ligatures), letter case, sharp s -> ss, final sigma, curly quotes, runs of spaces. */
    private fun dedupeKey(l: String): String =
        java.text.Normalizer.normalize(l, java.text.Normalizer.Form.NFKC).lowercase().replace("\u00DF", "ss").replace('\u03C2', '\u03C3').replace('\u0131', 'i')
            .replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201B', '\'').replace('\u2032', '\'')
            .replace(Regex("\\s+"), " ")
    fun dedupe(lines: List<String>): List<String> = lines.distinctBy { dedupeKey(it) }
    /** [dedupe] lazily: with a following take(n) it stops after n distinct lines. */
    fun dedupeSeq(lines: Sequence<String>): Sequence<String> = lines.distinctBy { dedupeKey(it) }
    /** One-line topic name: line breaks, tabs and no-break spaces become one space, runs of spaces collapse, ends trimmed. */
    internal fun cleanName(s: String): String = trimPad(s.replace(NAME_BREAKS, " ").replace(Regex(" {2,}"), " "))
}
