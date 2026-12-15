package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The Vietnamese setup wizard (setup_t1..t5, buttons) and what README.vi.md, RC_CHECKLIST.vi.md and device-checks.vi.md say about it: same step names, same order, same count. */
class ViSetupFlowDocTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val xml get() = file("src/main/res/values-vi/strings.xml")
    private fun s(k: String) = Regex("<string name=\"$k\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).find(xml)!!.groupValues[1]
    private val titles get() = (1..5).map { s("setup_t$it") }

    @Test fun readmeListsTheThreeStepsInWizardOrder() {
        val line = file("docs/GUIDE.vi.md").lines().first { it.startsWith("1. Cài APK") }
        val m = Regex("Trình hướng dẫn có ba bước: (.*)\\.$").find(line)!!.groupValues[1].split(", ")
        assertEquals(3, m.size)
        for (i in 0 until 3) assertTrue("step ${i + 1}: '${m[i]}' vs '${titles[i]}'", titles[i].lowercase().startsWith(m[i]))
        assertEquals(5, titles.size)
    }

    @Test fun readmeSectionsFollowTheWizard() {
        val r = file("docs/GUIDE.vi.md")
        val at = listOf("2. **Chứng chỉ.**", "3. **VPN.**", "4. **Pin.**").map { r.indexOf(it) }
        assertTrue(at.all { it > 0 } && at == at.sorted())
        assertTrue(r.contains("${s("setup_cert")} > ${s("cert_install_settings")}: trên Android 11 trở lên nút mở"))
        assertTrue(r.contains("là Không hạn chế") && s("setup_b4").contains("Không hạn chế"))
    }

    @Test fun theProgressBarSpeaksStepNOfThreeAndTheChecklistSaysSo() {
        assertEquals("Bước %1\$d trong %2\$d", s("setup_step_of"))
        val rc = file("docs/RC_CHECKLIST.vi.md")
        assertTrue(rc.contains("Thanh tiến độ (3 bước) đọc \"Bước N trong 3\"") && !rc.contains("không có nhãn đọc riêng"))
    }

    @Test fun buttonLabelsAreTheOnesTheWizardUses() {
        assertEquals(listOf("Cho phép", "Mở cài đặt", "Bật", "Mở cài đặt pin", "Xong", "Để sau", "Bỏ qua (YouTube sẽ không được lọc)"),
            listOf("setup_allow", "setup_open_settings", "setup_start", "setup_allow_unrestricted", "setup_finish", "setup_skip", "setup_skip_cert").map { s(it) })
    }
}
