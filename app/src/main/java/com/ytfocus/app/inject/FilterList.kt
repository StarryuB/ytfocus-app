package com.ytfocus.app.inject

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * A downloadable filter list (like a uBlock list): the DOM selectors, the hide CSS and the keyword presets,
 * kept outside the APK so they can be fixed without a release. Parsing is strict: a list that does not
 * validate is ignored and the previous one stays active. Versions only go up.
 */
data class FilterList(
    val version: Int,
    val css: String,
    /** The "selectors" object as JSON text, substituted into injection.js. */
    val selectorsJson: String,
    val presets: List<Preset>,
    /** Remote kill switch: an accepted list with disabled=true is saved (it raises the version floor) but never applied; the bundled list stays active. */
    val disabled: Boolean = false,
    /** Versions that must never be used again: saving this list deletes a cached copy of any of them. */
    val revoke: List<Int> = emptyList(),
    /** Optional JSON renderer-key overrides (filters.json "renderers"); a group the list does not name keeps its built-in set. */
    val rendererKeys: Map<String, List<String>> = emptyMap()
) {
    /** What a 200 body is, decided before the signature is consulted (see [Companion.shapeOf]). */
    enum class Shape { LIST, NOT_A_LIST, NOT_JSON }

    companion object {
        const val SCHEMA = 1
        const val MAX_BYTES = 1_000_000
        /** Selector groups injection.js needs; each must be a non-empty string list. */
        val REQUIRED = listOf(
            "containers", "title", "channel", "shortsLink", "shortsTags", "searchResults", "searchCards",
            "watchChannel", "watchChannelBar", "shortsChannel", "comments", "autonav", "guideTitle", "guideSection"
        )
        /** Optional groups: a list without them is still valid, and injection.js keeps its built-in values for them. */
        val OPTIONAL_EVENT_KEYS = listOf("navigateFinish", "pageDataUpdated", "navigationStart")
        /** Optional selector groups: copied into the selectors JSON when the list carries them; injection.js has a built-in default
            for each, so an older list that lacks them still filters. */
        val OPTIONAL_SELECTOR_KEYS = listOf("commentText")
        /** A YouTube SPA event name: lower case, digits and dashes, no spaces and nothing that can end the script tag it is spliced into. */
        private val EVENT_NAME = Regex("^[a-z][a-z0-9-]{0,63}$")
        /** A JSON renderer key: camelCase, the shape YouTube uses (videoRenderer, reelShelfRenderer). */
        private val RENDERER_KEY = Regex("^[a-z][A-Za-z0-9]{1,63}$")

        const val MAX_VERSION = 1_000_000L
        const val MAX_DEPTH = 16
        const val MAX_PRESETS = 50
        const val MAX_KEYWORDS_TOTAL = 5000
        /** Selectors / css rules on these would hide the whole page. */
        private val EVERYTHING = Regex("^(\\*|html|body|head|:root|ytd-app|ytm-app|ytd-page-manager)$", RegexOption.IGNORE_CASE)
        /** A selector made only of bare tags ("div", "body span") hides most of the page; the same test serves selectors and CSS. "a[href]", "div.card" and "ytd-watch-metadata #channel-name a" are specific and pass. */
        private val GENERIC_TAG = Regex("^(div|span|a|p|li|ul|ol|img|section|main|header|footer|nav|button|input|svg|path)$", RegexOption.IGNORE_CASE)
        const val MAX_REVOKE = 50
        private val REMOTE_URL = Regex("url\\(\\s*['\"]?\\s*(https?:)?//", RegexOption.IGNORE_CASE)

        /** Strict UTF-8: malformed bytes give null instead of silent U+FFFD replacement. */
        fun decodeStrict(bytes: ByteArray): String? = try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
                .decode(java.nio.ByteBuffer.wrap(bytes)).toString()
        } catch (_: Exception) { null }

        /** Nesting depth of { and [ outside strings; the JSON parser would recurse that deep (stack overflow is an Error, not an Exception). */
        private fun depthOk(t: String): Boolean {
            var d = 0; var inStr = false; var esc = false
            for (ch in t) {
                if (inStr) { if (esc) esc = false else if (ch == '\\') esc = true else if (ch == '"') inStr = false; continue }
                when (ch) { '"' -> inStr = true; '{', '[' -> { d++; if (d > MAX_DEPTH) return false }; '}', ']' -> d-- }
            }
            return true
        }

        /** No control characters (css may keep tab, LF, CR) and no lone surrogates: a signed list cannot carry NUL or half a code point into the injected css, selectors or keywords. */
        internal fun strOk(s: String, allowWs: Boolean = false): Boolean {
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (Character.getType(c) == Character.CONTROL.toInt() && !(allowWs && (c == '\n' || c == '\t' || c == '\r'))) return false   /* Cc: U+0000-001F, 007F-009F */
                /* line/paragraph separators and bidi controls: no keyword, id, selector or css needs them, and RLO/RLI can make a keyword read backwards in the UI; Cf in general (ZWSP, ZWJ, ZWNJ, LRM/RLM) and Mn stay allowed */
                if (c == '\u2028' || c == '\u2029' || c in '\u202A'..'\u202E' || c in '\u2066'..'\u2069') return false
                if (Character.isHighSurrogate(c)) { if (i + 1 >= s.length || !Character.isLowSurrogate(s[i + 1])) return false; i++ }
                else if (Character.isLowSurrogate(c)) return false
                i++
            }
            return true
        }

        private fun smallInt(v: Any?, max: Long): Long? = when (v) { is Int -> v.toLong(); is Long -> v; else -> null }?.takeIf { it in 1..max }

        /** One selector: balanced brackets/quotes, no rule or tag syntax, and not a match-everything selector. */
        private fun selectorOk(sel: String): Boolean {
            if (sel.isBlank() || sel.length > 500 || !strOk(sel)) return false
            /* PageInjector fills __YTF_SELECTORS__ then __YTF_CONFIG__ with String.replace: these tokens inside a selector would be rewritten */
            if (sel.contains("__YTF_")) return false
            if (sel.any { it == '{' || it == '}' || it == ';' || it == '<' || it == '\n' || it == '\r' }) return false
            var paren = 0; var br = 0; var q = 0.toChar(); var esc = false
            for (ch in sel) {
                if (q != 0.toChar()) { if (esc) esc = false else if (ch == '\\') esc = true else if (ch == q) q = 0.toChar(); continue }
                when (ch) { '"', '\'' -> q = ch; '(' -> paren++; ')' -> paren--; '[' -> br++; ']' -> br-- }
                if (paren < 0 || br < 0) return false
            }
            if (q != 0.toChar() || paren != 0 || br != 0) return false
            return splitTop(sel).none { matchesEverything(it.trim()) }
        }

        /** Split on commas outside (), [] and quotes: ":is(a, b)" is one selector, not two broken halves. */
        internal fun splitTop(sel: String): List<String> {
            val out = ArrayList<String>(); var d = 0; var q = 0.toChar(); var esc = false; var st = 0
            for ((i, ch) in sel.withIndex()) {
                if (q != 0.toChar()) { if (esc) esc = false else if (ch == '\\') esc = true else if (ch == q) q = 0.toChar(); continue }
                when (ch) { '"', '\'' -> q = ch; '(', '[' -> d++; ')', ']' -> d--; ',' -> if (d == 0) { out.add(sel.substring(st, i)); st = i + 1 } }
            }
            out.add(sel.substring(st)); return out
        }

        private fun cssOk(css: String): Boolean {
            if (css.contains("</") || css.contains("<!--") || css.contains("@import", true) || css.contains("expression(", true)) return false
            if (REMOTE_URL.containsMatchIn(css)) return false
            /* CSS escapes are valid in at-keywords and function names: "@\69mport", "u\72l(//x)", "expr\65ssion(" mean the same as the plain words, so the guards run again on the decoded text */
            val dec = decodeCssEscapes(css)
            if (dec != css) {
                if (dec.contains("</") || dec.contains("<!--") || dec.contains("@import", true) || dec.contains("expression(", true)) return false
                if (REMOTE_URL.containsMatchIn(dec)) return false
            }
            for (pre in cssPreludes(css)) {
                if (pre.startsWith("@")) continue
                if (pre.split(',').any { matchesEverything(it.trim()) }) return false
            }
            return true
        }

        /** The text with CSS escapes resolved: "\\69 " and "\\69" are "i", "\\x" is "x", a backslash before a newline disappears. Linear. */
        internal fun decodeCssEscapes(css: String): String {
            if (css.indexOf('\\') < 0) return css
            val sb = StringBuilder(css.length); val n = css.length; var i = 0
            while (i < n) {
                val c = css[i]
                if (c != '\\') { sb.append(c); i++; continue }
                if (i + 1 >= n) { i++; continue }
                val e = css[i + 1]
                if (isHex(e)) {
                    var j = i + 1
                    while (j < n && j < i + 7 && isHex(css[j])) j++
                    val cp = css.substring(i + 1, j).toInt(16)
                    if (j < n && css[j].isWhitespace()) j++
                    sb.appendCodePoint(if (cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) cp else 0xFFFD)
                    i = j
                } else if (e == '\n' || e == '\r') { i += 2 }
                else { sb.append(e); i += 2 }
            }
            return sb.toString()
        }

        private fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'
        private fun isIdent(c: Char) = c.isLetterOrDigit() || c == '-' || c == '_' || c.code > 127

        /**
         * Linear tokenizer: the text in front of every "{" (the rule prelude, i.e. since the previous brace), with comments blanked,
         * "..." and '...' strings emptied (a quoted brace is not a brace; a string ends at an unescaped newline like in CSS), url(...) emptied
         * and CSS escapes decoded (\2a is "*", h\74ml is "html"). An unterminated comment opener is left as plain text (the old behaviour).
         */
        internal fun cssPreludes(css: String): List<String> {
            val out = ArrayList<String>()
            val pre = StringBuilder()
            val n = css.length
            var i = 0
            while (i < n) {
                val c = css[i]
                when {
                    c == '/' && i + 1 < n && css[i + 1] == '*' -> {
                        val e = css.indexOf("*/", i + 2)
                        if (e < 0) { pre.append("/*"); i += 2 } else { pre.append(' '); i = e + 2 }   /* unterminated: the opener stays plain text and the scan goes on, so a later *{...} is still seen (the old regex did the same) */
                    }
                    c == '"' || c == '\'' -> {
                        var j = i + 1
                        while (j < n) {
                            val d = css[j]
                            if (d == '\\') j += 2 else if (d == c) { j++; break } else if (d == '\n') break else j++
                        }
                        pre.append(c).append(c); i = minOf(j, n)
                    }
                    (c == 'u' || c == 'U') && css.regionMatches(i, "url(", 0, 4, ignoreCase = true) && (i == 0 || !isIdent(css[i - 1])) -> {
                        var k = i + 4
                        while (k < n && css[k].isWhitespace()) k++
                        if (k < n && (css[k] == '"' || css[k] == '\'')) { pre.append("url("); i += 4 }
                        else {
                            var j = k
                            while (j < n && css[j] != ')') j += if (css[j] == '\\') 2 else 1
                            pre.append("url()"); i = minOf(j + 1, n)
                        }
                    }
                    c == '\\' -> {
                        if (i + 1 >= n) { i++ }
                        else if (isHex(css[i + 1])) {
                            var j = i + 1
                            while (j < n && j < i + 7 && isHex(css[j])) j++
                            val cp = css.substring(i + 1, j).toInt(16)
                            if (j < n && css[j].isWhitespace()) j++
                            pre.appendCodePoint(if (cp in 1..0x10FFFF && cp !in 0xD800..0xDFFF) cp else 0xFFFD)
                            i = j
                        } else { pre.append(css[i + 1]); i += 2 }
                    }
                    c == '{' -> { out.add(pre.toString().trim()); pre.setLength(0); i++ }
                    c == '}' -> { pre.setLength(0); i++ }
                    else -> { pre.append(c); i++ }
                }
            }
            return out
        }

        /** Start of the run of trailing ":pseudo", ":pseudo(...)" and "[attr]" groups of [s], or s.length when it has none. Linear (the regex it replaces backtracked exponentially on ":not(a)" repeated). */
        internal fun trailingGroupsStart(s: String): Int {
            /* ok[p]: s[p..] is one or more groups up to the end. Right to left, so a group that starts inside an earlier, longer-looking one
               (":not([)]" is "[)]" from index 5, not ":not([)" then a stray "]") is still found, exactly like the regex's backtracking.
               nextParen / nextSq are the first ")" / "]" at or after an index, so nothing rescans. */
            val n = s.length
            val ok = BooleanArray(n + 1); ok[n] = true
            val nextParen = IntArray(n + 2) { -1 }; val nextSq = IntArray(n + 2) { -1 }
            for (i in n - 1 downTo 0) {
                nextParen[i] = if (s[i] == ')') i else nextParen[i + 1]
                nextSq[i] = if (s[i] == ']') i else nextSq[i + 1]
            }
            for (p in n - 1 downTo 0) {
                var any = false
                if (s[p] == '[') {
                    val e = nextSq[p + 1]
                    if (e >= 0 && ok[e + 1]) any = true
                } else if (s[p] == ':') {
                    var q = p + 1
                    while (q < n && (s[q] in 'a'..'z' || s[q] in 'A'..'Z' || s[q] == '-')) q++
                    if (q > p + 1) {
                        if (ok[q]) any = true
                        if (q < n && s[q] == '(') { val e = nextParen[q + 1]; if (e >= 0 && ok[e + 1]) any = true }
                    }
                }
                ok[p] = any
            }
            for (p in 0 until n) if (ok[p]) return p
            return n
        }

        /** The last compound of a selector decides what it hides: "body *", "body>*", "html:not(.x)", "html[lang]" all hit everything. */
        internal fun matchesEverything(sel: String): Boolean {
            if (EVERYTHING.matches(sel)) return true
            val last = sel.split(SELECTOR_SEP).lastOrNull { it.isNotEmpty() } ?: return false
            val core = last.substring(0, trailingGroupsStart(last))
            return core.isNotEmpty() && core != last && EVERYTHING.matches(core) || (core.isEmpty() && last.startsWith(":")) || EVERYTHING.matches(last) || sel.split(SELECTOR_SEP).filter { it.isNotEmpty() }.let { segs -> segs.isNotEmpty() && segs.all { GENERIC_TAG.matches(it) || EVERYTHING.matches(it) } }
        }
        private val SELECTOR_SEP = Regex("[\\s>+~]+")

        /**
         * Three answers, because the row the user sees depends on which one it is:
         *  - [Shape.LIST]: a JSON object. The signature and the field rules decide from here; a bad signature or a missing field
         *    is REJECTED, because the list is wrong.
         *  - [Shape.NOT_A_LIST]: valid JSON that is not an object (null, an array, a number, a string, a boolean). Something
         *    answered with JSON and a filter list is always an object, so this is also REJECTED: a body that is not a list.
         *  - [Shape.NOT_JSON]: not JSON at all - an HTML page from a captive portal, a proxy error line, an empty body, a body
         *    over [MAX_BYTES], a body nested past [MAX_DEPTH], a cut transfer. The network answered, not the publisher, so the
         *    caller counts the mirror as failed instead of reporting a list problem.
         * org.json's tokener reads a bare word as a string, so a string answer only counts when it is quoted; and the value must
         * be the whole body, or "404 Not Found" would classify as the number 404.
         */
        fun shapeOf(body: String): Shape {
            if (body.length > MAX_BYTES) return Shape.NOT_JSON
            val t = body.trimStart('\uFEFF', ' ', '\t', '\r', '\n')
            if (t.isEmpty() || !depthOk(t)) return Shape.NOT_JSON
            return try {
                val tk = org.json.JSONTokener(t)
                val v = tk.nextValue()
                if (tk.nextClean() != '\u0000') return Shape.NOT_JSON   /* trailing text: a page, not one JSON document */
                when {
                    v is JSONObject -> Shape.LIST
                    v is String -> if (t[0] == '"') Shape.NOT_A_LIST else Shape.NOT_JSON
                    else -> Shape.NOT_A_LIST                                /* array, number, boolean, null */
                }
            } catch (_: Throwable) { Shape.NOT_JSON }
        }

        fun parse(text0: String?): FilterList? {
            if (text0 == null || text0.length > MAX_BYTES) return null
            val text = text0.removePrefix("\uFEFF")
            if (text.contains('\uFFFD') || !depthOk(text)) return null
            return try {
                val o = JSONObject(text)
                if (smallInt(o.opt("schema"), 1) != SCHEMA.toLong()) return null
                val version = smallInt(o.opt("version"), MAX_VERSION)?.toInt() ?: return null
                val css = o.opt("css") as? String ?: return null
                if (css.isBlank() || css.length > 400_000 || !strOk(css, true) || !cssOk(css)) return null
                val sel = o.optJSONObject("selectors") ?: return null
                for (k in REQUIRED) {
                    val a = sel.optJSONArray(k) ?: return null
                    if (a.length() == 0 || a.length() > 200) return null
                    for (i in 0 until a.length()) {
                        val s = a.opt(i) as? String ?: return null
                        if (!selectorOk(s)) return null
                    }
                }
                val disabled = if (o.has("disabled")) (o.opt("disabled") as? Boolean ?: return null) else false
                val revoke = ArrayList<Int>()
                if (o.has("revoke")) {
                    val ra = o.opt("revoke") as? JSONArray ?: return null
                    if (ra.length() > MAX_REVOKE) return null
                    for (i in 0 until ra.length()) revoke.add(smallInt(ra.opt(i), MAX_VERSION)?.toInt() ?: return null)
                }
                val presets = ArrayList<Preset>()
                val pa = o.optJSONArray("presets") ?: JSONArray()
                if (pa.length() > MAX_PRESETS) return null
                var total = 0
                val ids = HashSet<String>()
                for (i in 0 until pa.length()) {
                    val p = pa.optJSONObject(i) ?: return null
                    val id = p.opt("id") as? String ?: return null
                    val ka = p.optJSONArray("keywords") ?: return null
                    if (id.isBlank() || !strOk(id) || ka.length() > 500 || !ids.add(id)) return null
                    total += ka.length()
                    if (total > MAX_KEYWORDS_TOTAL) return null
                    val kws = (0 until ka.length()).map { (ka.opt(it) as? String ?: return null).trim() }
                    if (kws.any { it.isEmpty() || it.length > 200 || !strOk(it) }) return null
                    presets.add(Preset(id, p.optBoolean("show", false), kws))
                }
                /* optional group: the three YouTube SPA event names injection.js listens to. Absent (or absent in part) means the
                   script keeps its built-in name for the missing entries, so an older list never leaves the filter deaf to navigation. */
                val ev = JSONObject()
                if (sel.has("events")) {
                    val e = sel.optJSONObject("events") ?: return null
                    for (k in OPTIONAL_EVENT_KEYS) {
                        if (!e.has(k)) continue
                        val v = e.opt(k) as? String ?: return null
                        if (!EVENT_NAME.matches(v)) return null
                        ev.put(k, v)
                    }
                }
                /* optional: JSON renderer-key overrides. A group that is absent keeps the built-in set in RendererKeys, so a list
                   that names nothing, or names only one group, cannot switch the JSON layer off. */
                val rk = LinkedHashMap<String, List<String>>()
                if (o.has("renderers")) {
                    val ro = o.optJSONObject("renderers") ?: return null
                    for (g in RendererKeys.GROUPS) {
                        if (!ro.has(g)) continue
                        val a = ro.optJSONArray(g) ?: return null
                        if (a.length() == 0 || a.length() > 200) return null
                        val one = ArrayList<String>()
                        for (i in 0 until a.length()) {
                            val s = a.opt(i) as? String ?: return null
                            if (!RENDERER_KEY.matches(s)) return null
                            one.add(s)
                        }
                        rk[g] = one
                    }
                }
                /* optional selector groups: validated like the required ones and copied through, so a group injection.js reads is not
                   dropped on the way to the page (commentText was in the file but never reached the script before this). */
                val optSel = JSONObject()
                for (k in OPTIONAL_SELECTOR_KEYS) {
                    if (!sel.has(k)) continue
                    val a = sel.optJSONArray(k) ?: return null
                    if (a.length() == 0 || a.length() > 200) return null
                    for (i in 0 until a.length()) {
                        val s = a.opt(i) as? String ?: return null
                        if (!selectorOk(s)) return null
                    }
                    optSel.put(k, a)
                }
                /* only the known groups go into injection.js (extra keys were never validated); "<" cannot end the <script> it is spliced into */
                val clean = JSONObject()
                for (k in REQUIRED) clean.put(k, sel.getJSONArray(k))
                for (k in OPTIONAL_SELECTOR_KEYS) if (optSel.has(k)) clean.put(k, optSel.getJSONArray(k))
                if (ev.length() > 0) clean.put("events", ev)
                /* a list that revokes its own version is refused: the floor escape (a lower list revoking a runaway
                   cached version) is safe only while no list can name itself, or a same-version body re-applies over the cache */
                if (version in revoke) return null
                FilterList(version, css, clean.toString().replace("<", "\\u003c"), presets, disabled, revoke, rk)
            } catch (_: Throwable) { null }
        }

        /** The list with the higher version wins; on a tie the first (bundled or current) stays. */
        fun pick(a: FilterList, b: FilterList?): FilterList = if (b != null && b.version > a.version) b else a

        /** What is applied: the downloaded list when it is newer than the bundled one and not switched off, else the bundled list. */
        fun effective(bundled: FilterList, cand: FilterList?): FilterList = if (cand == null || cand.disabled || cand.version <= bundled.version) bundled else cand
    }
}

