package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer

/**
 * Data-level filtering of YouTube's own JSON responses (youtubei endpoints, ytInitialData,
 * ytInitialPlayerResponse). Removes renderers for keyword-blocked videos/channels, Shorts,
 * Mixes and Playlists before the page ever sees them, so lists reflow with no visible gap.
 * Mirrors the matching semantics of injection.js.
 */
object JsonFilter {

    private val WS_RE = Regex("[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000]+")

    /* ---------- keyword matching (mirror of injection.js) ---------- */

    /* runs of 17+ marks are cut to 16 before NFKC/NFKD: canonical reordering is quadratic on long mark runs */
    private val LONG_MARKS = Regex("[\\p{M}$EXTRA_MARKS]{17,}")
    private val CF_RE = Regex("\\p{Cf}+")
    /* Combining marks and letter/digit folds added after Unicode 15.0 (the Java 21 tables stop at 15.0; the JS runtime
       on the page is newer, node v22 = Unicode 17). norm() must agree with injection.js (NormParityFixtureTest), so the
       delta is spelled out here: the ranges are marks to fold like \\p{M}; foldUnicodeNew maps the outlined letters
       (U+1CCD6..U+1CCEF -> a-z) and digits (U+1CCF0..U+1CCF9 -> 0-9) and U+A7F1 -> S like JS NFKD. Re-check on a newer JDK. */
    private const val EXTRA_MARKS = "\\u0897\\u1ACF-\\u1ADD\\u1AE0-\\u1AEB\\x{10D69}-\\x{10D6D}\\x{10EFA}-\\x{10EFC}\\x{113B8}-\\x{113C0}\\x{113C2}\\x{113C5}\\x{113C7}-\\x{113CA}\\x{113CC}-\\x{113D0}\\x{113D2}\\x{113E1}-\\x{113E2}\\x{11B60}-\\x{11B67}\\x{11F5A}\\x{1611E}-\\x{1612F}\\x{1E5EE}-\\x{1E5EF}\\x{1E6E3}\\x{1E6E6}\\x{1E6EE}-\\x{1E6EF}\\x{1E6F5}"
    private val MARK_RUN = Regex("([^\\p{M}$EXTRA_MARKS])([\\p{M}$EXTRA_MARKS]+)|^[\\p{M}$EXTRA_MARKS]+")
    private val KEEP_MARKS_BASE = Regex("(?![\\p{IsLatin}\\p{IsGreek}\\p{IsCyrillic}])\\p{L}")

    /* Accents fold only after Latin/Greek/Cyrillic letters; kept marks are capped at 16 per run. */
    private fun foldMarks(t: String): String = MARK_RUN.replace(t) { m ->
        val b = m.groups[1]?.value
        if (b == null) "" else if (KEEP_MARKS_BASE.matches(b)) {
            val ms = m.groups[2]!!.value
            if (ms.codePointCount(0, ms.length) > 16) b + ms.substring(0, ms.offsetByCodePoints(0, 16)) else m.value
        } else b
    }

    /** JS NFKD folds these; the Java 21 tables (Unicode 15.0) do not know them. See EXTRA_MARKS. */
    private fun foldUnicodeNew(t: String): String {
        var i = t.indexOf('\uA7F1'); var has = i >= 0
        if (!has) { var j = 0; while (j < t.length) { val cp = t.codePointAt(j); if (cp in 0x1CCD6..0x1CCF9) { has = true; break }; j += Character.charCount(cp) } }
        if (!has) return t
        val sb = StringBuilder(t.length); var k = 0
        while (k < t.length) {
            val cp = t.codePointAt(k)
            when (cp) {
                0xA7F1 -> sb.append('S')
                in 0x1CCD6..0x1CCEF -> sb.append(('a'.code + cp - 0x1CCD6).toChar())
                in 0x1CCF0..0x1CCF9 -> sb.append(('0'.code + cp - 0x1CCF0).toChar())
                else -> sb.appendCodePoint(cp)
            }
            k += Character.charCount(cp)
        }
        return sb.toString()
    }
    private val EXTRA_MARK_CPS: Set<Int> by lazy {
        val out = HashSet<Int>()
        val ranges = intArrayOf(0x0897,0x0897, 0x1ACF,0x1ADD, 0x1AE0,0x1AEB, 0x10D69,0x10D6D, 0x10EFA,0x10EFC, 0x113B8,0x113C0, 0x113C2,0x113C2, 0x113C5,0x113C5, 0x113C7,0x113CA, 0x113CC,0x113D0, 0x113D2,0x113D2, 0x113E1,0x113E2, 0x11B60,0x11B67, 0x11F5A,0x11F5A, 0x1611E,0x1612F, 0x1E5EE,0x1E5EF, 0x1E6E3,0x1E6E3, 0x1E6E6,0x1E6E6, 0x1E6EE,0x1E6EF, 0x1E6F5,0x1E6F5)
        var r = 0; while (r < ranges.size) { for (cp in ranges[r]..ranges[r + 1]) out.add(cp); r += 2 }
        out
    }

