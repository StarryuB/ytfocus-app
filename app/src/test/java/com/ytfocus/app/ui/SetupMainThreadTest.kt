package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/setup-main-thread. Setup, Settings (Reset filter list) and the first-run check do their prefs, KeyStore scan and file work off Main;
 * the first frame uses the last result (SetupReads.last), and Setup draws nothing until the first read (no wrong step flashed).
 * Also: StatusFixesTest called caNote() (package proxy) without a qualifier, a test-compile error.
 * RED: SetupReads does not exist (compile error); the scans fail on the old code. NOT RUN (no gradle).
 */
class SetupMainThreadTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun src(p: String) = file("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").readText()
    private fun tst(p: String) = file("src/test/java/com/ytfocus/app/$p", "app/src/test/java/com/ytfocus/app/$p").readText()
    private fun flat(s: String) = s.replace(Regex("\\s+"), "")

    /* static cache: an earlier Setup compose test in the same JVM fills it */
    @org.junit.Before fun resetCache() { SetupReads.last = null }
    @Test fun nothingCachedBeforeTheFirstRead() { assertNull(SetupReads.last) }
    @Test fun setupReadsRunOnIoAndSeedFromTheCache() {
        val s = flat(src("ui/SetupScreen.kt"))
        assertFalse(s.contains("remember(tick){notifOk(ctx)}")); assertFalse(s.contains("remember(tick){isCaInstalled(ctx)}")); assertFalse(s.contains("remember(tick){batteryOk(ctx)}"))
        assertTrue(s.contains("withContext(Dispatchers.IO){SetupReads.read(ctx)}"))
        assertTrue(s.contains("mutableStateOf(SetupReads.last)"))
        assertTrue(s.contains("scope.launch(Dispatchers.IO){markSetupDone(ctx)"))
    }
    @Test fun migrationScansTheStoreOnlyAfterAnEarlierRun() {
        val s = flat(src("ui/SetupScreen.kt"))
        assertTrue(s.contains("valran=SetupFlow.hasRun(ctx)if(ran&&SetupFlow.shouldMigrate(false,isCaInstalled(ctx),ran))"))
        assertFalse(s.contains("shouldMigrate(false,isCaInstalled(ctx),SetupFlow.hasRun(ctx))"))
    }
    @Test fun resetFiltersFileWorkIsOffMain() {
        val s = flat(src("ui/SettingsScreen.kt"))
        assertTrue(s.contains("scope.launch(Dispatchers.IO){valkept=com.ytfocus.app.inject.Filters.resetKeepingCopy(ctx);if(kept){"))
        assertTrue(s.contains("scope.launch(Dispatchers.IO){com.ytfocus.app.inject.Filters.undoReset(ctx)"))
        assertTrue(s.contains("withContext(Dispatchers.IO){com.ytfocus.app.inject.Filters.dropUndoCopy(ctx)}"))
    }
    @Test fun statusFixesTestQualifiesCaNote() {
        val t = tst("ui/StatusFixesTest.kt")
        assertFalse(Regex("""[^.\w]caNote\(""").containsMatchIn(t))
        assertTrue(t.contains("com.ytfocus.app.proxy.caNote("))
    }
}
