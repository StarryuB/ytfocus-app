package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * What StringsParityTest / PluralsParityTest do not cover (they sort the placeholders and drop the argument index):
 * 1) the argument INDEX and type of every placeholder are equal in EN and VI, for every <string> and every plural item (a VI "%2$s ... %1$d" is fine, "%1$s" where EN has "%1$d" is not);
 * 2) no string mixes positional (%1$d) and plain (%d) placeholders, and a string with two or more placeholders is positional (aapt: MissingFormatArgument / ImplicitSamePlaceholders);
 * 3) every EN plural has "one" and "other" (VI: "other" is the only form Vietnamese uses; a VI "one" item is allowed only as an exact copy of "other", it is never picked);
 * 4) escapes: no bare ' or " inside a value (Android drops or rejects it), no raw & or <, no stray % and no unknown backslash.
 * Source scan of values/strings.xml and values-vi/strings.xml. Not compiled, not run here.
 */
class StringsPlaceholderAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun text(dir: String) = listOf("src/main/res/$dir/strings.xml", "app/src/main/res/$dir/strings.xml").map(::File).first { it.exists() }.readText()
    private fun strings(dir: String) = Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(text(dir)).associate { it.groupValues[1] to it.groupValues[2] }
    private fun plurals(dir: String): Map<String, Map<String, String>> {
        val item = Regex("<item quantity=\"(\\w+)\">(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
        return Regex("<plurals name=\"([^\"]+)\"[^>]*>(.*?)</plurals>", RegexOption.DOT_MATCHES_ALL).findAll(text(dir))
            .associate { b -> b.groupValues[1] to item.findAll(b.groupValues[2]).associate { it.groupValues[1] to it.groupValues[2] } }
    }
    private val ph = Regex("%(?:(\\d+)\\$)?([sd])")
    /** index -> type; a plain placeholder takes the next index. */
    private fun byIndex(s: String): Map<Int, String> {
        val out = LinkedHashMap<Int, String>(); var n = 0
        for (m in ph.findAll(s)) { n++; out.putIfAbsent(m.groupValues[1].toIntOrNull() ?: n, m.groupValues[2]) }
        return out
    }
    private val en = strings("values"); private val vi = strings("values-vi")
    private val enP = plurals("values"); private val viP = plurals("values-vi")
    private fun allValues(): List<Triple<String, String, String>> =
        listOf("en" to en, "vi" to vi).flatMap { (l, d) -> d.map { Triple(l, it.key, it.value) } } +
        listOf("en" to enP, "vi" to viP).flatMap { (l, d) -> d.flatMap { (k, items) -> items.map { Triple(l, "$k/${it.key}", it.value) } } }

    @Test fun scanFindsStringsAndPlurals() { assertTrue(en.size > 100 && vi.size > 100); assertTrue(enP.size >= 5 && viP.size >= 5) }

    @Test fun sameIndexAndTypeInEnAndVi() {
        val bad = mutableListOf<String>()
        for ((k, e) in en) { val v = vi[k] ?: continue; if (byIndex(e) != byIndex(v)) bad += "string $k: en ${byIndex(e)} vs vi ${byIndex(v)}" }
        for ((k, items) in enP) for ((q, e) in items) for ((qv, v) in viP[k].orEmpty()) if (byIndex(e) != byIndex(v) && !(q != "other" && qv == "other"))
            bad += "plural $k: en/$q ${byIndex(e)} vs vi/$qv ${byIndex(v)}"
        assertTrue("placeholder index/type differs:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun noMixedOrMultiplePlainPlaceholders() {
        val bad = mutableListOf<String>()
        for ((l, k, t) in allValues()) {
            val idx = ph.findAll(t).map { it.groupValues[1] }.toList()
            if (idx.any { it.isEmpty() } && idx.any { it.isNotEmpty() }) bad += "$l $k mixes %1\$d and %d"
            if (idx.size > 1 && idx.any { it.isEmpty() }) bad += "$l $k has ${idx.size} plain placeholders (use %1\$..)"
        }
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }

    @Test fun enPluralsHaveOneAndOtherAndViHasOther() {
        for ((k, items) in enP) assertTrue("en plural $k needs one and other: ${items.keys}", "one" in items && "other" in items)
        for ((k, items) in viP) {
            assertTrue("vi plural $k needs other", "other" in items)
            for ((q, v) in items) if (q != "other") assertEquals("vi plural $k/$q is never used (vi has only 'other'); it must equal 'other'", items.getValue("other"), v)
        }
    }

    @Test fun escapesAreValid() {
        val bad = mutableListOf<String>()
        for ((l, k, t) in allValues()) {
            val quoted = t.trim().startsWith("\"")
            if (!quoted && Regex("(?<!\\\\)'").containsMatchIn(t)) bad += "$l $k: bare '"
            if (!quoted && Regex("(?<!\\\\)\"").containsMatchIn(t)) bad += "$l $k: bare \""
            if (Regex("&(?!amp;|lt;|gt;|quot;|apos;|#)").containsMatchIn(t)) bad += "$l $k: raw &"
            if (t.contains('<') && !Regex("<(b|i|u)>").containsMatchIn(t)) bad += "$l $k: raw <"
            if (Regex("%(?!(\\d+\\$)?[sd]|%)").containsMatchIn(t)) bad += "$l $k: stray %"
            if (Regex("\\\\[^n'\"@?u\\\\]").containsMatchIn(t)) bad += "$l $k: unknown backslash escape"
            if (t.startsWith("@") || t.startsWith("?")) bad += "$l $k: starts with @ or ? (read as a resource reference)"
        }
        assertTrue("bad escapes:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