    fun norm(s: String): String {
        /* NFKD (not NFD): also folds full-width, circled, math-bold and ligature forms
           to plain ASCII, so styled titles cannot evade keyword matching.
           Mirrors injection.js norm(), including its pre-pass: NFKD canonical reordering is quadratic on long
           mark runs (80k = 1.1 s, 1M = 3 min on the JVM), so runs are bounded before NFKD runs. */
        var t = Normalizer.normalize(foldMarks(foldUnicodeNew(s).replace(CF_RE, "").replace("\u2122", "").replace("\u2120", "")), Normalizer.Form.NFKD)
        t = t.replace(CF_RE, "")
        /* Accents fold only after Latin/Greek/Cyrillic letters; in Hangul, kana, Thai and Indic scripts
           the marks are part of the letter. Mirrors injection.js norm(). */
        t = foldMarks(t)
        t = Normalizer.normalize(t, Normalizer.Form.NFC)
        t = t.replace('đ', 'd').replace('Đ', 'd').replace('ð', 'd').replace('Ð', 'd')
        /* UNICODE_CHARACTER_CLASS so \s collapses NBSP and other Unicode spaces
           (JS \s already does; without it the JSON filter and the DOM filter disagree). */
        /* Case folds that lowercase() leaves: sharp s -> ss (STRASSE vs the sharp-s spelling) and final sigma -> sigma (lowercase() picks the
           final form at the end of a word, so capitals and small letters typed with a plain sigma would not match). Mirrors injection.js norm(). */
        return t.lowercase().replace("\u00DF", "ss").replace('\u03C2', '\u03C3').replace('\u0131', 'i')
            .replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201B', '\'').replace('\u2032', '\'')   /* curly quotes, mirror of injection.js */
            .replace('\u201C', '"').replace('\u201D', '"').replace('\u201F', '"')
            .replace(WS_RE, " ").trim()
    }

    /** Bounds mark runs at 16 without folding them: NFKC canonical reordering is quadratic on a long run. */
    private fun capMarks(t: String): String = MARK_RUN.replace(t) { m ->
        val b = m.groups[1]?.value ?: return@replace ""
        val ms = m.groups[2]!!.value
        if (ms.codePointCount(0, ms.length) > 16) b + ms.substring(0, ms.offsetByCodePoints(0, 16)) else m.value
    }

    /** Vietnamese writes the tone of a diphthong in either place ("hoà"/"hòa", "khoẻ"/"khỏe", "thuỷ"/"thủy"); both are
     *  correct spelling, so the exact form puts the tone on the second vowel. The fold form drops the tone anyway. Only
     *  these three pairs, and only the tone mark: a different tone still misses. Mirrors injection.js tonePos(). */
    private val TONE_OA = Regex("([oO])([\u0300\u0301\u0309\u0303\u0323])([aAeEyY])")
    private val TONE_UY = Regex("([uU])([\u0300\u0301\u0309\u0303\u0323])([yY])")
    private fun tonePos(t: String): String = Normalizer.normalize(
        TONE_UY.replace(TONE_OA.replace(Normalizer.normalize(t, Normalizer.Form.NFD), "$1$3$2"), "$1$3$2"),
        Normalizer.Form.NFC)

    /** The exact form: compatibility-folded and composed (NFKC), case-folded, accents KEPT. A keyword that carries an
     *  accent of its own is compared against this form, so "má" matches "MÁ" and not "ma" (the owner's rule,
     *  2026-12-17: "khớp đúng dấu"). Mirrors injection.js normExact(). */
    fun normExact(s: String): String {
        /* U+FE0E and U+FE0F choose the presentation of the character before them, they are not part of the letter:
           an exact form that kept them made "=\u0110\u1ed3ng\u2764" miss a title written "\u0110\u1ed3ng\u2764\uFE0F" (2026-12-19).
           The folded norm already drops them (they are marks, and it folds marks). Same change in injection.js. */
        var t = Normalizer.normalize(tonePos(capMarks(foldUnicodeNew(s).replace(CF_RE, "").replace("\u2122", "").replace("\u2120", "").replace("\uFE0E", "").replace("\uFE0F", ""))), Normalizer.Form.NFKC)
        t = t.replace(CF_RE, "")
        t = Normalizer.normalize(t, Normalizer.Form.NFC)
        return t.lowercase().replace("\u00DF", "ss").replace('\u03C2', '\u03C3').replace('\u0131', 'i')
            .replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201B', '\'').replace('\u2032', '\'')
            .replace('\u201C', '"').replace('\u201D', '"').replace('\u201F', '"')
            .replace(WS_RE, " ").trim()
    }

    /** Does the text carry an accent of its own: a combining mark after any base, or a d-stroke. */
    fun accented(s: String): Boolean {
        val t = Normalizer.normalize(s, Normalizer.Form.NFD)
        return t.indexOfAny(charArrayOf('\u0111', '\u0110')) >= 0 || Regex("\\p{M}").containsMatchIn(t)
    }

    /** One page text in the two forms the matcher needs: [fold] has the accents folded away (an unaccented keyword
     *  matches it), [exact] keeps them (an accented keyword matches it). */
    class Hay(val fold: String, val exact: String) {
        val isEmpty: Boolean get() = fold.isEmpty() && exact.isEmpty()
        companion object {
            val EMPTY = Hay("", "")
            fun of(raw: String) = Hay(norm(raw), normExact(raw))
            /** a text only the folded rules may see (the exact side is not built) */
            fun folded(t: String) = Hay(t, "")
        }
    }

    /* exclusion marker: "!" at line start or after whitespace; same set as JS \s (Kotlin \s is ASCII-only) */
    private val EXCL_SPLIT = Regex("(?:^|[\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF])!")
    /* "a letter or a digit" for the bang rule: the same two Unicode categories as \p{L} and \p{N} in injection.js, so the
       two layers split a keyword line the same way ("!\u00bd" is an exclusion, "!^" is not). */
    private val LETTER_OR_DIGIT = Regex("[\\p{L}\\p{N}]")
    /* scripts written without spaces between words (no word boundary to test): see wordHit */
    internal fun isWordCp(cp: Int): Boolean = if (EXTRA_MARK_CPS.contains(cp)) true else when (Character.getType(cp).toByte()) {
        Character.UPPERCASE_LETTER, Character.LOWERCASE_LETTER, Character.TITLECASE_LETTER, Character.MODIFIER_LETTER, Character.OTHER_LETTER,
        Character.DECIMAL_DIGIT_NUMBER, Character.LETTER_NUMBER, Character.OTHER_NUMBER,
        Character.NON_SPACING_MARK, Character.ENCLOSING_MARK, Character.COMBINING_SPACING_MARK -> true
        else -> false
    }
    /**
     * Exact-word hit without a Regex, same rule as injection.js wordHit and as (^|[^\\p{L}\\p{N}\\p{M}])text([^\\p{L}\\p{N}\\p{M}]|$):
     * the code point before and after the hit is not a letter, digit or mark. A compiled Regex per keyword cost 12 s for
     * 2000 keywords x 500 titles; indexOf takes 0.07 s (Java copy, measured). A hit that cuts a surrogate pair is not a hit.
     */
    fun wordHit(text: String, hay: String): Boolean {
        if (text.isEmpty()) return false
        var from = 0
        while (true) {
            val at = hay.indexOf(text, from)
            if (at < 0) return false
            val end = at + text.length
            val split = (at > 0 && hay[at].isLowSurrogate() && hay[at - 1].isHighSurrogate()) ||
                (end < hay.length && hay[end - 1].isHighSurrogate() && hay[end].isLowSurrogate())
            if (!split && (at == 0 || !isWordCp(hay.codePointBefore(at))) && (end >= hay.length || !isWordCp(hay.codePointAt(end)))) return true
            from = at + 1
        }
    }

    class Kw(raw0: String, /** a channel name: always matched folded, whatever accents it carries */
              private val foldAll: Boolean = false) {
        val mode: Int // 0 contains, 1 exact words, 2 starts-with
        val phrase: String
        /** true when the phrase carries an accent of its own: it is then compared against Hay.exact. */
        val exact: Boolean
        private val wordRe: Regex?
        /** Exclusions: "=game !nba" matches game unless the text also contains nba (contains-match, normalised). */
        private class Ex(val text: String, val word: Boolean, val exact: Boolean) {
            fun hits(h: Hay) = if (exact) h.exact.isNotEmpty() && (if (word) wordHit(text, h.exact) else h.exact.contains(text))
                else if (word) wordHit(text, h.fold) else h.fold.contains(text)
        }
        private val excl: List<Ex>
        init {
            val rawParts = java.text.Normalizer.normalize(foldUnicodeNew(raw0).replace(LONG_MARKS) { m -> m.value.substring(0, m.value.offsetByCodePoints(0, 16)) }.replace("\u2122", "").replace("\u2120", "").replace("\uFE0E", "").replace("\uFE0F", ""), java.text.Normalizer.Form.NFKC).replace(Regex("\\p{Cf}"), "").trim().split(EXCL_SPLIT)
            /* A bang is the exclusion operator only when what follows it holds a letter or a digit. A title's "!!", or a
               bang followed by punctuation alone, stays part of the phrase; a bang with nothing after it is dropped, as
               before. Same rule as parseKw in injection.js (2026-12-19), so the two layers answer alike. */
            val parts = ArrayList<String>(rawParts.size)
            parts.add(rawParts[0])
            for (i in 1 until rawParts.size) {
                val probe = rawParts[i].trim().let { if (it.startsWith("=")) it.substring(1) else it }
                if (probe.isEmpty()) continue
                if (LETTER_OR_DIGIT.containsMatchIn(probe)) parts.add(rawParts[i])
                /* stays part of the PHRASE (the owner's rule), not of whatever came last: appending it to the previous
                   exclusion made "=a !nba !^" keep the phrase "a" and an exclusion "nba !^", i.e. a keyword that
                   matched more than the rule says. */
                else parts[0] = parts[0] + " !" + rawParts[i]
            }
            fun form(x: String) = if (!foldAll && accented(x)) normExact(x) else norm(x)
            excl = parts.drop(1).mapNotNull {
                var x = it.trim(); val w = x.startsWith("="); if (w) x = x.substring(1)
                val t = form(x); if (t.isEmpty()) null else Ex(t, w, !foldAll && accented(x))
            }
            var r = parts[0].trim()
            mode = when {
                r.startsWith("=") -> { r = r.substring(1); 1 }
                r.startsWith("^") -> { r = r.substring(1); 2 }
                else -> 0
            }
            exact = !foldAll && accented(r)
            phrase = form(r)
            /* only an empty phrase keeps the regex (it matches any boundary); a real phrase uses wordHit, like injection.js */
            wordRe = if (mode == 1 && phrase.isEmpty())
                Regex("(^|[^\\p{L}\\p{N}\\p{M}])([^\\p{L}\\p{N}\\p{M}]|$)")
            else null
        }
        /** The rule in the box's own syntax but already normalised: "=phrase", "^phrase" or "phrase", then " !ex" per
            exclusion (" !=" for a whole-word one). The page splits it without normalising anything again, and it is the
            same length as the line the user typed, so the injected config does not grow (docs/KEYWORD-MEMORY.md). */
        internal fun canonical(): String {
            val sb = StringBuilder(phrase.length + 8 * excl.size)
            if (mode == 1) sb.append('=') else if (mode == 2) sb.append('^')
            sb.append(phrase)
            for (e in excl) { sb.append(" !"); if (e.word) sb.append('='); sb.append(e.text) }
            return sb.toString()
        }
        /** true when any part of the rule needs the exact form of a page text. */
        val needsExact: Boolean get() = exact || excl.any { it.exact }
        /** A raw text: both forms are built here (the String form is the one tests and KeywordLint use). */
        fun matches(text: String): Boolean = matches(Hay.of(text))
        fun matches(h: Hay): Boolean {
            val hay = if (exact) h.exact else h.fold
            if (hay.isEmpty()) return false
            val hit = when (mode) {
                1 -> if (wordRe != null) wordRe.containsMatchIn(hay) else wordHit(phrase, hay)
                2 -> hay.startsWith(phrase)
                else -> hay.contains(phrase)
            }
            return hit && excl.none { it.hits(h) }
        }
    }

    /* ---------- renderer classification ---------- */

    private val SHORTS_KEYS: Set<String> get() = RendererKeys.shorts
    /** Card kinds that always navigate to a watch page (the JSON side of injection.js's a[href*="/watch?v="] test). */
    private val PLAIN_VIDEO_KEYS: Set<String> get() = RendererKeys.plainVideo
    /** A regular (non-Shorts) video card anywhere in the subtree. A Shorts card's own inlinePlayerData carries a watchEndpoint
        payload (real api-mob-search), so Shorts subtrees are not entered. */
    internal fun hasPlainVideoLeaf(node: Any?, depth: Int = 0): Boolean {
        if (node == null || depth > 8) return false
        return when (node) {
            is JSONObject -> {
                var found = false
                for (k in node.keys()) {
                    if (k in PLAIN_VIDEO_KEYS) { found = true; break }
                    if (k == "videoWithContextRenderer" && node.optJSONObject(k)?.optJSONObject("navigationEndpoint")?.has("watchEndpoint") == true) { found = true; break }
                    if (k == "lockupViewModel" && node.optJSONObject(k)?.optString("contentType") !in LIST_LOCKUP_TYPES) { found = true; break }
                    if (k in SHORTS_LEAF_KEYS) continue
                    val v = node.opt(k)
                    if ((v is JSONObject || v is JSONArray) && hasPlainVideoLeaf(v, depth + 1)) { found = true; break }
                }
                found
            }
            is JSONArray -> { var found = false; for (i in 0 until node.length()) if (hasPlainVideoLeaf(node.opt(i), depth + 1)) { found = true; break }; found }
            else -> false
        }
    }
    /** Leaf renderers that only exist for Shorts; a section holding one is a Shorts shelf. */
    private val SHORTS_LEAF_KEYS: Set<String> get() = RendererKeys.shortsLeaf

    /** A videoWithContextRenderer that is a Short: its navigationEndpoint is a reelWatchEndpoint (real mobile search, api-mob-search: 10 of 19 cards; a normal card has watchEndpoint). */
    internal fun isReelVideoCard(r: JSONObject?): Boolean = r?.optJSONObject("navigationEndpoint")?.has("reelWatchEndpoint") == true

    internal fun hasShortsLeaf(node: Any?, depth: Int = 0): Boolean {
        if (node == null || depth > 8) return false
        when (node) {
            is JSONObject -> {
                for (k in node.keys()) {
                    if (k in SHORTS_LEAF_KEYS) return true
                    if (k == "iconType" && node.optString(k).contains("SHORTS")) return true
                    val v = node.opt(k)
                    if ((v is JSONObject || v is JSONArray) && hasShortsLeaf(v, depth + 1)) return true
                }
            }
            is JSONArray -> for (i in 0 until node.length()) if (hasShortsLeaf(node.opt(i), depth + 1)) return true
        }
        return false
    }
    private val VIDEO_KEYS: Set<String> get() = RendererKeys.video
    /** Judged by keyword inside a richItemRenderer: the video kinds plus the playlist/radio kinds (their own switches act first, see shouldRemove). */
    private val RICH_KW_KEYS: Set<String> get() = VIDEO_KEYS + setOf("playlistRenderer", "compactPlaylistRenderer", "radioRenderer")
    /** The user's own content: Library, History, playlists. Playlists and Show-only topics are not applied there. */
    private val LIBRARY_PATH = Regex("^/(feed/(library|history|playlists|you)|playlist)(?:[/?#]|$)")
    /** A /watch opened on the user's own list: list=PL (playlist), LL (liked), WL (watch later). A Mix is RD...: not own content. Same rule as injection.js ownWatch(). */
    private val OWN_WATCH_PATH = Regex("^/watch(?=[/?#]|$)[^#]*[?&]list=(PL|LL|WL)")
    fun isLibraryPath(path: String): Boolean = LIBRARY_PATH.containsMatchIn(path) || OWN_WATCH_PATH.containsMatchIn(path)
    private val LIBRARY_BODY = Regex("\"browseId\"\\s*:\\s*\"(FElibrary|FEhistory|FEplaylist_aggregation|VL[^\"]*)\"")
    /** The /next request of a watch on an own list carries playlistId PL... / LL / WL (a Mix is RD...). */
    private val OWN_LIST_BODY = Regex("\"playlistId\"\\s*:\\s*\"(PL|LL|WL)")
    fun isLibraryBody(body: String): Boolean = LIBRARY_BODY.containsMatchIn(body) || OWN_LIST_BODY.containsMatchIn(body)

    private val BROWSE_ID = Regex("\"browseId\"\\s*:\\s*\"([^\"]*)\"")
    fun browseIdOf(body: String): String? = BROWSE_ID.find(body)?.groupValues?.get(1)

    /** Is this request about a channel page? A browse request names its page in the body (UC... = channel), and that wins over
     *  the Referer, which on a single-page navigation is still the page the user came from. A continuation (scroll) has no
     *  browseId: its Referer is the page being scrolled. */
    fun isChannelContext(reqPath: String, refererPath: String, body: String): Boolean {
        if (isChannelPath(reqPath)) return true
        val id = browseIdOf(body)
        if (id != null) return id.startsWith("UC")
        return isBrowseContinuation(reqPath, body) && isChannelPath(refererPath)
    }

    /** A scroll of a browse page: /youtubei/v1/browse with a continuation token and no browseId. Only here is the Referer the page being scrolled;
     *  a search, a next (watch page) or a guide request sent from a channel or Library page still carries that page's Referer, because the
     *  document URL changes only after the navigation. */
    fun isBrowseContinuation(reqPath: String, body: String): Boolean =
        reqPath.substringBefore('?').endsWith("/youtubei/v1/browse") && browseIdOf(body) == null && body.contains("\"continuation\"")

    /** Library / History / playlists: by the browse request's id, or for a scroll of such a page (no browseId) by the Referer. */
    fun isLibraryContext(reqPath: String, refererPath: String, body: String): Boolean =
        isLibraryPath(reqPath) || isLibraryBody(body) || (isBrowseContinuation(reqPath, body) && isLibraryPath(refererPath))

    private val TITLE_KEYS = setOf("title", "headline")
    private val CHANNEL_KEYS = setOf(
        "bylineText", "ownerText", "longBylineText", "shortBylineText", "subtitle"
    )

    private fun collectText(node: Any?, out: StringBuilder, depth: Int = 0) {
        if (depth > 12 || node == null) return
        when (node) {
            is JSONObject -> {
                node.optString("simpleText").takeIf { it.isNotEmpty() }?.let { out.append(it).append(' ') }
                val runs = node.optJSONArray("runs")
                /* runs are pieces of one string ("Py" + "thon" shows as "Python", the page script reads textContent): no separator inside, one after the last */
                if (runs != null && runs.length() > 0) {
                    for (i in 0 until runs.length()) out.append(runs.optJSONObject(i)?.optString("text") ?: "")
                    out.append(' ')
                }
                node.optString("content").takeIf { it.isNotEmpty() }?.let { out.append(it).append(' ') }
                for (k in node.keys()) {
                    if (k == "runs" || k == "simpleText" || k == "content") continue
                    val v = node.opt(k)
                    if (v is JSONObject || v is JSONArray) collectText(v, out, depth + 1)
                }
            }
            is JSONArray -> for (i in 0 until node.length()) collectText(node.opt(i), out, depth + 1)
        }
    }

    /** Subtrees of a metadata card that hold commands, menus and labels, never the card title: the real collaborators sheet is a listItemViewModel.title / panelHeaderViewModel.title under navigationEndpoint/onTap. */
    private val NON_TITLE_SUBTREES = setOf("menuButton", "onTap", "commandRuns", "innertubeCommand", "navigationEndpoint", "serviceEndpoint", "accessibility")

    /** Collects only title/headline text from a subtree (view counts, descriptions ignored). */
    private fun collectTitleFields(node: Any?, out: StringBuilder, depth: Int = 0) {
        if (depth > 12 || node == null) return
        when (node) {
            is JSONObject -> for (k in node.keys()) {
                val v = node.opt(k)
                if (k in TITLE_KEYS) collectText(v, out)
                /* the card's menu (real lockupViewModel: menuButton...listItemViewModel.title "Save to Watch later") is not part of the title */
                else if (k in NON_TITLE_SUBTREES) continue
                else if (v is JSONObject || v is JSONArray) collectTitleFields(v, out, depth + 1)
            }
            is JSONArray -> for (i in 0 until node.length()) collectTitleFields(node.opt(i), out, depth + 1)
        }
    }

    private fun textOf(r: JSONObject): String = textOf(r, true)

    /** Title side only: what injection.js reads as the card title. Title and channel are judged separately, never as one joined string. */
    private fun titleTextOf(r: JSONObject): String = textOf(r, false)

    private fun textOf(r: JSONObject, withChannel: Boolean): String {
        val sb = StringBuilder(256)
        for (k in r.keys()) {
            when {
                k in TITLE_KEYS || (withChannel && k in CHANNEL_KEYS) -> collectText(r.opt(k), sb)
                /* Only the primary text of overlayMetadata is the title; secondaryText is
                   "channel - views - duration" and must not feed keyword matching. */
                k == "overlayMetadata" -> collectText(r.optJSONObject(k)?.opt("primaryText"), sb)
                /* In metadata subtrees (lockupViewModel) collect title/headline text only;
                   view counts and descriptions live in sibling fields. */
                k == "metadata" -> collectTitleFields(r.opt(k), sb)
            }
        }
        return sb.toString()
    }

    private fun channelTextOf(r: JSONObject): String {
        val sb = StringBuilder(64)
        for (k in r.keys()) if (k in CHANNEL_KEYS) collectText(r.opt(k), sb)
        lockupVideoChannel(r)?.let { sb.append(it).append(' ') }
        return sb.toString()
    }

    /** lockupViewModel contentTypes whose first metadata row starts with the channel name: VIDEO (real capture lockupViewModel-playlist-blender2) and PLAYLIST/COURSE
     *  (real-ch-3Blue1Brown: row 0 = ["3Blue1Brown", "Danh sách phát"|"Khoá học"], also "Khan Academy" for a playlist of another channel). PODCAST is left out: its row 0 holds
     *  one name ("Grant Sanderson", "Ben, Ben and Blue") and nothing in the corpus shows that name is a channel. MOVIE has no capture with that row. */
    private val CHANNEL_ROW_LOCKUP_TYPES = setOf("LOCKUP_CONTENT_TYPE_VIDEO", "LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_COURSE")
    /** Playlist-like lockups: the hidePlaylist / hideMixes switches act on all of them (their contentId is PL..., a Mix is RD...). */
    private val LIST_LOCKUP_TYPES = setOf("LOCKUP_CONTENT_TYPE_PLAYLIST", "LOCKUP_CONTENT_TYPE_COURSE", "LOCKUP_CONTENT_TYPE_PODCAST")

    /** The channel of a lockup keeps in the first part of the first metadata row (row 2 is views and age). Other shapes and types are not read.
     *  A channel page puts its STATS there instead ("2,7 Tr lượt xem" + "13 giờ trước", real chv capture 2026-12-14), so a stats first part
     *  is not a channel: read as one it gave every card a channel nobody typed - a channel keyword never matched (keyword "marques" removed
     *  2 of 30 on that page) while a keyword like "tr" hid all 30. Empty hands the card to Blocker.pageChannel on a channel page. */
    /* Matched on norm(t): the capture stores the words decomposed (NFD), so the literal ư/ợ/ờ forms never matched raw text. */
    private val STATS_PART = Regex(
        "^\\s*(?:[\\d.,]+\\s*(?:[kmb]|tr|nghin|trieu)?\\s*)?(?:luot xem|views?)\\b" +
            "|^\\s*\\d+\\s*\\S+\\s*(?:truoc|ago)\\b" +
            "|^\\s*\\d+\\s*(?:videos?|bai hat|tap|shorts?)\\b" +
            "|^(?:playlist|mix|album|podcast|course|view full playlist|danh sach phat)$" +
            "|^\\s*\\d+(?:[.,]\\d+)?\\s*[kmb]?(?:\\s*(?:watching|viewers?|nguoi xem))?\\s*$",   /* a count, a badge or "19K watching" is not a channel */
        RegexOption.IGNORE_CASE
    )
    private fun lockupVideoChannel(r: JSONObject): String? {
        if (r.optString("contentType") !in CHANNEL_ROW_LOCKUP_TYPES) return null
        val rows = r.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")?.optJSONObject("metadata")
            ?.optJSONObject("contentMetadataViewModel")?.optJSONArray("metadataRows") ?: return null
        val part = rows.optJSONObject(0)?.optJSONArray("metadataParts")?.optJSONObject(0) ?: return null
        val t = part.optJSONObject("text")?.optString("content")?.takeIf { it.isNotEmpty() } ?: return null
        return if (STATS_PART.containsMatchIn(norm(t))) null else t
    }

    /** Hide keywords/channels plus Show-only topics (a video stays only if it matches one). */
    /** Channel pages: /@name, /channel/, /c/, /user/. */
    fun isChannelPath(path: String): Boolean =
        Regex("^/(@[^/?#]+|channel/|c/|user/)").containsMatchIn(path)

    /** A channel name as the whitelist compares it: normalised like every other text, whitespace collapsed, and the suffixes a
        channel name carries on YouTube dropped (" - Topic", "VEVO"). A name that is empty after that is not a name. */
    internal val WHITE_SUFFIX = Regex("(?:\\s*[-\u2013\u2014]\\s*topic|\\s*vevo)$")
    fun whiteName(raw: String): String = WHITE_SUFFIX.replace(norm(raw).trim(), "").trim()

    class Blocker(cfg: Config, exemptShow: Boolean = false, /** the channel a channel page's own videos belong to; see channelPageName */ val pageChannel: String = "") {
        private fun kws(l: List<String>) = l.map { Kw(it) }.filter { it.phrase.isNotEmpty() }
        private fun chans(l: List<String>) = l.map { Kw("=" + it.trim().trimStart('=', '^'), true) }.filter { it.phrase.isNotEmpty() }
        val hideKw = kws(cfg.keywords)
        val hideCh = chans(cfg.hideChannels)
        val showKw = if (exemptShow) emptyList() else kws(cfg.showKeywords)
        val showCh = if (exemptShow) emptyList() else chans(cfg.showChannels)
        /** Channel whitelist: only the channels named here stay. Empty list = the mode does nothing (an empty box must not blank the page). */
        val white = cfg.whitelist.map { whiteName(it) }.filter { it.isNotEmpty() }.toSet()
        val whiteOn = cfg.whitelistOn && white.isNotEmpty()
        val showActive = showKw.isNotEmpty() || showCh.isNotEmpty()
        val exempt = exemptShow
        /* the whitelist is a rule of its own: with no keywords it must still be asked about every card */
        val active = hideKw.isNotEmpty() || hideCh.isNotEmpty() || showActive || whiteOn
        /** true when some keyword rule carries an accent of its own: only then is the exact form of a card's text built. */
        val needsExact = (hideKw + showKw).any { it.needsExact }
        /** In-place edits that are not a whole-element removal (e.g. the Mix hero of a search card): the tree changed, so it must be re-serialised. */
        @JvmField var edited = 0
        /** A card dropped only because its channel is not on the whitelist (counted apart from the keyword hits). */
        @JvmField var whiteHit = false
        /** Why cards were dropped: a hide keyword/channel ("kw") or a Show-only topic that nothing matched ("topic").
            The empty-state page names the filter that really hid the results (the owner 2026-12-10: it blamed the keyword filter for a topic). */
        @JvmField var kwHit = false
        @JvmField var topicHit = false
        /** Container shelf (reelShelfRenderer): hide keywords/channels only. Show judges the items one by one -
            a show-matching Short keeps its shelf (injection.js keeps a card whose title/channel matches show, line "anyOf(showKw, ...)"). */
        fun blocksContainer(title: String, channel: String) = blocksContainer(Hay.of(title), Hay.of(channel))
        fun blocksContainer(title: Hay, channel: Hay): Boolean {
            if (title.isEmpty && channel.isEmpty) return false
            fun kw(k: Kw) = (!title.isEmpty && k.matches(title)) || (!channel.isEmpty && k.matches(channel))
            if (hideKw.any { kw(it) } || (!channel.isEmpty && hideCh.any { it.matches(channel) })) { kwHit = true; return true }
            return false
        }
        /** Same rule as cardBlocked in injection.js: a keyword is tried on the title and on the channel separately (a phrase never spans both, ^ means start of the title). */
        fun blocks(title: String, channel: String) = blocks(Hay.of(title), Hay.of(channel))
        fun blocks(title: Hay, channel: Hay): Boolean {
            if (title.isEmpty && channel.isEmpty) return false
            fun kw(k: Kw) = (!title.isEmpty && k.matches(title)) || (!channel.isEmpty && k.matches(channel))
            /* both causes can hold for one card (a hide keyword AND falling outside the Show-only topic): the empty-state
               page must then say "both", so the keyword test may not short-circuit the topic test
               (the owner 2026-12-10: a card that hit both showed the keyword wording) */
            val byKw = hideKw.any { kw(it) } || (!channel.isEmpty && hideCh.any { it.matches(channel) })
            val byTopic = showActive && !(showKw.any { kw(it) } || (!channel.isEmpty && showCh.any { it.matches(channel) }))
            if (byKw) kwHit = true
            if (byTopic) topicHit = true
            /* the whitelist never guesses: a card whose channel this filter cannot name stays (better a leak than hiding a
               channel the user wanted to watch) */
            val byWhite = whiteOn && !channel.isEmpty && whiteName(channel.fold).let { it.isNotEmpty() && it !in white }
            if (byWhite) whiteHit = true
            return byKw || byTopic || byWhite
        }
    }

    /** The page config's parsed keyword list: one entry per rule, [mode, phrase, excl text, excl word flag, ...].
        Same normalisation the matcher uses (Kw), so the page never parses a line twice.
        `chan` is the channel-list transform: the name is matched as a whole word (see injection.js chanLine). */
    internal fun packForPage(lines: List<String>, chan: Boolean): org.json.JSONArray {
        /* a JSONArray of canonical lines (see Kw.canonical), flagged by Config's "kwp": the field keeps the type every reader expects */
        val arr = org.json.JSONArray()
        for (raw in lines) {
            val line = if (chan) "=" + raw.trim().trimStart('=', '^') else raw
            val kw = Kw(line, chan)
            if (kw.phrase.isEmpty()) continue
            arr.put(kw.canonical())
        }
        return arr
    }

    /** A lockup kind whose channel the filter models (VIDEO/PLAYLIST/COURSE row 0); any other renderer is judged on the page channel. */
    private fun pageChannelApplies(r: JSONObject): Boolean {
        val ct = r.optString("contentType")
        return ct.isEmpty() || ct in CHANNEL_ROW_LOCKUP_TYPES
    }
    private fun matchesKw(r: JSONObject, bl: Blocker): Boolean {
        if (!bl.active) return false
        /* A channel page's cards name no channel of their own (metadata row 1 is views + age), so the page's channel stands in for them.
           Only for the kinds whose channel this filter models: a PODCAST (and MOVIE/ALBUM) lockup has no channel row at all, and
           handing it the page channel hid 3 podcasts on the real 3Blue1Brown answer (JsonLockupKindsTest: with hideChannels
           ["3Blue1Brown"] the 1 Khan playlist and the 3 podcasts must all survive). */
        val need = bl.needsExact
        var chRaw = channelTextOf(r)
        if (norm(chRaw).isEmpty() && pageChannelApplies(r)) chRaw = bl.pageChannel
        fun hay(raw: String) = Hay(norm(raw), if (need) normExact(raw) else "")
        return bl.blocks(hay(titleTextOf(r)), hay(chRaw))
    }

    /** The channel a channel page's listed videos belong to: its browse response names it in header.pageHeaderRenderer (pageTitle, or
     *  content.pageHeaderViewModel.title) or the older header.c4TabbedHeaderRenderer.title. Only the page header is read: a watch
     *  answer's metadata.channelMetadataRenderer names the playing video's channel and must never be handed to its related cards.
     *  Real chv capture 2026-12-14: with keyword "mkbhd" 29 of 30 videos of the channel page stayed, because no card carries the name. */
    internal fun channelPageName(root: JSONObject): String {
        /* Only a CHANNEL answer may name its channel here. A playlist/album browse also carries header.pageHeaderRenderer.pageTitle
           (the playlist's title) and its cards have no byline: handing them that title hid cards nobody asked to hide
           (SearchBrowseRealTest.browseAccuracy, real browse payload: 2 non-matching cards removed). Every real channel capture
           names the channel in metadata.channelMetadataRenderer (6 of 6) or the older c4TabbedHeaderRenderer. */
        if (root.optJSONObject("metadata")?.optJSONObject("channelMetadataRenderer") == null &&
            root.optJSONObject("header")?.optJSONObject("c4TabbedHeaderRenderer") == null) return ""
        val h = root.optJSONObject("header") ?: return ""
        h.optJSONObject("pageHeaderRenderer")?.let { p ->
            p.optString("pageTitle").takeIf { it.isNotEmpty() }?.let { return norm(it) }
            val c = p.optJSONObject("content")?.optJSONObject("pageHeaderViewModel")?.optJSONObject("title")
                ?.optJSONObject("dynamicTextViewModel")?.optJSONObject("text")?.optString("content")
            if (!c.isNullOrEmpty()) return norm(c)
        }
        val t = h.optJSONObject("c4TabbedHeaderRenderer")?.optJSONObject("title")?.optString("simpleText")
        if (!t.isNullOrEmpty()) return norm(t)
        return ""
    }

    /* ---------- tree walk ---------- */

    /** lockupViewModel is also how YouTube ships playlists, courses, podcasts and Mixes (contentType PLAYLIST/COURSE/PODCAST; a Mix id starts with RD). */
    private fun isListLockup(r: JSONObject?, cfg: Config, bl: Blocker): Boolean {
        if (r == null || r.optString("contentType") !in LIST_LOCKUP_TYPES) return false
        return if (r.optString("contentId").startsWith("RD")) cfg.hideMixes else cfg.hidePlaylist && !bl.exempt
    }

    /** Same list as injection.js INAPT_SHELF (a test compares the two sources). Real search JSON: for "People also search for" the text is
     *  shelfRenderer.subtitle (the title is the topic); "Latest from X" and the Shorts/posts shelves are in the title. Compared on norm(). */
    const val INAPT_SHELF_SRC = "^(people also (search|watched|ask)|searches related to|related to your search|latest from|previously watched|from related searches|moi nguoi cung tim|nguoi dung cung tim|tim kiem lien quan|moi nhat tu|bai dang moi nhat|video shorts moi nhat|noi dung moi nhat|mua sam qua video shorts|latest shorts from|shop from shorts)"
    private val INAPT_SHELF = Regex(INAPT_SHELF_SRC)
    internal fun shelfText(o: JSONObject?): String {
        if (o == null) return ""
        o.optString("simpleText").takeIf { it.isNotEmpty() }?.let { return it }
        val r = o.optJSONArray("runs") ?: return ""
        return (0 until r.length()).joinToString("") { r.optJSONObject(it)?.optString("text") ?: "" }
    }
    private fun isInaptShelf(s: JSONObject?): Boolean {
        if (s == null) return false
        return INAPT_SHELF.containsMatchIn(norm(shelfText(s.optJSONObject("subtitle")))) ||
            INAPT_SHELF.containsMatchIn(norm(shelfText(s.optJSONObject("title"))))
    }

    /** gridShelfViewModel (mobile search Shorts shelf): the header is header.sectionHeaderViewModel.headline.content; same INAPT_SHELF rule as shelfRenderer and injection.js. No header, no match. */
    private fun isInaptGridShelf(s: JSONObject?): Boolean {
        val h = s?.optJSONObject("header")?.optJSONObject("sectionHeaderViewModel")?.optJSONObject("headline")?.optString("content") ?: return false
        return INAPT_SHELF.containsMatchIn(norm(h))
    }

    private fun shouldRemove(el: JSONObject, cfg: Config, bl: Blocker): Boolean {
        for (k in el.keys()) {
            when (k) {
                /* Home/search Shorts shelves are wrapped in a section; removing only the inner
                   shelf would leave an empty section (gap) until CSS hides it. Remove the whole
                   section. Non-Shorts shelves (richShelfRenderer for other content) stay. */
                "richSectionRenderer", "richShelfRenderer", "gridShelfViewModel", "shelfRenderer" -> {
                    /* hideShorts drops a shelf only when it is Shorts-only; a mixed shelf keeps its plain videos, filtered card by card
                       (injection.js hides a Shorts section only when no /watch card is inside; JsonHidesDefaultTest synthetic-shelves).
                       A shelf whose cards are all removed drops via isEmptiedSection either way. */
                    if (cfg.hideShorts && hasShortsLeaf(el.opt(k)) && !hasPlainVideoLeaf(el.opt(k))) return true
                    if (k == "shelfRenderer" && cfg.hideInaptShelves && isInaptShelf(el.optJSONObject(k))) return true
                    if (k == "gridShelfViewModel" && cfg.hideInaptShelves && isInaptGridShelf(el.optJSONObject(k))) return true
                }
                "radioRenderer" -> {
                    if (cfg.hideMixes) return true
                    if (matchesKw(el.optJSONObject(k) ?: continue, bl)) return true   /* hide/show keywords still apply when the Mixes switch is off */
                }
                /* Search: the card for a song/artist carries a YouTube Mix as callToAction.watchCardHeroVideoRenderer (watchEndpoint.playlistId RD...;
                   real shape from the search capture). Drop only that hero; the card header stays. Returns false: the card itself is kept. */
                "universalWatchCardRenderer" -> if (cfg.hideMixes) {
                    val card = el.optJSONObject(k)
                    val pl = card?.optJSONObject("callToAction")?.optJSONObject("watchCardHeroVideoRenderer")
                        ?.optJSONObject("navigationEndpoint")?.optJSONObject("watchEndpoint")?.optString("playlistId") ?: ""
                    if (pl.startsWith("RD") && card?.remove("callToAction") != null) bl.edited++
                }
                "playlistRenderer", "compactPlaylistRenderer" -> {
                    if (cfg.hidePlaylist && !bl.exempt) return true
                    if (matchesKw(el.optJSONObject(k) ?: continue, bl)) return true   /* hide/show keywords still apply when the playlist switch is off */
                }
                "compactRadioRenderer" -> {
                    if (cfg.hideMixes) return true
                    if (matchesKw(el.optJSONObject(k) ?: continue, bl)) return true
                }
                "gridPlaylistRenderer" -> {
                    if (cfg.hidePlaylist && !bl.exempt) return true
                    if (matchesKw(el.optJSONObject(k) ?: continue, bl)) return true
                }
                "richItemRenderer" -> {
                    val content = el.optJSONObject(k)?.optJSONObject("content") ?: continue
                    if (cfg.hideShorts && (SHORTS_KEYS.any { content.has(it) } || isReelVideoCard(content.optJSONObject("videoWithContextRenderer")))) return true
                    if (cfg.hideMixes && (content.has("radioRenderer") || content.has("compactRadioRenderer"))) return true
                    if (cfg.hidePlaylist && !bl.exempt && (content.has("playlistRenderer") || content.has("compactPlaylistRenderer") || content.has("gridPlaylistRenderer"))) return true
                    if (isListLockup(content.optJSONObject("lockupViewModel"), cfg, bl)) return true
                    if (bl.active) {
                        for (vk in RICH_KW_KEYS) {
                            val r = content.optJSONObject(vk)
                            if (r != null && matchesKw(r, bl)) return true
                        }
                    }
                }
                /* /results channel card: its name is the title; hide channel/keyword and Show-only judge that name */
                "lockupViewModel" -> {
                    val r = el.optJSONObject(k) ?: continue
                    if (isListLockup(r, cfg, bl) || matchesKw(r, bl)) return true
                }
                "compactChannelRenderer", "channelRenderer", "gridChannelRenderer" -> {
                    val r = el.optJSONObject(k) ?: continue
                    if (bl.active) { val t = textOf(r); if (bl.blocks(t, t)) return true }
                }
                /* search box suggestions (youtubei search/get_search_suggestions): a suggestion holding a hide keyword is dropped; Show-only and channel rules do not apply to a query string */
                "searchSuggestionRenderer" -> {
                    if (bl.hideKw.isNotEmpty()) {
                        val sb = StringBuilder(64); collectText(el.optJSONObject(k)?.opt("suggestion"), sb)
                        val t = sb.toString()
                        if (t.isNotEmpty() && bl.hideKw.any { it.matches(t) }) return true
                    }
                }
                in SHORTS_KEYS -> {
                    if (cfg.hideShorts) return true
                    val r = el.optJSONObject(k) ?: continue
                    /* reelShelfRenderer is a container: a Show keyword must keep a matching Short AND its shelf
                       (JsonModesTest real-ch-MKBHD: shelf titled "Shorts" held "Tinh nang ..." = show "tinh"); an emptied shelf drops via isEmptiedSection */
                    if (k == "reelShelfRenderer") { if (bl.blocksContainer(titleTextOf(r), channelTextOf(r))) return true }
                    else if (matchesKw(r, bl)) return true
                }
                in VIDEO_KEYS -> {
                    /* mobile search ships some Shorts as plain videoWithContextRenderer (navigationEndpoint.reelWatchEndpoint, url /shorts/..., overlay style SHORTS): 10 of 19 in api-mob-search */
                    if (k == "videoWithContextRenderer" && cfg.hideShorts && isReelVideoCard(el.optJSONObject(k))) return true
                    if (matchesKw(el.optJSONObject(k) ?: continue, bl)) return true
                }
            }
        }
        return false
    }

    /** Feed shelves and the array that holds their cards (Home/Subscriptions richShelfRenderer, reelShelfRenderer, search gridShelfViewModel). */
    private val SHELF_CARD_ARRAYS = mapOf("reelShelfRenderer" to "items", "richShelfRenderer" to "contents", "gridShelfViewModel" to "contents")
    private fun hasEmptyCardArray(o: JSONObject): Boolean = SHELF_CARD_ARRAYS.any { (k, a) -> o.optJSONObject(k)?.optJSONArray(a)?.length() == 0 }

    private fun isEmptiedSection(el: JSONObject): Boolean {
        if (el.length() != 1) return false
        if (hasEmptyCardArray(el)) return true
        val sec = el.optJSONObject("richSectionRenderer")?.optJSONObject("content")
        if (sec != null && hasEmptyCardArray(sec)) return true
        val isr = el.optJSONObject("itemSectionRenderer")
        if (isr?.optJSONArray("contents")?.length() == 0) return (isr.optJSONArray("continuations")?.length() ?: 0) == 0   /* a legacy section with a continuation token keeps it */
        /* channel home shelf: shelfRenderer.content.horizontalListRenderer.items (35 of 35 shelves in the real captures) */
        val content = el.optJSONObject("shelfRenderer")?.optJSONObject("content") ?: return false
        for (k in listOf("horizontalListRenderer", "verticalListRenderer"))
            if (content.optJSONObject(k)?.optJSONArray("items")?.length() == 0) return true
        return false
    }

    /** walk() goes no deeper than this (real YouTube data is ~30 levels); a deeper tree is left untouched, see processChecked. */
    const val MAX_WALK_DEPTH = 200
    private class DepthExceeded : RuntimeException(null, null, false, false)
    private val depthSkipCount = java.util.concurrent.atomic.AtomicInteger(0)
    /** How many answers were left unfiltered because they nested deeper than MAX_WALK_DEPTH (since start). */
    fun depthSkips(): Int = depthSkipCount.get()
    /** [filtered] is false when the answer went through untouched because it was too deep (callers must not count it as a filtered JSON). */
    class Outcome(val text: String, val filtered: Boolean)

    private fun walk(node: Any?, cfg: Config, bl: Blocker, depth: Int = 0): Int {
        if (depth > MAX_WALK_DEPTH) throw DepthExceeded()
        var removed = 0
        when (node) {
            is JSONArray -> {
                for (i in node.length() - 1 downTo 0) {
                    val el = node.opt(i)
                    if (el is JSONObject && shouldRemove(el, cfg, bl)) {
                        node.remove(i); removed++
                    } else if (el is JSONObject || el is JSONArray) {
                        val r = walk(el, cfg, bl, depth + 1)
                        removed += r
                        /* a section the filter just emptied would stay as an empty shell (a gap); drop it with its items */
                        if (r > 0 && el is JSONObject && isEmptiedSection(el)) { node.remove(i); removed++ }
                    }
                }
            }
            is JSONObject -> {
                for (k in node.keys()) removed += walk(node.opt(k), cfg, bl, depth + 1)
            }
        }
        return removed
    }

    /* ---------- compact writer ---------- */

    /* Serialisation of a tree the filter changed. JSONObject.toString() builds a StringWriter plus a JSONStringer and
       quotes every value through it; on a 200 KB answer that is ~3.6 ms of the filter's time (JsonLatencyTest, p50).
       This writer produces the same bytes by construction: the same key order (keys()), the same string quoting
       (JSONObject.quote) and the same number formatting (JSONObject.numberToString), which are the platform's own on
       both the JVM and Android. Strings with nothing to escape are appended raw (quote() escapes only < 0x20, '"',
       '\\', '/' and a few Unicode ranges, so the raw path is limited to printable ASCII without those three). */
    internal fun appendQuoted(sb: StringBuilder, s: String) {
        var plain = true
        for (i in s.indices) {
            val c = s[i]
            if (c < ' ' || c > '~' || c == '"' || c == '\\' || c == '/') { plain = false; break }
        }
        if (plain) sb.append('"').append(s).append('"') else sb.append(JSONObject.quote(s))
    }

    internal fun writeJson(node: Any?, sb: StringBuilder, depth: Int) {
        if (depth > MAX_WALK_DEPTH + 4) throw DepthExceeded()
        when (node) {
            null, JSONObject.NULL -> sb.append("null")
            is JSONObject -> {
                sb.append('{')
                var first = true
                for (k in node.keys()) {
                    if (!first) sb.append(',')
                    first = false
                    appendQuoted(sb, k)
                    sb.append(':')
                    writeJson(node.opt(k), sb, depth + 1)
                }
                sb.append('}')
            }
            is JSONArray -> {
                sb.append('[')
                for (i in 0 until node.length()) {
                    if (i > 0) sb.append(',')
                    writeJson(node.opt(i), sb, depth + 1)
                }
                sb.append(']')
            }
            is String -> appendQuoted(sb, node)
            is Boolean -> sb.append(node)
            is Number -> sb.append(JSONObject.numberToString(node))
            else -> appendQuoted(sb, node.toString())
        }
    }

    /* ---------- fast strict parser ---------- */

    /* The platform parser (JSONTokener -> JSONObject) costs ~2.5 ms of a 202 KB answer, more than everything else the
       filter does (JsonLatencyTest). This one builds the same JSONObject/JSONArray graph in one pass over the string.
       It accepts strict RFC 8259 only: anything else (single quotes, unquoted keys, trailing commas, comments, bad
       escapes, raw control characters, out-of-range numbers, nesting past MAX_PARSE_DEPTH) throws and processChecked
       falls back to the platform parser, so its lenient behaviour is unchanged for those bodies.
       Numbers and key order stay the platform's: integers become Integer/Long exactly as JSONObject.stringToNumber does,
       decimals and exponents are handed to the platform's own JSONTokener, and keys are inserted in source order into the
       same map type the platform's parser uses, so serialize() output is byte-identical. */
    private const val MAX_PARSE_DEPTH = 256
    private class BadJson(msg: String) : RuntimeException(msg)

    private class FastJson(private val s: String) {
        private var i = 0
        fun parse(): Any? {
            val v = value(0)
            ws()
            if (i != s.length) throw BadJson("trailing data at $i")
            return v
        }
        private fun ws() { while (i < s.length) { val c = s[i]; if (c == ' ' || c == '\n' || c == '\r' || c == '\t') i++ else return } }
        private fun value(depth: Int): Any? {
            if (depth > MAX_PARSE_DEPTH) throw BadJson("too deep")
            ws()
            if (i >= s.length) throw BadJson("eof")
            return when (val c = s[i]) {
                '{' -> obj(depth)
                '[' -> arr(depth)
                '"' -> str()
                't' -> { lit("true"); true }
                'f' -> { lit("false"); false }
                'n' -> { lit("null"); JSONObject.NULL }
                else -> if (c == '-' || c in '0'..'9') num() else throw BadJson("value at $i")
            }
        }
        private fun lit(word: String) {
            if (i + word.length > s.length || !s.regionMatches(i, word, 0, word.length)) throw BadJson("literal at $i")
            i += word.length
        }
        private fun obj(depth: Int): JSONObject {
            i++
            val o = JSONObject()
            ws()
            if (i < s.length && s[i] == '}') { i++; return o }
            while (true) {
                ws()
                if (i >= s.length || s[i] != '"') throw BadJson("key at $i")
                val k = str()
                ws()
                if (i >= s.length || s[i] != ':') throw BadJson("colon at $i")
                i++
                /* the platform parser refuses a duplicate key (putOnce): such a body must keep falling back to it */
                if (o.has(k)) throw BadJson("duplicate key")
                o.put(k, value(depth + 1))
                ws()
                if (i >= s.length) throw BadJson("eof in object")
                when (s[i]) {
                    ',' -> { i++; ws(); if (i < s.length && s[i] == '}') throw BadJson("trailing comma") }
                    '}' -> { i++; return o }
                    else -> throw BadJson("separator at $i")
                }
            }
        }
        private fun arr(depth: Int): JSONArray {
            i++
            val a = JSONArray()
            ws()
            if (i < s.length && s[i] == ']') { i++; return a }
            while (true) {
                a.put(value(depth + 1))
                ws()
                if (i >= s.length) throw BadJson("eof in array")
                when (s[i]) {
                    ',' -> { i++; ws(); if (i < s.length && s[i] == ']') throw BadJson("trailing comma") }
                    ']' -> { i++; return a }
                    else -> throw BadJson("separator at $i")
                }
            }
        }
        private fun str(): String {
            i++
            var start = i
            var sb: StringBuilder? = null
            while (true) {
                if (i >= s.length) throw BadJson("unterminated string")
                val c = s[i]
                if (c == '"') {
                    val out = if (sb == null) s.substring(start, i) else sb!!.append(s, start, i).toString()
                    i++
                    return out
                }
                if (c == '\\') {
                    val b = sb ?: StringBuilder(i - start + 16).also { sb = it }
                    b.append(s, start, i)
                    i++
                    if (i >= s.length) throw BadJson("escape eof")
                    when (val e = s[i]) {
                        '"' -> b.append('"')
                        '\\' -> b.append('\\')
                        '/' -> b.append('/')
                        'b' -> b.append('\b')
                        'f' -> b.append('\u000C')
                        'n' -> b.append('\n')
                        'r' -> b.append('\r')
                        't' -> b.append('\t')
                        'u' -> {
                            if (i + 4 >= s.length) throw BadJson("short \\u")
                            var cp = 0
                            for (k in 1..4) {
                                val h = hex(s[i + k]) ?: throw BadJson("bad \\u")
                                cp = (cp shl 4) or h
                            }
                            b.append(cp.toChar())
                            i += 4
                        }
                        else -> throw BadJson("escape '$e'")
                    }
                    i++
                    start = i
                } else if (c < ' ') {
                    throw BadJson("control character in string")
                } else {
                    i++
                }
            }
        }
        private fun num(): Any {
            val start = i
            if (s[i] == '-') i++
            if (i >= s.length) throw BadJson("number eof")
            if (s[i] == '0') i++
            else if (s[i] in '1'..'9') { while (i < s.length && s[i] in '0'..'9') i++ }
            else throw BadJson("number at $i")
            var decimal = false
            if (i < s.length && s[i] == '.') {
                decimal = true; i++
                if (i >= s.length || s[i] !in '0'..'9') throw BadJson("fraction at $i")
                while (i < s.length && s[i] in '0'..'9') i++
            }
            if (i < s.length && (s[i] == 'e' || s[i] == 'E')) {
                decimal = true; i++
                if (i < s.length && (s[i] == '+' || s[i] == '-')) i++
                if (i >= s.length || s[i] !in '0'..'9') throw BadJson("exponent at $i")
                while (i < s.length && s[i] in '0'..'9') i++
            }
            val tok = s.substring(start, i)
            /* decimals and exponents: the platform's own number rules (range check, Double/BigDecimal choice).
               "-0" is the platform's own special case too (it parses to -0.0, not to Integer 0). */
            if (decimal || tok == "-0") return org.json.JSONTokener(tok).nextValue()
            return tok.toIntOrNull() ?: tok.toLongOrNull() ?: org.json.JSONTokener(tok).nextValue()
        }
    }

    private fun hex(c: Char): Int? = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> null
    }

    /** Strict fast parse; throws on anything the strict grammar does not accept, so callers fall back to the platform parser. */
    internal fun parseFast(text: String): Any? = FastJson(text).parse()

    /** [node] as compact JSON, byte-identical to the platform's JSONObject/JSONArray.toString(); falls back to it on any surprise (non-finite number, too deep). */
    internal fun serialize(node: Any?): String = try {
        val sb = StringBuilder(8192)
        writeJson(node, sb, 0)
        sb.toString()
    } catch (t: Throwable) {
        if (node == null) "null" else node.toString()
    }

    /* ---------- dead-search short cut ---------- */

    /** Kept for the tests and pins only: nothing cuts a continuation any more (the owner 2026-12-12).
     *  A search whose results all get filtered keeps paging: every continuation answers with only its continuationItemRenderer,
     *  so YouTube asks again (~0.6 s each, 13-18 times) before it draws "No more results". After this many consecutive
     *  continuation responses that the filter emptied completely, the next one loses its continuation token (continuationItemRenderer; continuationItemViewModel on mobile surfaces such as playlist continuations) and the page ends. */
    const val EMPTY_STREAK_MAX = 5
    /** Show-only: nearly every page is fully filtered by design, so 5 ended a list at #6 with the match at #9 (rig T23). 20 pages is
     *  about 12 s at ~0.6 s per continuation: a dead Show-only feed still ends (an endless home feed would otherwise scroll forever),
     *  and a match up to twice as deep as the one seen is reached. */
    const val SHOW_EMPTY_STREAK_MAX = 20
    private val emptyStreak = java.util.concurrent.atomic.AtomicInteger(0)
    fun resetEmptyStreak() { emptyStreak.set(0) }

    private val ITEM_LEAF_KEYS: Set<String> = VIDEO_KEYS + SHORTS_KEYS + setOf(
        "radioRenderer", "compactRadioRenderer", "playlistRenderer", "compactPlaylistRenderer", "gridPlaylistRenderer",
        "channelRenderer", "gridChannelRenderer", "compactChannelRenderer"
    )

    private fun hasItemLeaf(node: Any?, depth: Int = 0): Boolean {
        if (node == null || depth > 14) return false
        when (node) {
            is JSONObject -> for (k in node.keys()) {
                if (k in ITEM_LEAF_KEYS) return true
                val v = node.opt(k)
                if ((v is JSONObject || v is JSONArray) && hasItemLeaf(v, depth + 1)) return true
            }
            is JSONArray -> for (i in 0 until node.length()) if (hasItemLeaf(node.opt(i), depth + 1)) return true
        }
        return false
    }

    private fun collectContinuationArrays(node: Any?, out: MutableList<JSONArray>, depth: Int = 0) {
        if (node == null || depth > 14) return
        when (node) {
            is JSONObject -> for (k in node.keys()) {
                val v = node.opt(k)
                if (k == "continuationItems" && v is JSONArray) out.add(v)
                else if (v is JSONObject || v is JSONArray) collectContinuationArrays(v, out, depth + 1)
            }
            is JSONArray -> for (i in 0 until node.length()) collectContinuationArrays(node.opt(i), out, depth + 1)
        }
    }

    /** Counts fully emptied continuation responses; true when a continuation token (continuationItemRenderer, or continuationItemViewModel on mobile surfaces) was cut from [root]. */
    private fun emptyStreakStep(root: JSONObject, text: String, removed: Int): Boolean {
        if (!text.contains("\"continuationItems\"")) { emptyStreak.set(0); return false }  // a first page or other response starts over
        val arrays = ArrayList<JSONArray>()
        collectContinuationArrays(root, arrays)
        if (arrays.isEmpty()) return false
        if (arrays.any { hasItemLeaf(it) }) { emptyStreak.set(0); return false }  // a card survived
        if (removed == 0) return false   // nothing to filter here: not a filtered-out page
        emptyStreak.incrementAndGet()
        /* the owner 2026-12-12: the app never ends a page it filtered. A search whose batches are all blocked keeps its
           continuation token, so YouTube keeps asking and the next batch is pulled until an unblocked card survives. */
        return false
    }

    /** [text] with every number outside strings that org.json cannot hold (exponent of 4+ digits, or a mantissa of 300+ digits) replaced by 0; null when there was none. */
    internal fun neutralizeHugeNumbers(text: String): String? {
        val sb = StringBuilder(text.length); var i = 0; var changed = false; var inStr = false
        while (i < text.length) {
            val c = text[i]
            if (inStr) { sb.append(c); if (c == '\\' && i + 1 < text.length) { sb.append(text[i + 1]); i += 2; continue }; if (c == '"') inStr = false; i++; continue }
            if (c == '"') { inStr = true; sb.append(c); i++; continue }
            if (c == '-' || c in '0'..'9') {
                var j = i + 1
                while (j < text.length && (text[j] in '0'..'9' || text[j] == '.' || text[j] == 'e' || text[j] == 'E' || text[j] == '+' || text[j] == '-')) j++
                val tok = text.substring(i, j)
                val e = tok.indexOfFirst { it == 'e' || it == 'E' }
                val expDigits = if (e >= 0) tok.substring(e + 1).trimStart('+', '-').length else 0
                val mantissa = if (e >= 0) e else tok.length
                /* a 3-digit exponent overflows a double too (1e309 .. 1e999): Android's org.json refuses any number outside the double range */
                val outOfRange = tok.toDoubleOrNull()?.isInfinite() == true
                if (expDigits >= 4 || mantissa >= 300 || outOfRange) { sb.append('0'); changed = true } else sb.append(tok)
                i = j; continue
            }
            sb.append(c); i++
        }
        return if (changed) sb.toString() else null
    }

    private fun nonFinite(v: Any?): Boolean = (v is Double && !v.isFinite()) || (v is Float && !v.isFinite())
    private fun fixNonFinite(node: Any?, depth: Int) {
        if (depth > MAX_WALK_DEPTH + 1) return
        when (node) {
            is JSONArray -> for (i in 0 until node.length()) { val v = node.opt(i); if (nonFinite(v)) node.put(i, 0) else fixNonFinite(v, depth + 1) }
            is JSONObject -> for (k in node.keys().asSequence().toList()) { val v = node.opt(k); if (nonFinite(v)) node.put(k, 0) else fixNonFinite(v, depth + 1) }
        }
    }

    /** Requests whose JSON answer the proxy may rewrite: every /youtubei/ call, and the search-box suggest call (real: suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&q=..., application/json). */
    fun isApiPath(path: String): Boolean = path.contains("/youtubei/") || isSuggestPath(path)
    fun isSuggestPath(path: String): Boolean = path.substringBefore('?').endsWith("/complete/search")

    /** The suggest answer is a bare array: ["blen",[["blender tutorial",0,[512,433]],...],{"k":1}] (real capture tests/fixtures/suggest-real.json).
     *  A suggestion holding a hide keyword is dropped; Show-only and channel rules do not apply to a query string (same rule as searchSuggestionRenderer).
     *  Anything else (no hide keyword, not that shape, nothing removed) comes back as the original text. */
    fun processSuggest(jsonText: String): String {
        val cfg = FilterConfig.current
        if (cfg.keywords.isEmpty()) return jsonText
        return try {
            val bl = Blocker(cfg)
            if (bl.hideKw.isEmpty()) return jsonText
            val root = org.json.JSONArray(jsonText)
            val list = root.optJSONArray(1) ?: return jsonText
            var n = 0
            for (i in list.length() - 1 downTo 0) {
                val q = list.optJSONArray(i)?.optString(0).orEmpty()
                val t = norm(q)
                if (t.isNotEmpty() && bl.hideKw.any { it.matches(t) }) { list.remove(i); n++ }
            }
            if (n == 0) jsonText else serialize(root)
        } catch (t: Throwable) {
            jsonText
        }
    }

    /** Filter a youtubei JSON response. Returns the original text on any failure. */
    fun process(jsonText: String, exemptShow: Boolean = false): String = processChecked(jsonText, exemptShow).text

    /** Same as process, and says whether the filter really ran: false when the tree nested deeper than MAX_WALK_DEPTH (text comes back untouched). */
    /** [markRemoved]: the first document says how many items it cut (top-level "ytfRemoved"), so injection.js can explain a page with no card. A continuation is never marked. */
    fun processChecked(jsonText: String, exemptShow: Boolean = false, markRemoved: Boolean = false): Outcome {
        val cfg = FilterConfig.current
        if (!cfg.needsJsonFilter()) return Outcome(jsonText, false)   /* the filter is off: nothing ran, so nothing to count */
        return try {
            val root = try { parseFast(jsonText) as JSONObject } catch (t: Throwable) {
                try { JSONObject(jsonText) } catch (e: org.json.JSONException) {
                    /* org.json refuses a non-finite number (1e999): one of those must not switch the filter off for the whole answer */
                    JSONObject(neutralizeHugeNumbers(jsonText) ?: throw e)
                }
            }
            val bl = Blocker(cfg, exemptShow, channelPageName(root))
            val removed = walk(root, cfg, bl)
            val cut = emptyStreakStep(root, jsonText, removed)
            if (markRemoved && removed > 0) {
                root.put("ytfRemoved", removed)
                /* the empty state names the cause, so a Show-only topic is not reported as a keyword (the owner 2026-12-10).
                   The whitelist is a cause of its own: "whitelist" alone, or joined with "+" when several rules cut this
                   document, so a whitelist hide is never reported as a keyword hide ("both" keeps its kw+topic meaning). */
                if (bl.kwHit || bl.topicHit || bl.whiteHit) {
                    val why = listOfNotNull(
                        "kw".takeIf { bl.kwHit }, "topic".takeIf { bl.topicHit }, "whitelist".takeIf { bl.whiteHit }
                    )
                    root.put("ytfRemovedCause", if (why.size == 1) why[0] else if (why == listOf("kw", "topic")) "both" else why.joinToString("+"))
                }
            }
            /* nothing removed: give back the original text untouched (no re-serialisation, key order and escapes stay) */
            Outcome(if (removed == 0 && !cut && bl.edited == 0) jsonText else try { serialize(root) } catch (e: org.json.JSONException) {
                /* Android's parser keeps an out-of-range number inside an array as Infinity but cannot write it back: write it as 0, keep the filtered tree */
                fixNonFinite(root, 0); root.toString()
            }, true)
        } catch (d: DepthExceeded) {
            depthSkipCount.incrementAndGet()
            Outcome(jsonText, false)
        } catch (t: Throwable) {
            /* did not parse (or any other failure): the answer went through untouched, so it is not evidence that the filter ran */
            Outcome(jsonText, false)
        }
    }

    /** process + report: [onFiltered] runs only when the filter really ran (not for a too-deep tree or text that failed to parse). */
    fun processCounted(jsonText: String, exemptShow: Boolean = false, onSkipped: () -> Unit = {}, onFiltered: () -> Unit): String {
        val o = processChecked(jsonText, exemptShow)
        if (o.filtered) onFiltered() else onSkipped()
        /* A /youtubei/v1/next answer (SPA watch -> watch) carries the same playerOverlays.playerOverlayRenderer.{endScreen,autoplay}, contents.*.autoplay and
           webPrefetchData as ytInitialData (real api-desk-next capture: 1 each). Same post-steps as processInitialDataChecked; only when the filter ran. */
        return if (o.filtered) stripEndScreen(stripAutoplay(o.text, exemptShow)) else o.text
    }

    /** Filter ytInitialData embedded in HTML. */
    /** /watch ytInitialData carries playerOverlays.playerOverlayRenderer.endScreen (the end-of-video grid of suggestions; real path from the
     *  m.youtube watch fixture). With hideEndscreen on it is dropped. Not verified on a device: the player's end-of-video behaviour without it is unmeasured. */
    private fun stripEndScreen(jsonText: String): String {
        if (!FilterConfig.current.hideEndscreen || !jsonText.contains("\"endScreen\"")) return jsonText
        return try {
            val root = JSONObject(jsonText)
            val overlay = root.optJSONObject("playerOverlays")?.optJSONObject("playerOverlayRenderer") ?: return jsonText
            if (!overlay.has("endScreen")) return jsonText
            overlay.remove("endScreen")
            serialize(root)
        } catch (t: Throwable) {
            jsonText
        }
    }

    fun processInitialData(jsonText: String, exemptShow: Boolean = false): String = processInitialDataChecked(jsonText, exemptShow).text

    /** processInitialData plus the processChecked flag (false when the data nested deeper than MAX_WALK_DEPTH; depthSkips() counts it). */
    fun processInitialDataChecked(jsonText: String, exemptShow: Boolean = false): Outcome {
        val o = processChecked(jsonText, exemptShow, markRemoved = true)
        return Outcome(stripEndScreen(stripAutoplay(o.text, exemptShow)), o.filtered)
    }

    /** /watch ytInitialData carries the next video twice: contents.(single|two)ColumnWatchNextResults.autoplay (a bare watchEndpoint) and
     *  playerOverlays.playerOverlayRenderer.autoplay.playerOverlayAutoplayRenderer (the "Up next" countdown card: videoTitle, byline, videoId; real wire captures
     *  desk-watch and mob-watch). With disableAutoplay on both are dropped. With it off they are dropped when the up-next card's title or channel is blocked,
     *  so a blocked video does not autoplay (lane json-unkeyed-cards). Text without autoplay comes back untouched. */
    private fun stripAutoplay(jsonText: String, exemptShow: Boolean = false): String {
        if (!jsonText.contains("\"autoplay\"")) return jsonText
        val cfg = FilterConfig.current
        val bl = Blocker(cfg, exemptShow)
        if (!cfg.disableAutoplay && !bl.active) return jsonText
        return try {
            val root = JSONObject(jsonText)
            val overlay = root.optJSONObject("playerOverlays")?.optJSONObject("playerOverlayRenderer")
            val card = overlay?.optJSONObject("autoplay")?.optJSONObject("playerOverlayAutoplayRenderer")
            /* the card's own "title" is the label "Up next": judge videoTitle (as title) and byline (as channel) only */
            val blocked = !cfg.disableAutoplay && card != null && bl.active && matchesKw(
                JSONObject().also { j -> card.optJSONObject("videoTitle")?.let { j.put("title", it) }; card.optJSONObject("byline")?.let { j.put("bylineText", it) } }, bl)
            if (!cfg.disableAutoplay && !blocked) return jsonText
            var n = 0
            if (overlay != null && overlay.has("autoplay")) { overlay.remove("autoplay"); n++ }
            val contents = root.optJSONObject("contents")
            if (contents != null) for (k in listOf("singleColumnWatchNextResults", "twoColumnWatchNextResults")) {
                val w = contents.optJSONObject(k) ?: continue
                if (w.has("autoplay")) { w.remove("autoplay"); n++ }
            }
            /* desktop /watch also lists the up-next video in responseContext.webResponseContextExtensionData.webPrefetchData.navigationEndpoints
               (real desk-watch capture: 3 watchEndpoints, all the up-next videoId). A stripped up-next card takes its prefetch endpoints with it. */
            val vid = card?.optString("videoId").orEmpty()
            val pre = root.optJSONObject("responseContext")?.optJSONObject("webResponseContextExtensionData")?.optJSONObject("webPrefetchData")?.optJSONArray("navigationEndpoints")
            if (vid.isNotEmpty() && pre != null) for (i in pre.length() - 1 downTo 0) {
                if (pre.optJSONObject(i)?.optJSONObject("watchEndpoint")?.optString("videoId") == vid) { pre.remove(i); n++ }
            }
            if (n == 0) jsonText else serialize(root)
        } catch (t: Throwable) {
            jsonText
        }
    }

    /** Filter ytInitialPlayerResponse: drop end screen, cards and autoplay payloads. */
    fun processPlayer(jsonText: String): String = processPlayerChecked(jsonText).text

    /** processPlayer plus whether the text was understood: false when every switch is off (nothing was asked of it) or the text did
     *  not parse, so a caller can tell "nothing to strip" from "this was not the player blob" and keep looking (EmbeddedJson.NotJson). */
    fun processPlayerChecked(jsonText: String): Outcome {
        val cfg = FilterConfig.current
        if (!cfg.hideEndscreen && !cfg.hideEndcards && !cfg.disableAutoplay) return Outcome(jsonText, false)
        return try {
            val root = JSONObject(jsonText)
            if (cfg.hideEndscreen) { root.remove("endscreen"); root.remove("endScreen") }
            if (cfg.hideEndcards) root.remove("cards")
            if (cfg.disableAutoplay) root.remove("autoplay")
            Outcome(serialize(root), true)
        } catch (t: Throwable) {
            Outcome(jsonText, false)
        }
    }
}