/** ECDSA P-256 / SHA-256 signature check (java.security, available on API 30; Ed25519 needs API 33). The signature is over the raw bytes of filters.json. */
object FilterVerifier {
    /** X.509 SubjectPublicKeyInfo DER, base64. The private key lives with the list maintainer and is never in the repo or the app. */
    const val PUBLIC_KEY_B64 = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEWM8YzQyXPtrrUm3hDPIqaVhWb9v5SQ1/t0FS5M+H2lfWeRf/QfEGAKFrhmgrAyoh9PCO4clmc3wRTeGKgMwSBA=="
    val embeddedKey: java.security.PublicKey by lazy { decodeKey(PUBLIC_KEY_B64)!! }

    fun decodeKey(b64: String): java.security.PublicKey? = try {
        java.security.KeyFactory.getInstance("EC").generatePublic(java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(b64)))
    } catch (_: Throwable) { null }

    /** True only for a well-formed DER ECDSA signature by [key] over exactly the UTF-8 bytes of [text]. Anything odd is false. */
    fun verify(text: String, sigB64: String?, key: java.security.PublicKey = embeddedKey): Boolean {
        if (sigB64 == null) return false
        val sb = sigB64.trim()
        if (sb.isEmpty() || sb.length > 200) return false
        return try {
            val sig = java.util.Base64.getDecoder().decode(sb)
            val v = java.security.Signature.getInstance("SHA256withECDSA")
            v.initVerify(key); v.update(text.toByteArray(Charsets.UTF_8)); v.verify(sig)
        } catch (_: Throwable) { false }
    }
}

