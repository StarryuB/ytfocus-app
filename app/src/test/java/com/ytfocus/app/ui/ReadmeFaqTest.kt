package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** README.md and README.vi.md both carry a quick-questions section right after "What it does", with the same four answers in the same order on the same lines. Every claim in it rests on code that is pinned here. */
class ReadmeFaqTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun faq(p: String, head: String): List<String> {
        val l = file(p).lines(); val i = l.indexOf(head)
        assertTrue("$p has no \"$head\"", i > 0)
        return l.drop(i + 1).takeWhile { !it.startsWith("## ") }.filter { it.isNotBlank() }
    }

    @Test fun bothReadmesHaveTheSectionAtTheSameLine() {
        assertEquals(file("docs/GUIDE.md").lines().indexOf("## Quick questions"), file("docs/GUIDE.vi.md").lines().indexOf("## Hỏi nhanh"))
        val en = file("docs/GUIDE.md").lines(); assertTrue(en[en.indexOf("## Quick questions") - 2].startsWith("- ") && en[en.indexOf("## Quick questions") + 7] == "## Install")
    }

    @Test fun fourAnswersInTheSameOrder() {
        val en = faq("docs/GUIDE.md", "## Quick questions"); val vi = faq("docs/GUIDE.vi.md", "## Hỏi nhanh")
        assertEquals(4, en.size); assertEquals(4, vi.size)
        assertEquals(listOf("**Does the app read my passwords?**", "**How do I turn it off?**", "**How do I know it is working?**", "**Which sites can the certificate be used for?**"), en.map { it.substringAfter("- ").substringBefore("** ") + "**" })
        assertEquals(listOf("**Ứng dụng có đọc mật khẩu của tôi không?**", "**Tắt thế nào?**", "**Sao biết đang chạy?**", "**Chứng chỉ dùng được cho trang nào?**"), vi.map { it.substringAfter("- ").substringBefore("** ") + "**" })
    }

    @Test fun noJargonNoBranchNames() {
        for ((p, h) in listOf("docs/GUIDE.md" to "## Quick questions", "docs/GUIDE.vi.md" to "## Hỏi nhanh")) for (l in faq(p, h)) {
            assertTrue(l, !l.contains("Name Constraints") && !l.contains("OpenSSL") && !l.contains("SNI") && !Regex("(?<!\\w)(lane|bấm|app)(?!\\w)").containsMatchIn(if (p == "docs/GUIDE.md") l.replace("app", "") else l))
            for (s in l.split(Regex("(?<=[.!?:]) "))) assertTrue("sentence too long: $s", s.split(" ").size <= 40)
        }
    }

    @Test fun quotedNamesAreTheAppsOwn() {
        val en = file("src/main/res/values/strings.xml"); val vi = file("src/main/res/values-vi/strings.xml")
        val e = faq("docs/GUIDE.md", "## Quick questions").joinToString("\n"); val v = faq("docs/GUIDE.vi.md", "## Hỏi nhanh").joinToString("\n")
        for ((k, a, b) in listOf(Triple("stop_filter", "Turn filter off", "Tắt bộ lọc"), Triple("stop_vpn", "Stop", "Dừng"), Triple("notif_title", "YTFocus is filtering YouTube", "YTFocus đang lọc YouTube"), Triple("vpn_running", "Filter is on", "Bộ lọc đang bật"))) {
            assertTrue(k, en.contains("name=\"$k\">$a<") && vi.contains("name=\"$k\">$b<")); assertTrue("\"$a\"", e.contains("\"$a\"")); assertTrue("\"$b\"", v.contains("\"$b\""))
        }
        assertTrue(e.contains("\"Block connections without VPN\"") && v.contains("\"Chặn các đường kết nối không qua VPN\""))
    }

    @Test fun codeBehindTheClaims() {
        assertTrue(file("src/main/java/com/ytfocus/app/inject/FilterConfig.kt").contains("return h == \"youtube.com\" || h.endsWith(\".youtube.com\")"))
        val c = file("src/main/java/com/ytfocus/app/proxy/Certs.kt"); assertTrue(c.contains("CA_PERMITTED_DNS = \"youtube.com\"") && c.contains("addExtension(Extension.nameConstraints, true,"))
        assertTrue(file("src/main/AndroidManifest.xml").contains("android:allowBackup=\"false\""))
        assertTrue(file("src/main/java/com/ytfocus/app/ui/HomeScreen.kt").contains("R.string.stop_filter"))
        assertTrue(file("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").let { it.contains("R.string.stop_vpn") && it.contains("R.string.notif_title") })
    }
}
