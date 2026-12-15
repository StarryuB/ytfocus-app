package com.ytfocus.app.inject

/** The three keyword-box options, as stored and as the Keywords page edits them. */
data class KeywordOptions(val word: Boolean = false, val regex: Boolean = true, val viIy: Boolean = false)

/**
 * Import and export of the keyword box as a file.
 *
 * Export writes the lines the box holds, one per line, under a one-line header that says what the file is; the text is the same
 * syntax the box uses (KeywordRule), so an exported file can be edited in any editor and imported again.
 *
 * Import reads a text file: lines are trimmed, blank lines are dropped, a line starting with "# " or "##" is a comment (a "#@"
 * line is a channel scope, and a "#shorts" line is a keyword), and the result is de-duplicated with the box's own rule (KeywordText.dedupe), so importing the same file
 * twice does not double a list. A JSON file exported by a later version ({ "format": "ytfocus-keywords", "lines": [...] }) is
 * accepted too. Nothing here touches storage: the caller writes the merged text with Settings.setKeywords.
 */
object KeywordIo {
    /** A bigger file is refused before it is read: the box itself holds at most KeywordText.MAX_BOX_CHARS. */
    const val MAX_IMPORT_BYTES = 256 * 1024
    const val HEADER = "# YTFocus keyword list, one rule per line (see docs/KEYWORD-RULES.md)"
    const val JSON_FORMAT = "ytfocus-keywords"
    const val JSON_VERSION = 1

    enum class Merge { REPLACE, APPEND }

    /** What the file looks like. */
    fun exportText(lines: List<String>): String = buildString {
        append(HEADER).append('\n')
        for (l in lines) append(l).append('\n')
    }

    fun exportJson(lines: List<String>): String {
        val a = org.json.JSONArray()
        for (l in lines) a.put(l)
        return org.json.JSONObject().put("format", JSON_FORMAT).put("version", JSON_VERSION).put("lines", a).toString(2)
    }

    /** At most [max] bytes of a file, or null when it is longer or cannot be read: the caller says the file is not a keyword list. */
    fun readBounded(ins: java.io.InputStream, max: Int = MAX_IMPORT_BYTES): String? {
        return try {
            val buf = ByteArray(8192)
            val out = java.io.ByteArrayOutputStream(minOf(max, 8192))
            var total = 0
            var tooBig = false
            while (!tooBig) {
                val n = ins.read(buf)
                if (n < 0) break
                total += n
                if (total > max) { tooBig = true; break }
                out.write(buf, 0, n)
            }
            if (tooBig) null else String(out.toByteArray(), Charsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    /** True when the text is a JSON keyword file (its first non-blank character is "{"). */
    fun looksJson(text: String): Boolean = text.trimStart('\uFEFF', ' ', '\t', '\r', '\n').startsWith("{")

    /**
     * The lines a file holds, in box syntax. Comments and blank lines are dropped, a "#@" scope line is kept (it changes the
     * meaning of the lines under it), and the list is de-duplicated. A file that is not readable as a keyword list gives null.
     */
    fun parseImport(text: String): List<String>? {
        val body = text.removePrefix("\uFEFF")
        if (body.toByteArray(Charsets.UTF_8).size > MAX_IMPORT_BYTES) return null
        if (looksJson(body)) return parseJson(body)
        val out = ArrayList<String>()
        for (raw in KeywordText.rawLines(body)) {
            val line = KeywordText.line(raw)
            if (line.isEmpty()) continue
            /* a comment is "# " or "##": "#shorts" is a keyword people block, so a bare "#" is not enough to drop a line */
            if (line.startsWith("# ") || line == "#" || line.startsWith("##")) continue
            out.add(line)
        }
        return KeywordText.dedupe(out)
    }

    private fun parseJson(text: String): List<String>? = try {
        val o = org.json.JSONObject(text)
        if (o.optString("format") != JSON_FORMAT) null else {
            val a = o.optJSONArray("lines") ?: return emptyList()
            val out = ArrayList<String>(a.length())
            for (i in 0 until a.length()) (a.opt(i) as? String)?.let { s -> KeywordText.line(s) }?.takeIf { it.isNotEmpty() }?.let { out.add(it) }
            KeywordText.dedupe(out)
        }
    } catch (_: Throwable) {
        null   /* not JSON, or deeper than the parser can take: the caller says the file is not a keyword list */
    }

    /**
     * The box text after an import. REPLACE keeps only the file; APPEND keeps what the box holds and adds the file's lines that are
     * not already there (same de-duplication as the box). The result is clamped to the box limits, so an import cannot store more
     * than the box can hold.
     */
    fun merge(existing: List<String>, imported: List<String>, mode: Merge): List<String> {
        val merged = when (mode) {
            Merge.REPLACE -> imported
            Merge.APPEND -> KeywordText.dedupe(existing + imported)
        }
        return KeywordText.lines(merged.joinToString("\n"))
    }
}