/** On-disk cache: the last accepted list plus the ETag it came with. Writes go through a temp file so a crash never leaves half a list. */
class FilterStore(private val dir: File, private val verify: (String, String?) -> Boolean = { t, sg -> FilterVerifier.verify(t, sg) }) {
    /** Updater thread (save, marks, clear after a Reset) and UI thread (Reset, Undo) both write here: one lock, taken only inside the store, never around a download. */
    private val storeLock = Any()
    internal fun accepts(text: String, sig: String?) = verify(text, sig)
    private val sigFile get() = File(dir, "filters.sig")
    private val list get() = File(dir, "filters.json")
    private val etagFile get() = File(dir, "filters.etag")
    private val checkedFile get() = File(dir, "filters.checked")
    private val prevList get() = File(dir, "filters.json.prev")
    private val prevSig get() = File(dir, "filters.sig.prev")
    /** The pair as one unit: it counts only when the signature verifies THIS json and the json parses. */
    private fun readPair(j: File, sg: File): FilterList? = try {
        if (!j.exists()) null else {
            val text = FilterList.decodeStrict(j.readBytes())
            val sig = if (sg.exists()) sg.readText().trim() else null
            if (text == null || !verify(text, sig)) null else FilterList.parse(text)
        }
    } catch (_: Throwable) { null }
    /** The current pair, else the previous pair (a torn save or a hand-edited cache leaves the last good list in place). */
    fun loadList(): FilterList? = readPair(list, sigFile) ?: readPair(prevList, prevSig)
    /** Copies the cache folder to [to] (replacing it) so a Reset can be undone. False when there was nothing to copy. */
    fun copyTo(to: File): Boolean = try {
        synchronized(storeLock) {
            /* the old copy goes only when there is a cache to copy: a second Reset (the cache is already empty) must not destroy the copy the Undo row offers */
            if (dir.exists() && dir.walkTopDown().any { it.isFile }) {
                to.deleteRecursively()
                val ok = dir.copyRecursively(to, overwrite = true)
                if (!ok) to.deleteRecursively()   /* disk full part way: a partial copy must not stay for an Undo to find */
                ok
            } else false
        }
    } catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("filters copy", e); runCatching { to.deleteRecursively() }; false }
    /** Puts the copy made by [copyTo] back as the cache. */
    fun restoreFrom(from: File): Boolean = try {
        synchronized(storeLock) {
            if (!from.exists()) false else {
                dir.deleteRecursively()
                val ok = from.copyRecursively(dir, overwrite = true)
                if (!ok) dir.deleteRecursively()   /* half a cache is no cache: the bundled list applies */
                ok
            }
        }
    } catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("filters restore", e); runCatching { dir.deleteRecursively() }; false }
    /** Reset filters: forget the whole cache; the bundled list applies until the next download. False when something could not be deleted (read-only folder). */
    fun clear(): Boolean = try { synchronized(storeLock) { dir.deleteRecursively() } } catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("filters clear", e); false }
    /** lastChecked as of [now]: a stamp in the future (the clock was wrong when it was written) would shut the 24 h gate for months, so it counts as never. */
    fun lastCheckedAt(now: Long): Long = lastChecked().let { if (it > now) 0L else it }
    fun etag(): String? = try { if (etagFile.exists()) etagFile.readText().trim().takeIf { validEtag(it) } else null } catch (_: Exception) { null }
    fun lastChecked(): Long = try { checkedFile.readText().trim().toLong() } catch (_: Exception) { 0L }
    /** The last time a refresh worked (UPDATED or UNCHANGED). 0 = never. Kept in the cache folder, so Reset filters clears it. */
    fun lastSuccess(): Long = try { File(dir, "success").readText().trim().toLong() } catch (_: Exception) { 0L }
    fun markSuccess(now: Long) { try { synchronized(storeLock) { dir.mkdirs(); atomicWrite(File(dir, "success"), now.toString()) } } catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("markSuccess", e) } }
    fun markChecked(now: Long) { try { synchronized(storeLock) { dir.mkdirs(); atomicWrite(checkedFile, now.toString()) } } catch (e: Exception) { com.ytfocus.app.proxy.SwallowLog.w("markChecked", e) } }
    /** Printable ASCII only (no CR/LF, so it can never split a header), bounded length. */
    private fun validEtag(e: String) = e.isNotEmpty() && e.length <= 200 && e.all { it.code in 0x20..0x7E }
    /** One small file, never half written: a temp file in the same folder, then renameTo. The temp is removed when the write fails; the failure goes to the caller, which logs it and keeps the old value. */
    private fun atomicWrite(f: File, text: String) {
        val t = File(f.parentFile, f.name + ".tmp")
        try {
            t.writeText(text)
            if (!t.renameTo(f)) { f.delete(); if (!t.renameTo(f)) throw java.io.IOException("rename " + f.name) }
        }
        catch (e: java.io.IOException) { t.delete(); throw e }
        catch (e: SecurityException) { t.delete(); throw e }
    }
    /** A disk that refuses the write (full, read-only, directory gone) must not crash the updater thread: the cache stays as it was and the failure is recorded. */
    fun save(text: String, etag: String?, sig: String? = null) {
        try { synchronized(storeLock) { saveUnsafe(text, etag, sig) } }
        catch (e: java.io.IOException) { cleanTmp(); com.ytfocus.app.proxy.SwallowLog.w("filters save", e) }
        catch (e: SecurityException) { cleanTmp(); com.ytfocus.app.proxy.SwallowLog.w("filters save", e) }
    }
    private fun cleanTmp() { try { File(dir, "filters.json.tmp").delete(); File(dir, "filters.sig.tmp").delete() } catch (_: Exception) {} }
    private fun saveUnsafe(text: String, etag: String?, sig: String?) {
        dir.mkdirs()
        val jt = File(dir, "filters.json.tmp"); val st = File(dir, "filters.sig.tmp")
        jt.writeText(text)
        if (sig != null) st.writeText(sig.trim()) else st.delete()
        /* the pair now in place becomes .prev (copied, so the current files stay valid until the renames), unless the new list revokes it */
        val revoked = FilterList.parse(text)?.revoke ?: emptyList()
        val cur = readPair(list, sigFile)
        if (cur != null && cur.version !in revoked) {
            list.copyTo(prevList, true)
            if (sigFile.exists()) sigFile.copyTo(prevSig, true) else prevSig.delete()
        }
        readPair(prevList, prevSig)?.let { if (it.version in revoked) { prevList.delete(); prevSig.delete() } }
        /* json first, then sig: a crash between the two leaves a pair that does not verify, and loadList then uses .prev */
        if (!jt.renameTo(list)) { list.delete(); jt.renameTo(list) }
        if (sig != null) { if (!st.renameTo(sigFile)) { sigFile.delete(); st.renameTo(sigFile) } } else sigFile.delete()
        if (etag != null && validEtag(etag.trim())) atomicWrite(etagFile, etag.trim()) else etagFile.delete()
    }
}

