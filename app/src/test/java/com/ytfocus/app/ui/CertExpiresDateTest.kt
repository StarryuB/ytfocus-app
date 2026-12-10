package com.ytfocus.app.ui

import java.io.File
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The certificate expiry line is read by TalkBack: the month is spelled out in VI and EN. */
class CertExpiresDateTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val now = 1796700000000L - 30 * 86_400_000L // 30 days before 8 Dec 2026 (UTC noon-ish)

    @Test fun viSpellsTheMonth() {
        val s = caExpiryDate(30, now, Locale.forLanguageTag("vi"))
        assertTrue(s, s.contains("tháng") && !s.contains("thg"))
        assertTrue(s, s.contains("2026"))
    }
    @Test fun enSpellsTheMonth() {
        val s = caExpiryDate(30, now, Locale.ENGLISH)
        assertTrue(s, s.contains("December") && s.contains("2026"))
    }
    @Test fun screenFormatsTheDateInTheAppLanguage() {
        // The date follows the language the user chose in the app (L10n.current), not the phone's locale and not whatever the composition configuration holds.
        val dir = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val cert = File(dir, "com/ytfocus/app/ui/CertScreen.kt").readText()
        assertTrue(cert.contains("java.util.Locale.forLanguageTag(com.ytfocus.app.L10n.current(androidx.compose.ui.platform.LocalContext.current))"))
        assertTrue(!cert.contains("configuration.locales"))
        assertTrue(!cert.contains("Locale.getDefault()"))
        val l10n = File(dir, "com/ytfocus/app/L10n.kt").readText()
        assertTrue(l10n.contains("fun current(ctx: Context): String"))
        for (f in dir.walkTopDown().filter { it.extension == "kt" }) assertTrue(f.name + " formats with the phone locale", !f.readText().contains("DateFormat.getDateInstance(DateFormat.LONG)") && !Regex("DateFormat\\.get\\w+Instance\\((?:[^,()]*)\\)").containsMatchIn(f.readText()))
    }

    @Test fun screenUsesTheHelperAndNothingElseFormatsDates() {
        val dir = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        val cert = File(dir, "com/ytfocus/app/ui/CertScreen.kt").readText()
        assertTrue(cert.contains("caExpiryDate(d, System.currentTimeMillis(), "))
        val users = dir.walkTopDown().filter { it.extension == "kt" && it.readText().contains("DateFormat.") }.map { it.name }.toList()
        assertEquals(listOf("CertScreen.kt"), users)
        assertEquals(1, Regex("DateFormat\\.MEDIUM|DateFormat\\.SHORT").findAll(cert).count() + 1)
    }
}
