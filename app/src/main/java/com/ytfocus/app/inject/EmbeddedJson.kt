package com.ytfocus.app.inject

/** Finds every `name = {...}` or `name = '<js string literal of JSON>'` in an HTML page and rewrites the JSON with [fn]. */
object EmbeddedJson {
    private const val UNTERMINATED = -1

    /** Thrown by a rewrite function that was handed text it cannot use (cut off, not JSON, or nested past the walker's limit).
        The scan then reads that occurrence as "not the assignment" and keeps looking instead of stepping past it: an earlier
        mention of the name (`ytInitialData = {` in a <title>, a comment or an attribute) whose brace happens to close after the
        real assignment would otherwise swallow it, and the page would stay unfiltered (MentionBeforeDataTest). */
    class NotJson : RuntimeException(null, null, false, false)
    private const val MAX_UNTERMINATED = 8
    private fun isIdent(c: Char) = c.isLetterOrDigit() || c == '_' || c == '$'

    /** Index of the first whole-identifier [name] that rewriteVar could rewrite (followed by `=` and then `{` or a quote), else -1.
        The streaming relay holds the page back from the script that carries such an assignment; a mention that is
        not one (`var ytInitialPlayerResponse = null;`) must not hold anything. */
    /** Index of the first '=' within [maxGap] characters after [from], else -1 (never scans the rest of the page). */
    private fun eqAfter(html: String, from: Int, maxGap: Int): Int {
        var i = from; val end = minOf(html.length, from + maxGap + 1)
        while (i < end) { if (html[i] == '=') return i; i++ }
        return -1
    }

    /** [asciiIdent]: for text that is a byte-per-char (ISO-8859-1) view of UTF-8 bytes. There a byte >= 0x80 next to the name is half of some character and
        may look like a letter that the real text does not have (or the reverse), so it never counts as an identifier char: the answer errs towards "assignment". */
    fun firstAssignment(html: String, name: String, asciiIdent: Boolean = false): Int {
        fun id(c: Char) = if (asciiIdent && c.code >= 128) false else isIdent(c)
        var from = 0
        while (true) {
            var idx = html.indexOf(name, from)
            while (idx >= 0 && ((idx > 0 && id(html[idx - 1])) || (idx + name.length < html.length && id(html[idx + name.length])))) idx = html.indexOf(name, idx + 1)
            if (idx < 0) return -1
            val eq = eqAfter(html, idx + name.length, name.length + 8 - name.length)
            if (eq >= 0) {
                var j = eq + 1
                while (j < html.length && html[j].isWhitespace()) j++
                if (j >= html.length || html[j] == '\'' || html[j] == '"' || html[j] == '{') return idx
            }
            from = idx + name.length
        }
    }

    fun rewriteVar(html: String, name: String, fn: (String) -> String): String {
        var cur = html
        var from = 0
        var unterminated = 0
        while (true) {
            var idx = cur.indexOf(name, from)
            /* whole identifier only: "ytInitialDataLegacy" and "myytInitialData" are other variables */
            while (idx >= 0 && ((idx > 0 && isIdent(cur[idx - 1])) || (idx + name.length < cur.length && isIdent(cur[idx + name.length])))) idx = cur.indexOf(name, idx + 1)
            if (idx < 0) return cur
            val r = rewriteAt(cur, idx, name, fn)
            if (r == null) { from = idx + name.length; continue }
            if (r.second == UNTERMINATED) {
                /* a mention such as "// ytInitialData = {" opens a brace that never closes, and the real assignment after it sits inside that scan: try the next
                   occurrence, but only a few times so a page of such openers stays linear (each failed scan reads to the end of the page) */
                if (++unterminated > MAX_UNTERMINATED) return cur
                from = idx + name.length; continue
            }
            cur = r.first
            from = r.second   /* past the rewritten value: its own text is never scanned again */
        }
    }

    /** Rewrites the assignment whose name starts at [idx]. Null: not an assignment of a JSON object here. Else (new page, index after the value). */
    private fun rewriteAt(html: String, idx: Int, name: String, fn: (String) -> String): Pair<String, Int>? {
        val eq = eqAfter(html, idx + name.length, 8)
        if (eq < 0) return null
        var j = eq + 1
        while (j < html.length && html[j].isWhitespace()) j++
        if (j >= html.length) return null
        if (html[j] == '\'' || html[j] == '"') return rewriteLiteral(html, j, fn)
        if (html[j] != '{') return null
        var depth = 0; var inStr = false; var esc = false; var end = -1
        var k = j
        while (k < html.length) {
            val c = html[k]
            if (inStr) {
                if (esc) esc = false
                else if (c == '\\') esc = true
                else if (c == '"') inStr = false
            } else when (c) {
                '"' -> inStr = true
                '{' -> depth++
                '}' -> { depth--; if (depth == 0) { end = k; break } }
            }
            k++
        }
        if (end < 0) return html to UNTERMINATED
        val json = html.substring(j, end + 1)
        val replaced = try { fn(json) } catch (e: NotJson) { return null }
        if (replaced == json) return html to end + 1
        /* org.json writes "<" raw; inside a <script> a raw "<!--" plus "<script" swallows the closing tag. Escape it (valid JSON, same value). */
        val safe = replaced.replace("<", "\\u003c")
        return (html.substring(0, j) + safe + html.substring(end + 1)) to (j + safe.length)
    }

    /** [q] is the index of the opening quote. Any doubt (unterminated, bad escape, not a JSON object) leaves the page as it is. */
    private fun rewriteLiteral(html: String, q: Int, fn: (String) -> String): Pair<String, Int>? {
        val quote = html[q]
        var k = q + 1
        while (k < html.length) {
            val c = html[k]
            if (c == '\\') { k += 2; continue }
            if (c == quote) break
            if (c == '\n' || c == '\r') return null
            k++
        }
        if (k >= html.length) return null
        val decoded = JsLiteral.decode(html.substring(q + 1, k)) ?: return null
        if (!decoded.startsWith("{")) return null
        val out = try { fn(decoded) } catch (e: NotJson) { return null }
        if (out == decoded) return html to k + 1
        val enc = JsLiteral.encode(out)
        return (html.substring(0, q + 1) + enc + html.substring(k)) to (q + 1 + enc.length + 1)
    }
}