interface FilterFetcher {
    /** Result of one GET with If-None-Match. */
    sealed class R {
        class Ok(val body: String, val etag: String?, val sig: String? = null) : R()
        object NotModified : R()
        object Fail : R()
    }
    fun get(url: String, etag: String?): R
}

class HttpFilterFetcher(private val totalTimeoutMs: Long = 30_000) : FilterFetcher {
    /** Reads at most [limit] bytes; the 10 s read timeout restarts on every byte, so between reads a slow drip is cut at the total deadline (IOException, which the caller turns into Fail). A single read that stalls is not interrupted here: get() hands the whole fetch to a worker thread and stops waiting for it at the deadline. */
    private fun readBounded(ins: java.io.InputStream, limit: Int, deadline: Long): ByteArray {
        val bo = java.io.ByteArrayOutputStream(); val tmp = ByteArray(8192)
        while (bo.size() < limit) {
            if (System.nanoTime() - deadline > 0) throw java.io.IOException("deadline")
            val n = ins.read(tmp, 0, minOf(tmp.size, limit - bo.size())); if (n < 0) break; bo.write(tmp, 0, n)
        }
        return bo.toByteArray()
    }
    /** Best effort only: a daemon timer closes the connection at the deadline. On JDK 21 (checked) disconnect() waits for the blocked read to return, so it does NOT cut a stalled read there;
     *  get() does not rely on it. Whether Android's HttpURLConnection cuts the read is not verified on a device. Interrupt it when done. */
    private fun watchdog(c: HttpURLConnection, deadline: Long): Thread = Thread {
        try { val ms = (deadline - System.nanoTime()) / 1_000_000L; if (ms > 0) Thread.sleep(ms); c.disconnect() } catch (_: InterruptedException) { }
    }.also { it.isDaemon = true; it.start() }

