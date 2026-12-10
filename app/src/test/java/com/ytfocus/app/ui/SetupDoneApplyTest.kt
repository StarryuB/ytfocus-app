package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/setup-commit. isSetupDone runs on the main thread (MainActivity) and markSetupDone on a click: commit() blocks on disk there.
 * The app is one process, so apply() updates the in-memory map at once and every later getBoolean sees DONE. RED: commit() on the DONE flag.
 * NOT RUN (no gradle by instruction).
 */
class SetupDoneApplyTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src() = listOf("src/main/java/com/ytfocus/app/ui/SetupScreen.kt", "app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt").map(::File).first { it.exists() }.readText()

    @Test fun doneFlagIsNotWrittenWithCommit() {
        val s = src()
        assertFalse(Regex("""putBoolean\(DONE, true\)\.commit\(\)""").containsMatchIn(s))
        assertEquals(2, Regex("""putBoolean\(DONE, true\)\.apply\(\)""").findAll(s).count())
    }
}
