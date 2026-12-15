package com.ytfocus.app.data

import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

/** resetStoreForTest must leave the file free: a store opened right after the reset (same file) must not throw "multiple DataStores active". */
class StoreResetJoinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun reopenRightAfterReleaseNeverThrows() {
        val dir = java.nio.file.Files.createTempDirectory("storejoin").toFile()
        val file = File(dir, "ytfocus_prefs.preferences_pb")
        repeat(60) { n ->
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
            val ds = SettingsStore.open(file, scope)
            runBlocking { SettingsStore.setKeywords(ds, "k$n") }
            releaseStoreScope(scope)
            val again = SettingsStore.open(file, CoroutineScope(SupervisorJob() + Dispatchers.IO).also { sc -> scopes += sc })
            assertEquals(listOf("k$n"), runBlocking { SettingsStore.rawKeywordsFlow(again).first() })
            releaseStoreScope(scopes.removeLast())
        }
        dir.deleteRecursively()
    }
    private val scopes = ArrayDeque<CoroutineScope>()

    @Test fun releaseOfNullIsHarmless() { releaseStoreScope(null) }

    @Test fun settingsResetWaitsForTheScope() {
        val src = File("src/main/java/com/ytfocus/app/data/Settings.kt").let { if (it.exists()) it else File("app/" + it.path) }.readText()
        assert(src.contains("cancelAndJoin")) { "releaseStoreScope must cancelAndJoin" }
        assert(src.contains("withTimeoutOrNull")) { "the wait needs a timeout" }
    }
}