    /** A declared Content-Length is the body length: a short body is a cut transfer, a longer one is what the JDK hands over on a non-keep-alive stream (it only closes after the read that passes the count). */
    private fun lengthMatches(c: HttpURLConnection, got: Int): Boolean { val cl = c.contentLengthLong; return cl < 0 || cl == got.toLong() }

    private fun fetchSig(url: String, deadline: Long): String? {
        if (System.nanoTime() - deadline > 0) return null   /* get() already answered Fail at the deadline: no new connection for an abandoned worker */
        var c: HttpURLConnection? = null
        var wd: Thread? = null
        return try {
            c = URL("$url.sig").openConnection() as HttpURLConnection
            wd = watchdog(c, deadline)
            c.connectTimeout = 10_000; c.readTimeout = 10_000; c.requestMethod = "GET"; c.instanceFollowRedirects = true
            if (c.responseCode != 200) null else FilterList.decodeStrict(c.inputStream.use { st -> readBounded(st, 4097, deadline) }.takeIf { it.size <= 4096 && lengthMatches(c, it.size) } ?: return null)?.trim()
        } catch (_: Exception) { null } finally { wd?.interrupt(); c?.disconnect() }
    }

    /** The total deadline is enforced by the caller, not by the connection: the fetch runs on a daemon worker and get() stops waiting at the deadline and answers Fail.
     *  A worker still blocked in a read ends by itself at the 10 s read timeout at the latest (it holds one socket and one thread until then). */
    override fun get(url: String, etag: String?): FilterFetcher.R {
        val deadline = System.nanoTime() + totalTimeoutMs * 1_000_000L
        val box = arrayOfNulls<FilterFetcher.R>(1); val done = java.util.concurrent.CountDownLatch(1)
        val worker = Thread {
            try { box[0] = fetchOnce(url, etag, deadline) } catch (_: Throwable) { box[0] = FilterFetcher.R.Fail } finally { done.countDown() }
        }.also { it.isDaemon = true; it.start() }
        val finished = try { done.await(totalTimeoutMs, java.util.concurrent.TimeUnit.MILLISECONDS) } catch (_: InterruptedException) { worker.interrupt(); false }
        return if (finished) box[0] ?: FilterFetcher.R.Fail else FilterFetcher.R.Fail
    }

