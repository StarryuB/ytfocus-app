package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's wording decisions: "chạm" for taps on the screen (system keys keep "bấm"), and one sentence made easier to read. */
class DocViApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun adminHintSaysChamNotBam() {
        val xml = file("src/main/res/values-vi/strings.xml")
        val hint = Regex("""name="cert_admin_hint">(.*?)</string>""").find(xml)!!.groupValues[1]
        assertTrue(hint, hint.contains("không chạm được “Cài đặt chứng chỉ”"))
        assertTrue("no string in values-vi says bấm", !xml.contains("bấm"))
    }

    @Test fun readmeSentenceReadsEasily() {
        val r = file("docs/GUIDE.vi.md")
        assertTrue(r.contains("không đọc được sẽ được giữ nguyên") && !r.contains("được được"))
    }

    @Test fun checklistKeepsBamOnlyForSystemKeys() {
        val c = file("docs/RC_CHECKLIST.vi.md")
        assertTrue(c.contains("đợi 1 giây không chạm gì") && !c.contains("không bấm gì"))
        for (l in c.lines().filter { it.contains("bấm") }) assertTrue("bấm only next to a system key: $l", Regex("space|Back|Space").containsMatchIn(l))
    }

    @Test fun proposalsFileRecordsTheApplied() {
        val p = file("docs/vi-proposals.md")
        assertTrue(p.contains("## C. Đã áp dụng") && p.contains("cert_admin_hint"))
    }
}
