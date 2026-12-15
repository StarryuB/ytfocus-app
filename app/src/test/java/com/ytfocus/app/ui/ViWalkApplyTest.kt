package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** the owner's decisions on docs/vi-walk.md: B1 (Chrome's Vietnamese label), B2, B5, B6. B3, B7, B8, B10 stay as they are. */
class ViWalkApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private fun res(dir: String, key: String) = Regex("""name="$key">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(file("src/main/res/$dir/strings.xml"))!!.groupValues[1]

    /** B1: the Vietnamese texts name Chrome's Vietnamese menu item (Chrome Help hl=vi); "Automatic" stays English in quotes. */
    @Test fun vietnameseNamesChromesVietnameseSecureDnsLabel() {
        assertEquals("Nếu “Sử dụng DNS bảo mật” trong trình duyệt đặt nhà cung cấp tùy chỉnh, hãy tắt hoặc chọn “Automatic”.", res("values-vi", "status_doh_hint"))
        assertTrue(res("values-vi", "cert_cromite_hint").contains("Tắt “Sử dụng DNS bảo mật” trong Quyền riêng tư và bảo mật."))
        assertTrue(file("docs/GUIDE.vi.md").contains("Tắt “Sử dụng DNS bảo mật” trong Quyền riêng tư và bảo mật."))
        assertFalse(file("src/main/res/values-vi/strings.xml").contains("Use secure DNS"))
        assertFalse(file("docs/GUIDE.vi.md").contains("Use secure DNS"))
        assertTrue("English keeps Chrome's English label", res("values", "status_doh_hint").contains("Use secure DNS"))
    }

    /** B2 */
    @Test fun lockdownAlertEndsWithAWholePhrase() {
        assertTrue(res("values-vi", "alert_lockdown_text").endsWith("Chạm để mở cài đặt VPN và tắt mục chặn."))
    }

    /** B5: both certificate step texts ask the same way. */
    @Test fun screenLockReminderIsWorded_theSameInBothCertificateSteps() {
        for (k in listOf("setup_cert_steps", "setup_cert_steps_14", "ca_steps_honor")) assertTrue(k, res("values-vi", k).contains("Nếu được hỏi, hãy đặt khóa màn hình trước."))
        assertFalse(file("src/main/res/values-vi/strings.xml").contains("Nếu được hỏi, đặt"))
    }

    /** B6: the step 4 button says where it goes (the app's info page, then battery). */
    @Test fun stepFourButtonSaysItOpensBatterySettings() {
        assertEquals("Open battery settings", res("values", "setup_allow_unrestricted"))
        assertEquals("Mở cài đặt pin", res("values-vi", "setup_allow_unrestricted"))
    }
}