    private fun fetchOnce(url: String, etag: String?, deadline: Long): FilterFetcher.R {
        var c: HttpURLConnection? = null
        var wd: Thread? = null
        return try {
            c = URL(url).openConnection() as HttpURLConnection
            wd = watchdog(c, deadline)
            c.connectTimeout = 10_000; c.readTimeout = 10_000
            c.requestMethod = "GET"; c.instanceFollowRedirects = true
            if (etag != null) c.setRequestProperty("If-None-Match", etag)
            when (c.responseCode) {
                /* a 304 without a conditional request is a protocol error, not "unchanged" */
                304 -> if (etag != null) FilterFetcher.R.NotModified else FilterFetcher.R.Fail
                200 -> {
                    val buf = c.inputStream.use { ins -> readBounded(ins, FilterList.MAX_BYTES + 1, deadline) }
                    if (buf.size > FilterList.MAX_BYTES || !lengthMatches(c, buf.size)) FilterFetcher.R.Fail
                    else FilterList.decodeStrict(buf)?.let { FilterFetcher.R.Ok(it, c.getHeaderField("ETag"), fetchSig(url, deadline)) } ?: FilterFetcher.R.Fail
                }
                else -> FilterFetcher.R.Fail
            }
        } catch (_: Exception) { FilterFetcher.R.Fail } finally { wd?.interrupt(); c?.disconnect() }
    }
}

object FilterUpdater {
    val URLS = listOf(
        "https://raw.githubusercontent.com/StarryuB/ytfocus-filters/main/filters.json",
        "https://cdn.jsdelivr.net/gh/StarryuB/ytfocus-filters@main/filters.json"
    )
    const val INTERVAL_MS = 24L * 60 * 60 * 1000
    /** After a failed (offline) attempt, try again no sooner than this. */
    const val OFFLINE_RETRY_MS = 60L * 60 * 1000

    enum class Outcome { UPDATED, UNCHANGED, STALE, REJECTED, OFFLINE, SKIPPED }

    /**
     * A refresh worked when it took a newer list (UPDATED) or the server confirmed the one we run: a 304, or a body at
     * exactly our version (UNCHANGED). STALE is the publisher's copy being OLDER than ours: nothing was delivered, so it is
     * not a success - the 14 day "filters are stale" row counts from the last success, and stamping one here would hide a
     * channel that has stopped delivering for as long as the app keeps checking.
     */
    internal fun recordsSuccess(o: Outcome?): Boolean = o == Outcome.UPDATED || o == Outcome.UNCHANGED

