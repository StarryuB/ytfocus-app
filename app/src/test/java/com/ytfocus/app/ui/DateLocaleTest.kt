package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The app language is a per-app override (L10n.wrap sets the Configuration locale only, never Locale.setDefault).
 * So a date formatted with Locale.getDefault() follows the DEVICE language: Vietnamese text with "Dec 8, 2026" on an English phone.
 * The expiry line must take its locale from the app language (L10n.current), never the device default. Source scan.
 */
class DateLocaleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val dir = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }

    @Test fun l10nDoesNotSetTheProcessDefault() {
        assertTrue(!File(dir, "com/ytfocus/app/L10n.kt").readText().contains("Locale.setDefault"))
    }

    @Test fun expiryLineUsesTheAppLocaleNotTheDeviceDefault() {
        val cert = File(dir, "com/ytfocus/app/ui/CertScreen.kt").readText()
        assertTrue("CertScreen must not format with Locale.getDefault()", !cert.contains("Locale.getDefault()"))
        assertTrue("CertScreen takes the locale from the app language (L10n.current)", cert.contains("Locale.forLanguageTag(com.ytfocus.app.L10n.current("))
    }

    @Test fun noScreenFormatsWithTheDeviceDefault() {
        val bad = File(dir, "com/ytfocus/app/ui").listFiles { f -> f.extension == "kt" }!!.filter { it.readText().contains("Locale.getDefault()") }.map { it.name }
        assertTrue("ui files using Locale.getDefault(): $bad", bad.isEmpty())
    }
}
