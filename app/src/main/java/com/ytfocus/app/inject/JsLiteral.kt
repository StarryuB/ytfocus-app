package com.ytfocus.app.inject

/**
 * JavaScript string-literal body (the part between the quotes) <-> text. m.youtube.com ships ytInitialData as
 * '\x7b\x22responseContext\x22...' so the JSON has to be unescaped before it can be filtered and escaped again after.
 */
object JsLiteral {
    /** Null when an escape is malformed (the caller then leaves the page untouched). */
    fun decode(s: String): String? {
        if (s.indexOf('\\') < 0) return s
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c != '\\') { sb.append(c); i++; continue }
            if (i + 1 >= s.length) return null
            val e = s[i + 1]
            i += 2
            when (e) {
                'x' -> { val v = hex(s, i, 2) ?: return null; sb.append(v.toChar()); i += 2 }
                'u' -> {
                    if (i < s.length && s[i] == '{') {
                        val end = s.indexOf('}', i)
                        if (end < 0 || end - i - 1 !in 1..6) return null
                        val digits = s.substring(i + 1, end)
                        if (!digits.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null   /* ASCII hex only: no sign, no space, no other scripts' digits */
                        val cp = digits.toIntOrNull(16) ?: return null
                        if (cp > 0x10FFFF) return null
                        sb.appendCodePoint(cp); i = end + 1
                    } else { val v = hex(s, i, 4) ?: return null; sb.append(v.toChar()); i += 4 }
                }
                'n' -> sb.append('\n'); 'r' -> sb.append('\r'); 't' -> sb.append('\t')
                'b' -> sb.append('\b'); 'f' -> sb.append('\u000C'); 'v' -> sb.append('\u000B')
                '0' -> { if (i < s.length && s[i] in '0'..'9') return null; sb.append('\u0000') }
                in '1'..'9' -> return null /* legacy octal: not produced by YouTube, do not guess */
                '\n' -> {}
                '\r' -> { if (i < s.length && s[i] == '\n') i++ }
                '\u2028', '\u2029' -> {}
                else -> sb.append(e)
            }
        }
        return sb.toString()
    }

    private fun hex(s: String, at: Int, n: Int): Int? {
        if (at + n > s.length) return null
        var v = 0
        for (k in 0 until n) { val ch = s[at + k]; val d = if (ch.code < 128) Character.digit(ch, 16) else -1; if (d < 0) return null; v = v * 16 + d }
        return v
    }

    /** ASCII letters, digits and space stay; other ASCII becomes \xNN, everything else \uNNNN. Safe inside either quote style. */
    fun encode(s: String): String {
        val sb = StringBuilder(s.length + s.length / 4)
        val hexd = "0123456789abcdef"
        for (c in s) {
            val v = c.code
            when {
                c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == ' ' -> sb.append(c)
                v < 0x80 -> sb.append("\\x").append(hexd[v shr 4]).append(hexd[v and 15])
                else -> sb.append("\\u").append(hexd[v shr 12]).append(hexd[(v shr 8) and 15]).append(hexd[(v shr 4) and 15]).append(hexd[v and 15])
            }
        }
        return sb.toString()
    }
}