    /**
     * One update attempt. Tries each URL in order; an accepted list (valid signature, version above [current]) is saved and
     * returned through [onNew]. A bad body never replaces the current list. [force] ignores the 24 h spacing.
     * [extraUrls] is resolved lazily and tried only when no URL in [urls] delivered a newer list: every one of them failed, was
     * rejected, or held a list that is not newer than ours (never on 304).
     */
    fun update(current: FilterList, store: FilterStore, fetcher: FilterFetcher, now: Long, force: Boolean,
               urls: List<String> = URLS, extraUrls: () -> List<String> = { emptyList() }, onNew: (FilterList) -> Unit): Outcome {
        if (!force && now - store.lastCheckedAt(now) < INTERVAL_MS) return Outcome.SKIPPED
        var sawRejected = false
        var sawNotModified = false
        /* A mirror that answers a signed list which is not newer (the same version, or an older one) has not finished the job: the
           next mirror, and then the commit-pinned URL, can hold the newer list (jsDelivr @main is cached per PoP and serves a file
           from before the last push). The answer is final only after every source has been asked. */
        var sawSame = false
        var sawOlder = false
        /* a mirror that did not answer with a list at all (a failure, a cut transfer, a portal page): the mirrors cannot say what
           main holds, which is the only case where the commit-pinned copy is worth a GitHub API call and two more fetches */
        var sawFailure = false
        /* Conditional GET only while the cache really holds the list that ETag belongs to; otherwise a 304 would pin a missing or corrupt cache. */
        val etag = store.etag()?.takeIf { store.loadList()?.version == current.version }
        /* the floor is the highest version ever accepted, not only the one in use: a cached list with disabled=true is not applied (current is then the bundled list) but it still blocks an older signed list replayed by a stale mirror */
        val cachedVersion = store.loadList()?.version
        val floor = maxOf(current.version, cachedVersion ?: 0)
        /* One pass over a URL list; null means "nothing newer here" (failed, rejected, or not newer) or "stop on 304" (sawNotModified set). */
        fun attempt(us: List<String>): Outcome? {
            for (u in us) {
                /* heap exhausted or a bug in a fetcher: an offline attempt, never an uncaught throwable (it would end the app process, which hosts the VPN) */
                val got = try { fetcher.get(u, etag) } catch (e: Throwable) { com.ytfocus.app.proxy.SwallowLog.w("filter fetch", e); FilterFetcher.R.Fail }
                when (val r = got) {
                    is FilterFetcher.R.NotModified -> { if (etag == null) { sawFailure = true; continue }; sawNotModified = true; return null }   /* a 304 without a conditional request is a protocol error: the mirror said nothing */
                    is FilterFetcher.R.Fail -> { sawFailure = true; continue }
                    is FilterFetcher.R.Ok -> {
                        /* What answered decides who is at fault (FilterList.shapeOf): JSON that is not an object is a body that is
                           not a list, so it is a rejection; something that is not JSON at all is a captive portal, a proxy page or a
                           cut transfer, so the mirror counts as failed and the attempt can end as OFFLINE with no list-problem row. */
                        when (FilterList.shapeOf(r.body)) {
                            FilterList.Shape.NOT_JSON -> { sawFailure = true; continue }
                            FilterList.Shape.NOT_A_LIST -> { sawRejected = true; continue }
                            FilterList.Shape.LIST -> {}
                        }
                        /* signature first: a body not signed by the maintainer key is never parsed, saved or applied; try the next mirror */
                        if (!store.accepts(r.body, r.sig)) { sawRejected = true; continue }
                        val parsed = FilterList.parse(r.body)
                        /* signed by the maintainer, yet this version cannot use it (a list for a newer app): the next mirror may hold one it can */
                        if (parsed == null) { sawRejected = true; continue }
                        /* a signed list that names the cached version in revoke[] passes the floor even with a lower version: otherwise a runaway version (up to 1,000,000) could never be replaced.
                           Safe against replay: an old list only ever revokes versions older than itself, never the later one in the cache. */
                        val revokesCache = cachedVersion != null && cachedVersion in parsed.revoke
                        if (parsed.version <= floor && !revokesCache) {
                            if (parsed.version < floor) sawOlder = true else sawSame = true
                            continue
                        }
                        store.save(r.body, r.etag, r.sig)
                        store.markChecked(now)
                        onNew(parsed)
                        return Outcome.UPDATED
                    }
                }
            }
            return null
        }
        attempt(urls)?.let { return it }
        /* Pinned fallback (jsDelivr by commit sha, immutable so json and .sig cannot be mixed-age) only when the plain mirrors failed or were rejected, never on 304. */
        /* The pinned copy (jsDelivr by commit sha) is the only source that cannot be mixed-age, but it costs a GitHub API call and two
           fetches: ask it only when the mirrors could not say what main holds. When every mirror answered a valid list, main IS that
           list - even an older one - and the pinned URL is the same commit, so asking it only spends requests (and a rate-limited API). */
        if (!sawNotModified && (sawFailure || sawRejected)) attempt(try { extraUrls() } catch (e: Throwable) { com.ytfocus.app.proxy.SwallowLog.w("filter fallback urls", e); emptyList() })?.let { return it }
        if (sawNotModified || sawSame) { store.markChecked(now); return Outcome.UNCHANGED }
        /* a signed list that is older than ours: the publisher is behind, nothing was delivered. The next check waits the normal
           24 h (an app start forces one), and lastSuccess is not touched, so the staleness row can finally count from the truth. */
        if (sawOlder) { store.markChecked(now); return Outcome.STALE }
        /* no source had a usable list and at least one body claimed to be one: the short retry (a mirror usually fixes it within hours), never the whole 24 h */
        if (sawRejected) { store.markChecked(now - (INTERVAL_MS - OFFLINE_RETRY_MS)); return Outcome.REJECTED }
        /* offline: remember the attempt so the next page load does not fetch again; the 24 h gate then opens after OFFLINE_RETRY_MS */
        store.markChecked(now - (INTERVAL_MS - OFFLINE_RETRY_MS))
        return Outcome.OFFLINE
    }
}

/** Process-wide active list: bundled asset, replaced by the cached/downloaded one when newer. */
object Filters {
    /** Outcome of the last background refresh (null before the first). Status shows a failed one. */
    @Volatile var lastOutcome: FilterUpdater.Outcome? = null
    fun lastSuccessMs(ctx: Context): Long = (store ?: FilterStore(File(ctx.filesDir, "filters"))).lastSuccess()
    @Volatile var current: FilterList = fallback()
        private set
    @Volatile private var store: FilterStore? = null
    @Volatile private var bundledList: FilterList? = null
    @Volatile private var initDone = false
    /** init ran and the active list is still the empty fallback (the bundled asset did not parse and nothing newer exists): Home's filter row shows this. */
    fun emptyAfterInit(): Boolean = initDone && current.version <= 0
    private val inFlight = java.util.concurrent.atomic.AtomicBoolean(false)
    /** A refresh that started before a reset must not bring its download back. */
    private val resetGuard = ResetGuard()
    /** When the last non-forced download started (this process): a floor under the stamp file, which a write error would leave stale. */
    @Volatile private var lastAttemptMs = 0L

    private fun fallback(): FilterList = FilterList(0, "", "{}", emptyList())

    /** Selectors to inject: the active list's, or the bundled ones when the process never loaded a list (version 0, e.g. VPN started without the UI). Never empty "{}" if a bundled list exists. */
    fun effectiveSelectors(fl: FilterList, bundled: String?): String =
        if (fl.version > 0 || bundled.isNullOrBlank()) fl.selectorsJson else bundled

    /** Call once at startup. Bundled list is the floor; a cached list replaces it only if its version is higher. */
    fun init(ctx: Context) = initFrom(File(ctx.filesDir, "filters"), { ctx.assets.open("filters.json").bufferedReader().use { it.readText() } })

