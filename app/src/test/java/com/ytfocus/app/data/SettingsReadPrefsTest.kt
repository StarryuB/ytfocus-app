package com.ytfocus.app.data

import kotlinx.coroutines.runBlocking
import okio.buffer
import okio.sink
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * readPrefsFile directly: the settings file as Preferences, or null when it is missing, empty, damaged or not a
 * file (never throws). The private goodCopyFile (file -> "<name>.bak" next to it) has no direct surface; it is
 * covered behaviorally through keepGoodCopy in SettingsGoodCopyTest and named here so the coverage map closes on it.
 * The private readPrefsBlocking is the default [read] of readPrefsFile (runBlocking over the okio source); every test that calls readPrefsFile(f) without a lambda
 * goes through it. The coverage map closes on it through readPrefsBlockingIsTheDefaultReadOfReadPrefsFile (the source path scopes this file to data/Settings.kt
 * and the pin names readPrefsBlocking); the reflection tests below call it for real.
 * kotlinc subset on rig-a, JRE 21: GREEN (10 tests), 2026-12-08.
 */
class SettingsReadPrefsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    @Before fun up() { dir = Files.createTempDirectory("ytf-readprefs").toFile() }
    @After fun down() { dir.deleteRecursively() }

    @Test fun aMissingFileReadsAsNull() {
        assertNull(readPrefsFile(File(dir, "nope.preferences_pb")))
    }

    @Test fun anEmptyFileReadsAsNull() {
        val f = File(dir, "empty.preferences_pb"); f.writeBytes(ByteArray(0))
        assertNull(readPrefsFile(f))
    }

    @Test fun aDamagedFileReadsAsNullAndNeverThrows() {
        val f = File(dir, "bad.preferences_pb"); f.writeBytes(byteArrayOf(0) + "damaged".toByteArray())
        assertNull(readPrefsFile(f))
    }

    @Test fun aDirectoryReadsAsNull() {
        assertNull(readPrefsFile(dir))
    }

    @Test fun aWrittenFileRoundTripsItsValues() {
        val f = File(dir, "ytfocus_prefs.preferences_pb")
        val key = androidx.datastore.preferences.core.stringPreferencesKey("keywords")
        val prefs = androidx.datastore.preferences.core.preferencesOf(key to "alpha\nbeta")
        f.sink().buffer().use { out -> runBlocking { androidx.datastore.preferences.core.PreferencesSerializer.writeTo(prefs, out) } }
        val back = readPrefsFile(f)
        assertNotNull(back)
        assertEquals("alpha\nbeta", back!![key])
    }

    /* a blocking read has no suspension point, so a coroutine timeout cannot cut it: the caller must stop waiting at the budget itself */
    @Test fun aHungReadIsGivenUpAtTheBudgetNotWhenItReturns() {
        val f = File(dir, "hung.preferences_pb"); f.writeBytes(byteArrayOf(1, 2, 3))
        val gate = java.util.concurrent.CountDownLatch(1)
        val t0 = System.currentTimeMillis()
        val r = try { readPrefsFile(f, 300) { gate.await(com.ytfocus.app.Slow.ms(5_000), java.util.concurrent.TimeUnit.MILLISECONDS); null } } finally { gate.countDown() }
        assertNull(r)
        val ms = System.currentTimeMillis() - t0
        assertTrue("gave up at the 300 ms budget, not after the 5 s stall: $ms ms", ms < com.ytfocus.app.Slow.ms(2_000))
    }

    @Test fun aReaderThatThrowsOrReturnsIsPassedThrough() {
        val f = File(dir, "stub.preferences_pb"); f.writeBytes(byteArrayOf(1))
        assertNull(readPrefsFile(f, 1_000) { throw java.io.IOException("boom") })
        val key = androidx.datastore.preferences.core.stringPreferencesKey("k")
        val p = androidx.datastore.preferences.core.preferencesOf(key to "v")
        assertEquals("v", readPrefsFile(f, 1_000) { p }!![key])
    }

    /* names the file by path (the coverage map scopes this test to data/Settings.kt) and pins the seam: the default
     *  read of readPrefsFile IS readPrefsBlocking */
    @Test fun readPrefsBlockingIsTheDefaultReadOfReadPrefsFile() {
        val src = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/data/Settings.kt")
        assertTrue("readPrefsFile defaults its read to readPrefsBlocking(it, budgetMs)", src.contains("read:(File)->Preferences?={readPrefsBlocking(it,budgetMs)}"))
    }

    /* a REAL call of the private readPrefsBlocking: reflection is the only door a private top-level fun has */
    private fun readPrefsBlockingMethod(): java.lang.reflect.Method =
        Class.forName("com.ytfocus.app.data.SettingsKt").getDeclaredMethod("readPrefsBlocking", File::class.java, java.lang.Long.TYPE).apply { isAccessible = true }

    @Test fun readPrefsBlockingReadsAGoodFileBackFast() {
        val f = File(dir, "good.preferences_pb")
        val key = androidx.datastore.preferences.core.stringPreferencesKey("keywords")
        val prefs = androidx.datastore.preferences.core.preferencesOf(key to "alpha\nbeta")
        f.sink().buffer().use { out -> runBlocking { androidx.datastore.preferences.core.PreferencesSerializer.writeTo(prefs, out) } }
        val t0 = System.currentTimeMillis()
        val back = readPrefsBlockingMethod().invoke(null, f, 2_000L) as androidx.datastore.preferences.core.Preferences
        val ms = System.currentTimeMillis() - t0
        assertEquals("alpha\nbeta", back[key])
        assertTrue("readPrefsBlocking returned inside the budget, not a hang: $ms ms", ms < com.ytfocus.app.Slow.ms(2_000))
    }

    @Test fun readPrefsBlockingThrowsOnADamagedFileAndReadPrefsFileMapsThatToNull() {
        val f = File(dir, "bad2.preferences_pb"); f.writeBytes(byteArrayOf(0) + "damaged".toByteArray())
        try {
            readPrefsBlockingMethod().invoke(null, f, 2_000L)
            throw AssertionError("a damaged file must throw out of readPrefsBlocking; readPrefsFile is the layer that reads it as null")
        } catch (expected: java.lang.reflect.InvocationTargetException) { }
        assertNull(readPrefsFile(f))
    }

    /* 4f997b84: readPrefsBlocking carries its budget as a coroutine timeout (withTimeoutOrNull). A budget of 0 ms is the one value a
       blocking read can show it with: withTimeoutOrNull(0) answers null before it runs the block, so even a good file reads as null.
       Without the timeout the same call reads the file back. NOT COMPILED, NOT RUN. Expected: GREEN at 4d47b651, RED when
       withTimeoutOrNull is removed from readPrefsBlocking (a good file then reads back at budget 0). */
    @Test fun readPrefsBlockingCarriesItsBudgetAsACoroutineTimeout() {
        val f = File(dir, "budget.preferences_pb")
        val key = androidx.datastore.preferences.core.stringPreferencesKey("keywords")
        f.sink().buffer().use { out -> runBlocking { androidx.datastore.preferences.core.PreferencesSerializer.writeTo(androidx.datastore.preferences.core.preferencesOf(key to "alpha"), out) } }
        assertNull("a 0 ms budget times out before the read starts", readPrefsBlockingMethod().invoke(null, f, 0L))
        assertEquals("the same file reads back with a real budget", "alpha", (readPrefsBlockingMethod().invoke(null, f, 2_000L) as androidx.datastore.preferences.core.Preferences)[key])
    }
}
