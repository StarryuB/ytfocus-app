package com.ytfocus.app

import java.io.File

/** test-reliability3: a source file by path relative to the module, found whether the working directory is app/ (Gradle) or the repo root. */
internal object SrcRoot {
    fun file(rel: String): File = listOf(rel, "app/$rel").map { File(it) }.firstOrNull { it.isFile } ?: throw java.io.FileNotFoundException("$rel (cwd ${File(".").absolutePath})")
}

/** test-reliability3: source text for a pin. Comments are dropped first (a comment that repeats a pinned token must not satisfy the pin, one between two pinned tokens must not break it), then all whitespace. String and char literals are left alone. */
internal object SrcPin {
    fun strip(src: String): String {
        val o = StringBuilder(); var i = 0; val n = src.length
        while (i < n) {
            val c = src[i]
            when {
                src.startsWith("//", i) -> { while (i < n && src[i] != '\n') i++ }
                src.startsWith("/*", i) -> { var depth = 1; i += 2; while (i < n && depth > 0) { if (src.startsWith("/*", i)) { depth++; i += 2 } else if (src.startsWith("*/", i)) { depth--; i += 2 } else i++ } }
                src.startsWith("\"\"\"", i) -> { val e = src.indexOf("\"\"\"", i + 3).let { if (it < 0) n - 3 else it }; o.append(src, i, e + 3); i = e + 3 }
                c == '"' || c == '\'' -> { o.append(c); i++; while (i < n && src[i] != c) { if (src[i] == '\\' && i + 1 < n) { o.append(src[i]); i++ }; o.append(src[i]); i++ }; if (i < n) { o.append(c); i++ } }
                else -> { o.append(c); i++ }
            }
        }
        return o.toString()
    }
    fun flat(src: String): String = strip(src).filterNot { it.isWhitespace() }
    fun flatOf(rel: String): String = flat(SrcRoot.file(rel).readText())
    /** Text from [a] up to (not including) [b], searched after [a]; fails loudly when a marker is missing instead of returning a wrong slice. Markers are in flat form (no whitespace). */
    fun between(flatText: String, a: String, b: String): String {
        val i = flatText.indexOf(a); if (i < 0) throw AssertionError("start marker not found (renamed? update the pin): $a")
        val j = flatText.indexOf(b, i + a.length); if (j < 0) throw AssertionError("end marker not found after '$a' (renamed? update the pin): $b")
        return flatText.substring(i, j)
    }
    fun count(flatText: String, token: String): Int { var n = 0; var i = flatText.indexOf(token); while (i >= 0) { n++; i = flatText.indexOf(token, i + token.length) }; return n }
}