    /** [init] with the two disk reads as seams: the cache directory and the bundled list's text. */
    internal fun initFrom(dir: File, readBundled: () -> String?, budgetMs: Long = 3_000L,
                          verify: (String, String?) -> Boolean = { t, sg -> FilterVerifier.verify(t, sg) }, afterLoad: () -> Unit = {}) {
        val s = FilterStore(dir, verify)
        store = s
        /* the reads are blocking disk I/O and init runs on the main thread, before startForeground in the service: they run on a daemon thread and init waits at most budgetMs.
           On a timeout the list in use stays as it is (the empty floor at process start) and the load applies by itself when it ends. */
        val done = java.util.concurrent.CountDownLatch(1)
        val gen = resetGuard.snapshot()
        Thread {
            try {
                val bundled = try {
                    readBundled()?.let { FilterList.parse(it) }
                } catch (_: Exception) { null }
                val base = bundled ?: fallback()
                val cached = s.loadList()
                afterLoad()
                /* applied under the Filters lock, which Reset and Undo also hold: a Reset that ran while this load was in flight has deleted the cache that was read above, so the disk is read again */
                synchronized(Filters) {
                    bundledList = base
                    current = FilterList.effective(base, if (resetGuard.stillValid(gen)) cached else s.loadList())
                    initDone = true
                    RendererKeys.applyFrom(current.rendererKeys)
                    FilterConfig.reload()
                }
            } catch (_: Throwable) { } finally { done.countDown() }
        }.also { it.isDaemon = true; it.name = "ytf-filters-init"; it.start() }
        done.await(budgetMs, java.util.concurrent.TimeUnit.MILLISECONDS)
    }

    private fun undoDir(ctx: Context) = File(ctx.cacheDir, "filters-undo")
    /** Reset filters, but keep a copy of the cache for [undoReset]. True when a copy was kept. */
    fun resetKeepingCopy(ctx: Context): Boolean = synchronized(this) {   /* two taps in a row run one after the other: the second sees the empty cache */
        val kept = (store ?: FilterStore(File(ctx.filesDir, "filters"))).copyTo(undoDir(ctx))
        val cleared = reset(ctx)
        if (!cleared) undoDir(ctx).deleteRecursively()   /* nothing was reset: there is no copy to offer */
        kept && cleared
    }
    /** Puts the copy back and applies it. False when there is no copy (the window ended). */
    fun undoReset(ctx: Context): Boolean = synchronized(this) {
        val s = store ?: FilterStore(File(ctx.filesDir, "filters"))
        if (!s.restoreFrom(undoDir(ctx))) return false
        resetGuard.restored()
        current = FilterList.effective(bundledList ?: fallback(), s.loadList())
        RendererKeys.applyFrom(current.rendererKeys)
        FilterConfig.reload()
        undoDir(ctx).deleteRecursively()
        true
    }
    fun dropUndoCopy(ctx: Context) { undoDir(ctx).deleteRecursively() }

    /** Settings > Reset filters: delete the downloaded cache and go back to the bundled list. */
    fun reset(ctx: Context): Boolean = resetOn(store ?: FilterStore(File(ctx.filesDir, "filters")))

    /** Called under the Filters lock (resetKeepingCopy holds it), like the late init apply, so the two never interleave. */
    internal fun resetOn(s: FilterStore): Boolean {
        resetGuard.invalidate()
        val cleared = s.clear()
        /* the list in memory follows the disk: a cache that could not be deleted would come back at the next start, so it stays applied now */
        current = if (cleared) bundledList ?: fallback() else FilterList.effective(bundledList ?: fallback(), s.loadList())
        RendererKeys.applyFrom(current.rendererKeys)
        FilterConfig.reload()
        return cleared
    }

    /** Fire-and-forget background refresh, at most once per 24 h unless [force]. */
    fun refresh(force: Boolean = false, fetcher: FilterFetcher = HttpFilterFetcher()) {
        val s = store ?: return
        if (inFlight.get()) return
        val now = System.currentTimeMillis()
        if (!force && (now - s.lastCheckedAt(now) < FilterUpdater.INTERVAL_MS || now - lastAttemptMs < FilterUpdater.OFFLINE_RETRY_MS)) return
        if (!inFlight.compareAndSet(false, true)) return
        lastAttemptMs = now
        val gen = resetGuard.snapshot()
        Thread {
            try {
                val o = FilterUpdater.update(current, s, fetcher, System.currentTimeMillis(), force,
                    extraUrls = { FilterSources.pinnedUrls(fetcher) }) { n ->
                    resetGuard.runIfValid(gen) { current = FilterList.effective(bundledList ?: fallback(), n); RendererKeys.applyFrom(current.rendererKeys); FilterConfig.reload() }
                }
                if (!resetGuard.stillValid(gen)) { if (resetGuard.clearsStale(gen)) s.clear(); return@Thread }   /* Reset ran while this download was in flight: what it saved goes too, unless Undo put the old cache back since */
                if (FilterUpdater.recordsSuccess(o)) s.markSuccess(System.currentTimeMillis())
                lastOutcome = o
            } catch (e: Throwable) {
                /* anything that escaped update (a failing apply, a heap error): the attempt failed, the process must not */
                com.ytfocus.app.proxy.SwallowLog.w("filters refresh", e)
                lastOutcome = FilterUpdater.Outcome.OFFLINE
            } finally { inFlight.set(false) }
        }.start()
    }
}

/**
 * Pure check-then-act guard (no Android): a job takes a [snapshot] when it starts and applies its result only through [runIfValid].
 * [invalidate] (a reset) waits for an apply in progress and makes every earlier snapshot stale, so a result never lands after the reset.
 */
internal class ResetGuard {
    private val lock = Any()
    private var gen = 0
    fun snapshot(): Int = synchronized(lock) { gen }
    fun invalidate() { synchronized(lock) { gen++ } }
    fun stillValid(g: Int): Boolean = synchronized(lock) { gen == g }
    /** The generation a restore (Undo) last brought the old cache back in; -1 = none. */
    private var undoneAt = -1
    fun restored() { synchronized(lock) { undoneAt = gen } }
    /** A job that started at [g] may clear the cache on its way out only when a Reset ran after it and was not undone since. */
    fun clearsStale(g: Int): Boolean = synchronized(lock) { gen != g && undoneAt != gen }
    /** Runs [apply] under the guard lock only if [g] is still current; returns whether it ran. */
    fun runIfValid(g: Int, apply: () -> Unit): Boolean = synchronized(lock) { if (gen == g) { apply(); true } else false }
}
