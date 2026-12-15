package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/ca-paths. Sources (primary): Pixel Phone Help "Add & remove certificates" (support.google.com/pixelphone/answer/2844832):
 * Android 13+ path is Settings > Security (or Security & privacy) > More security settings > Encryption & credentials > Install a certificate: AOSP 13-16 security_dashboard_settings.xml links security_advanced_settings and has no encryption_and_credential entry, while 12 and 12L link it directly (android.googlesource.com/platform/packages/apps/Settings, tags android-12.0.0_r1 to android-16.0.0_r1);
 * developer.android.com UserManager.DISALLOW_CONFIG_CREDENTIALS: an admin can disallow configuring user credentials.
 * Not sourced (stay unverified): Samsung, Xiaomi, Honor menu names, the "CA certificate" and "Install anyway" labels.
 */
class CaPathsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun strings(dir: String) = File("src/main/res/$dir/strings.xml").readText()
    private fun value(x: String, name: String) = Regex("""name="$name">(.*?)</string>""", RegexOption.DOT_MATCHES_ALL).find(x)!!.groupValues[1]

    @Test fun androidThirteenStepsStartAtMoreSecuritySettings() {
        val en = value(strings("values"), "setup_cert_steps_14")
        val b = en.indexOf("More security settings"); val c = en.indexOf("Encryption &amp; credentials")
        assertTrue("en: $en", b in 0 until c)
        assertFalse("en: $en", en.contains("More security &amp; privacy"))
    }
    @Test fun androidThirteenStepsStartAtMoreSecuritySettingsInVietnamese() {
        val vi = value(strings("values-vi"), "setup_cert_steps_14")
        assertTrue(vi, vi.indexOf("Chế độ cài đặt bảo mật khác") in 0 until vi.indexOf("Mã hóa và thông tin xác thực"))
    }
    @Test fun adminBlockHintExistsAndIsOnTheCertPage() {
        for (d in listOf("values", "values-vi")) assertTrue("$d cert_admin_hint", strings(d).contains("name=\"cert_admin_hint\""))
        assertTrue(File("src/main/java/com/ytfocus/app/ui/CertScreen.kt").readText().contains("R.string.cert_admin_hint"))
    }
    @Test fun adminHintSaysMayAndAsksTheAdministrator() {
        val en = value(strings("values"), "cert_admin_hint")
        assertTrue(en, en.contains("administrator") && en.contains("may"))
    }
}
