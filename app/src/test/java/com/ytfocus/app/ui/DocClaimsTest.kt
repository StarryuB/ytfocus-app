package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Claims in the release docs (notes and checklist, EN/VI) match the code, strings.xml and build.gradle.kts. */
class DocClaimsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private fun res(d: String, k: String) = Regex("""name="$k">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
        .find(listOf(File("src/main/res/$d/strings.xml"), File("app/src/main/res/$d/strings.xml")).first { it.isFile }.readText())!!.groupValues[1]
    private fun src(p: String) = listOf(File("src/main/java/com/ytfocus/app/$p"), File("app/src/main/java/com/ytfocus/app/$p")).first { it.isFile }.readText()
    private val notes = file("docs/RELEASE_NOTES_1.0.md")
    private val notesVi = file("docs/RELEASE_NOTES_1.0.vi.md")
    private val check = file("docs/RC_CHECKLIST.md")
    private val checkVi = file("docs/RC_CHECKLIST.vi.md")

    @Test fun noTwoBrowserClaims() {
        for (s in listOf("Filters youtube.com in Chrome and Cromite", "Only Chrome and Cromite are filtered", "Neither Chrome nor Cromite", "these two browsers"))
            assertTrue("notes: $s", !notes.contains(s))
        for (s in listOf("trong Chrome và Cromite trên", "Chỉ Chrome và Cromite được lọc", "Chưa cài Chrome hay Cromite", "hai trình duyệt này"))
            assertTrue("notes vi: $s", !notesVi.contains(s))
    }

    @Test fun browserMissingQuotedAsInTheApp() {
        assertTrue(notes.contains(res("values", "browser_missing")))
    }

    @Test fun checklistSpokenLabelsExist() {
        for (k in listOf("vpn_running", "vpn_stopped")) {
            assertTrue("checklist $k", check.contains("\"" + res("values", k) + "\""))
            assertTrue("checklist vi $k", checkVi.contains("\"" + res("values-vi", k) + "\""))
        }
        assertTrue(!check.contains("Tap again to delete") && !checkVi.contains("Tap again to delete"))
        assertTrue(!check.contains("Wait 6 seconds"))
        assertTrue(check.contains("Undo") && check.contains("Deleted <name>") && !check.contains("Deleted: "))   // topic_deleted is "Deleted %1$s", no colon
        assertTrue(checkVi.contains("Hoàn tác"))
    }

    @Test fun undoWindowAndKeywordLimitMatchCode() {
        val w = Regex("""WINDOW_MS = (\d+)_000L""").find(src("ui/TopicsUi.kt"))!!.groupValues[1]
        assertTrue(check.contains("Wait $w seconds"))
        assertTrue(checkVi.contains("Đợi $w giây"))
        val n = Regex("""MAX_LINES = (\d+)""").find(src("inject/KeywordText.kt"))!!.groupValues[1].toInt()
        assertTrue("checklist pastes more than the limit", Regex("""paste ([\d,]+) lines""").find(check)!!.groupValues[1].replace(",", "").toInt() > n)
        assertTrue(check.contains("Only the first $n lines or 256 KiB are kept"))
    }

    @Test fun versionCodeIsTheBuildOne() {
        val g = file("app/build.gradle.kts")
        val code = Regex("""versionCode = (\d+)""").find(g)!!.groupValues[1]
        val name = Regex("""versionName = "([^"]+)"""").find(g)!!.groupValues[1]
        assertTrue(check.contains("it is $code at $name"))
        assertTrue(checkVi.contains("($name là $code)"))
    }

    @Test fun numbersMatchCode() {
        assertEquals("6", (Regex("""MAX_REWRITE = (\d+) \* 1024 \* 1024""").find(src("proxy/Http1.kt"))!!.groupValues[1]))
        assertTrue(notes.contains("size limit (6 MiB for HTML, 4 MiB for JSON)"))
        assertTrue(src("vpn/Watchdog.kt").contains("INTERVAL_MS = 60_000L") && notes.contains("every 60 seconds") && notesVi.contains("mỗi 60 giây"))
        assertTrue(src("vpn/YtIpSet.kt").contains("ttlFloorMs: Long = 24 * 3_600_000L") && notes.contains("for 24 hours per address"))
        assertTrue(src("vpn/YtVpnService.kt").contains("listOf(\"8.8.8.8\", \"1.1.1.1\")") && notes.contains("8.8.8.8, then 1.1.1.1"))
        val v = Regex(""""version"\s*:\s*(\d+)""").find(file("filters/filters.json"))!!.groupValues[1]
        assertTrue(notes.contains("bundled filter list in this build is version $v"))
        assertTrue(src("ui/SetupFlow.kt").contains("STEPS = 3") && check.contains("3 steps"))
        // no code speaks "Step N of 4": the docs must not claim it is spoken
        for ((n, t) in listOf("checklist" to check, "device-checks" to file("docs/device-checks.md"))) assertTrue("$n claims a spoken Step N of 4", !t.contains("spoken as \"Step N of 4\""))
        assertTrue(!src("ui/SetupScreen.kt").contains("Step %") && !src("ui/SetupScreen.kt").contains("\"Step "))
    }

    @Test fun statusStringsQuotedExist() {
        assertTrue(res("values", "status_page_skipped").startsWith("Pages shown without filtering: "))
        assertTrue(notes.contains("\"Pages shown without filtering: N\""))
        assertTrue(file("app/src/main/res/values/strings.xml").contains("Filtering skipped: %1\$d response"))
    }

    @Test fun unrelatedResultsSentenceIsNotBackwards() {
        // hideInapt (Unrelated results) is on by default; the search shelves switch (hideInaptShelves) is the one that is off.
        assertTrue(!notes.contains("still show by default, because their switch is off by default"))
        assertTrue(!notesVi.contains("vẫn bật theo mặc định (chỉ là chỗ quảng cáo)"))
        assertTrue(notes.contains("hideInaptShelves"))
    }
}
