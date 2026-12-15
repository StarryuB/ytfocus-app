package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The VI docs quote the VI screen, not the EN one and not a paraphrase: each quoted app string is the exact values-vi text. */
class DocViUiQuotesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun doc(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private val xml = listOf("src/main/res/values-vi/strings.xml", "app/src/main/res/values-vi/strings.xml").map(::File).first { it.exists() }.readText()
    private fun vi(k: String) = Regex("name=\"$k\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1].replace("\\'", "'")

    @Test fun quotedStringsAreTheExactViText() {
        for ((p, k) in listOf(
            "docs/GUIDE.vi.md" to "attn_proxy", "docs/GUIDE.vi.md" to "alert_noalarm_title",
            "docs/RELEASE_NOTES_1.0.vi.md" to "browser_get",
            "docs/RC_CHECKLIST.vi.md" to "vpn_denied", "docs/RC_CHECKLIST.vi.md" to "alert_stopped_title", "docs/RC_CHECKLIST.vi.md" to "t_hideInaptShelves"))
            assertTrue("$p must quote $k as \"${vi(k)}\"", doc(p).contains(vi(k)))
    }
    @Test fun noEnglishOrParaphrasedUiQuotesInViDocs() {
        val stale = listOf("VPN permission denied", "Block connections without VPN", "Get Chrome", "filter stopped", "Chặn kết nối khi không có VPN", "Ẩn shelf không phù hợp", "không đặt được báo thức", "YouTube chưa được lọc")
        for (p in listOf("docs/GUIDE.vi.md", "docs/RELEASE_NOTES_1.0.vi.md", "docs/RC_CHECKLIST.vi.md")) for (s in stale) assertTrue("$p still says \"$s\"", !doc(p).contains(s))
    }
}
