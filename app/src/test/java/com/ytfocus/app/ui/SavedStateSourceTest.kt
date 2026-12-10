package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The manifest has no configChanges, so rotation, a font-size change and a language change recreate the Activity and
 * every plain remember is lost. State that is user input or progress must use rememberSaveable. Text scan of the sources.
 */
class SavedStateSourceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val root = listOf(File("src/main/java/com/ytfocus/app"), File("app/src/main/java/com/ytfocus/app")).first { it.isDirectory }

    /** file -> variables whose declaration `var X by ...` must use rememberSaveable */
    private val mustSurvive = mapOf(
        "MainActivity.kt" to listOf("screen", "editing"),                                  // which page is open
        "ui/SetupScreen.kt" to listOf("skippedBattery", "skippedNotif", "skippedCert", "certFallback", "vpnDenied"), // wizard progress
        "ui/HomeScreen.kt" to listOf("keywords", "kwCommitted", "tfv", "denied"),          // Keywords page text, VPN refusal note
        "ui/TopicsUi.kt" to listOf("name", "kw", "ch", "tfv", "syntaxOpen"), // topic editor text and toggles
        "ui/CertScreen.kt" to listOf("failed"),                                            // install failure note
    )

    @Test fun userInputAndProgressSurviveRecreate() {
        val bad = mutableListOf<String>()
        for ((file, vars) in mustSurvive) {
            val lines = File(root, file).readLines()
            for (v in vars) {
                val decl = lines.withIndex().filter { Regex("""\bvar $v by\b""").containsMatchIn(it.value) }
                if (decl.isEmpty()) bad += "$file: no declaration of $v found (scan broken or renamed)"
                for ((i, l) in decl) if (!l.contains("rememberSaveable")) bad += "$file:${i + 1} var $v uses plain remember"
            }
        }
        assertTrue("state lost on rotation, font or language change:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
