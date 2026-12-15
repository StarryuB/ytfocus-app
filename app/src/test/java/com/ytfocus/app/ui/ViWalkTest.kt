package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Vietnamese walk (docs/vi-walk.md): two doc/app mismatches that are not wording choices.
 * The app says "DNS bảo mật" (StringsNamingTest) and Chrome's Vietnamese menu says "Sử dụng DNS bảo mật" (Chrome Help, hl=vi);
 * the README called it "DNS an toàn". The agreed system term is "Chặn các đường kết nối không qua VPN"; KNOWN_LIMITS.vi.md quoted another wording.
 */
class ViWalkTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()
    private val readme = file("docs/GUIDE.vi.md")
    private val limits = file("docs/KNOWN_LIMITS.vi.md")

    @Test fun secureDnsHasOneVietnameseNameInTheReadme() {
        assertFalse(readme, readme.contains("DNS an toàn"))
        assertFalse(readme, Regex("""(?<!Use )[Ss]ecure DNS""").containsMatchIn(readme.replace("Use secure DNS", "")))
        assertTrue(readme.contains("5. **DNS bảo mật.** DNS bảo mật là cách trình duyệt tự tra tên miền có mã hóa, và nó bỏ qua bộ lọc. Tắt DNS bảo mật trong trình duyệt (Chrome / Cromite: Cài đặt > Quyền riêng tư và bảo mật > Sử dụng DNS bảo mật)"))
        assertTrue(readme.contains("**DNS bảo mật trong trình duyệt.**"))
        assertTrue(readme.contains("nhà cung cấp DNS bảo mật riêng"))
    }

    @Test fun knownLimitsQuotesTheAgreedVpnTerm() {
        assertFalse(limits.contains("Chặn kết nối khi không có VPN"))
        assertTrue(limits.contains("**\"Chặn các đường kết nối không qua VPN\" và lỗi tạm thời.**"))
    }
}
