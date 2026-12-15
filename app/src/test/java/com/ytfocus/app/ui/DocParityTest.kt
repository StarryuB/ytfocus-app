package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Vietnamese docs say what the English docs say, line by line: same kind of line (heading, list item, numbered step, table row),
 * same numbers (1.000 and 1,000 count as the same, 3,8 as 3.8) and same code spans (text inside <...> may be translated).
 * README.md, RELEASE_NOTES_1.0.md and RC_CHECKLIST.md must match their .vi.md line for line; KNOWN_LIMITS.vi.md is a translation of the
 * first part only (the list of limits), so its first 21 lines are compared and a pointer line says the rest is English only.
 */
class DocParityTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun lines(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText().split('\n')

    private fun kind(l: String) = Regex("""^\s*(#+ |\d+\. |- |\|)""").find(l)?.groupValues?.get(1)?.trim() ?: if (l.isBlank()) "blank" else "text"
    private val grouped = Regex("""\d{1,3}([.,]\d{3})+""")
    private fun numbers(l: String) = Regex("""\d+(?:[.,]\d+)*""").findAll(l).map {
        val s = it.value; if (grouped.matches(s)) s.replace(Regex("[.,]"), "") else s.replace(',', '.')
    }.sorted().toList()
    private fun code(l: String) = Regex("`([^`]+)`").findAll(l).map { it.groupValues[1].trim().replace(Regex("<[^>]*>"), "<>") }.sorted().toList()

    private fun compare(en: String, vi: String, upTo: Int? = null) {
        val a = lines(en); val b = lines(vi)
        if (upTo == null) assertEquals("$vi has as many lines as $en", a.size, b.size)
        for (i in 0 until (upTo ?: a.size)) {
            assertEquals("$vi:${i + 1} kind", kind(a[i]), kind(b[i]))
            assertEquals("$vi:${i + 1} numbers: ${a[i].take(90)} | ${b[i].take(90)}", numbers(a[i]), numbers(b[i]))
            assertEquals("$vi:${i + 1} code spans", code(a[i]), code(b[i]))
        }
    }

    @Test fun readme() = compare("docs/GUIDE.md", "docs/GUIDE.vi.md")
    @Test fun releaseNotes() = compare("docs/RELEASE_NOTES_1.0.md", "docs/RELEASE_NOTES_1.0.vi.md")
    @Test fun rcChecklist() = compare("docs/RC_CHECKLIST.md", "docs/RC_CHECKLIST.vi.md")
    @Test fun knownLimitsList() = compare("docs/KNOWN_LIMITS.md", "docs/KNOWN_LIMITS.vi.md", upTo = 21)

    @Test fun knownLimitsViSaysTheRestIsEnglishOnly() {
        val vi = lines("docs/KNOWN_LIMITS.vi.md").joinToString("\n")
        assertTrue(vi.contains("chỉ có bản tiếng Anh: [docs/KNOWN_LIMITS.md](KNOWN_LIMITS.md)"))
    }

    @Test fun readmeViPointsToTheKnownLimitsFiles() {
        val vi = lines("docs/GUIDE.vi.md").joinToString("\n")
        assertTrue(vi.contains("[docs/KNOWN_LIMITS.vi.md](docs/KNOWN_LIMITS.vi.md) (English: [docs/KNOWN_LIMITS.md](docs/KNOWN_LIMITS.md))"))
    }

    /** The watchdog text agrees with the code: first restart at the next check, up to 5 minutes (RUNNING_MS), 1 minute with the lockdown on, gaps up to 10 minutes (MAX_MS). */
    @Test fun watchdogTimesAreTheSameInBothReadmes() {
        val en = lines("docs/GUIDE.md").first { it.contains("up to 5 minutes later") }; val vi = lines("docs/GUIDE.vi.md").first { it.contains("chậm nhất 5 phút sau") }
        assertTrue(en, en.contains("up to 5 minutes later (up to 1 minute with"))
        assertTrue(vi, vi.contains("chậm nhất 5 phút sau. Khi bật \"Chặn các đường kết nối không qua VPN\", chậm nhất 1 phút"))
        assertTrue(vi, !vi.contains("lần thử đầu sau khoảng một phút"))
    }

    /** Large bodies (chunked never refused, 1 MiB Content-Length passthrough, 40% or a third of the heap): same claims, both languages. */
    @Test fun largeBodiesSaysTheSameInBothLanguages() {
        val en = lines("docs/KNOWN_LIMITS.md")[14]; val vi = lines("docs/KNOWN_LIMITS.vi.md")[14]
        assertTrue(en, en.contains("is never refused for its size") && en.contains("a third when the heap is under 128 MiB"))
        assertTrue(vi, vi.contains("không bao giờ bị từ chối vì kích thước") && vi.contains("một phần ba heap khi dưới 128 MiB") && vi.contains("Content-Length trên 1 MiB"))
        assertTrue(vi, !vi.contains("không được lọc"))
    }

    /** A service that ends itself restarts after 3 s the first time (RebuildGate.RESTART_MS); a crash that repeats uses the watchdog back-off (CrashRestart.delayMs). Both READMEs say it that way. */
    @Test fun crashRestartIsTheFirstTimeOnly() {
        val en = lines("docs/GUIDE.md").first { it.contains("restarts within a few seconds") }; val vi = lines("docs/GUIDE.vi.md").first { it.contains("khoảng cách tăng từ 1 phút lên 2, 4, 8 rồi 10 phút") }
        assertTrue(en, en.contains("restarts within a few seconds") && en.contains("the gaps grow from 1 to 2, 4, 8 and then 10 minutes"))
        assertTrue(vi, vi.contains("bộ lọc chạy lại sau vài giây") && vi.contains("khoảng cách tăng từ 1 phút lên 2, 4, 8 rồi 10 phút"))
    }
}
