package com.ytfocus.app.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import com.ytfocus.app.inject.Config
import com.ytfocus.app.inject.Topic
import java.util.Random
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

/**
 * lane/fuzz-store. The prefs file (DataStore) under concurrent writers, a killed process, empty / blank / NUL files, and a directory that cannot be
 * written or a file that cannot be read. Pure JVM, temp directory, SYNTHETIC. Written, NOT compiled, NOT run (gradle paused).
 * Expected values DERIVED BY READING Settings.kt and DataStore 1.1.x (single-process: one file per DataStore, writes go to "<name>.tmp" then rename).
 * Goal: no lost setting, no crash (an exception escaping Settings.* inside scope.launch in a screen kills the app), the old file kept.
 * RED by reading: (a) every mutator lets an IOException escape; (b) the three flows throw IOException when the file cannot be read.
 */
class SettingsStoreHostileTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private lateinit var dir: File
    private lateinit var file: File
    private val scopes = mutableListOf<CoroutineScope>()

    @Before fun up() { dir = Files.createTempDirectory("ytf-store").toFile(); file = File(dir, "ytfocus_prefs.preferences_pb") }
    @After fun down() { restore(); scopes.forEach { it.cancel() }; dir.deleteRecursively() }
    private fun restore() { dir.setWritable(true); dir.setExecutable(true); dir.setReadable(true); file.setReadable(true); file.setWritable(true) }

    /** Opens the file as a fresh process would; the previous "process" is stopped and joined first (one DataStore per file at a time). */
    private fun open(): DataStore<Preferences> {
        val old = scopes.toList(); scopes.clear()
        old.forEach { s -> runBlocking { s.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() } }
        return SettingsStore.open(file, CoroutineScope(SupervisorJob() + Dispatchers.IO).also { scopes += it })
    }
    private fun backups() = dir.listFiles().orEmpty().filter { it.name.startsWith("ytfocus_prefs.corrupt-") }

    // ---------------- concurrent writers (the screens and the VPN service share one DataStore)
    @Test fun manyWritersAtOnceLoseNothingAndTheFileSurvivesARestart() = runBlocking {
        var ds = open()
        val sizes = java.util.Collections.synchronizedList(ArrayList<Int>()); val readerErr = AtomicInteger()
        val reader = CoroutineScope(Dispatchers.IO).launch { try { SettingsStore.topicsFlow(ds).collect { sizes.add(it.size) } } catch (_: kotlinx.coroutines.CancellationException) { } catch (_: Throwable) { readerErr.incrementAndGet() } }
        val writers = 4; val each = 20
        ((0 until writers).map { w -> async(Dispatchers.IO) { for (i in 0 until each) SettingsStore.addTopic(ds, Topic("w$w-$i")) } } + listOf(
            async(Dispatchers.IO) { for (i in 0 until 40) SettingsStore.setKeywords(ds, "kw$i\nsecond$i") },
            async(Dispatchers.IO) { for (i in 0 until 40) SettingsStore.setToggle(ds, Config.TOGGLE_FIELDS.first(), i % 2 == 0) },
            async(Dispatchers.IO) { for (i in 0 until 40) SettingsStore.setToggle(ds, Config.TOGGLE_FIELDS.last(), i % 2 == 1) }
        )).awaitAll()
        reader.cancelAndJoin()
        val names = SettingsStore.topicsFlow(ds).first().map { it.name }
        assertEquals("every addTopic landed exactly once", writers * each, names.size); assertEquals(names.size, names.toSet().size)
        for (w in 0 until writers) assertEquals("order inside writer $w is kept", (0 until each).map { "w$w-$it" }, names.filter { it.startsWith("w$w-") })
        assertEquals("keywords are one complete write, not a mix", listOf("kw39", "second39"), SettingsStore.rawKeywordsFlow(ds).first())
        assertEquals("a reader never saw an exception", 0, readerErr.get())
        assertEquals("a reader never saw the list shrink", sizes.sorted(), sizes.toList())
        ds = open()   // restart
        assertEquals(names, SettingsStore.topicsFlow(ds).first().map { it.name })
        assertEquals(listOf("kw39", "second39"), SettingsStore.rawKeywordsFlow(ds).first())
        assertTrue("no corrupt backup from a clean run: ${backups()}", backups().isEmpty())
    }
    @Test fun twoThreadsRacingOneToggleEndWithOneOfTheTwoValues() = runBlocking {
        val ds = open(); val f = Config.TOGGLE_FIELDS.first()
        listOf(true, false).map { v -> async(Dispatchers.IO) { repeat(150) { SettingsStore.setToggle(ds, f, v) } } }.awaitAll()
        val seen = Config.valueOf(SettingsStore.configFlow(ds).first(), f)
        val again = Config.valueOf(SettingsStore.configFlow(open()).first(), f)
        assertEquals("what a restart reads is what was in memory", seen, again)
    }
    @Test fun aSecondDataStoreOnTheSameFileNeverDamagesTheFirstOnesData() = runBlocking {
        /* DataStore allows one instance per file per process and throws IllegalStateException on the second. Pin: the first one's data survives whatever the second does. */
        val ds1 = open(); SettingsStore.addTopic(ds1, Topic("keep")); SettingsStore.setKeywords(ds1, "k1")
        val scope2 = CoroutineScope(SupervisorJob() + Dispatchers.IO); scopes += scope2
        val ds2 = SettingsStore.open(file, scope2)
        try { SettingsStore.setKeywords(ds2, "intruder") } catch (_: Throwable) { }
        try { SettingsStore.topicsFlow(ds2).first() } catch (_: Throwable) { }
        scope2.cancel()
        assertEquals(listOf("keep"), SettingsStore.topicsFlow(ds1).first().map { it.name })
        val restarted = open()
        assertTrue("topic survives", SettingsStore.topicsFlow(restarted).first().any { it.name == "keep" })
    }

    // ---------------- a write cut short (leftover temp file) and a real killed process
    @Test fun aLeftoverHalfWrittenTempFileNeverReplacesTheGoodFileAndIsOverwrittenByTheNextWrite() = runBlocking {
        var ds = open(); SettingsStore.addTopic(ds, Topic("good")); SettingsStore.setKeywords(ds, "alpha")
        scopes.forEach { it.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() }
        val good = file.readBytes(); val tmp = File(dir, file.name + ".tmp")
        for (junk in listOf(good.copyOf(good.size / 2), ByteArray(4096), "not a protobuf".toByteArray(), ByteArray(0))) {
            tmp.writeBytes(junk)
            ds = open()
            assertEquals(listOf("good"), SettingsStore.topicsFlow(ds).first().map { it.name }); assertEquals(listOf("alpha"), SettingsStore.rawKeywordsFlow(ds).first())
            SettingsStore.setKeywords(ds, "beta"); assertEquals(listOf("beta"), SettingsStore.rawKeywordsFlow(open()).first())
            SettingsStore.setKeywords(open(), "alpha")
        }
        assertTrue("a leftover tmp file is not a corrupt main file: ${backups()}", backups().isEmpty())
    }
    @Test(timeout = 180_000) fun killingTheWritingProcessNeverLeavesATornFile() = runBlocking {
        val cp = System.getProperty("java.class.path").orEmpty()
        assertTrue("the kill test must run, never skip: the child JVM needs the real test classpath (Gradle worker hid it?): ${cp.take(80)}", cp.contains("datastore", true) && cp.contains("classes"))
        val java = File(System.getProperty("java.home"), "bin/java").path
        val rnd = Random(7)
        var expectedTopics = 0
        for (round in 0 until 6) {
            val p = ProcessBuilder(java, "-Xmx256m", "-cp", cp, "com.ytfocus.app.data.StoreKillChild", file.path).redirectErrorStream(true).start()
            val out = p.inputStream.bufferedReader()
            val ready = run { val t0 = System.currentTimeMillis(); var l: String? = null; while (System.currentTimeMillis() - t0 < com.ytfocus.app.Slow.ms(60_000)) { l = out.readLine() ?: break; if (l == "ready") break }; l }
            assertEquals("child ready in round $round", "ready", ready)
            expectedTopics++
            val killAfterMs = rnd.nextInt(250).toLong()
            println("StoreKill seed=7 round=$round killAfterMs=$killAfterMs")   // a failure names its delay
            Thread.sleep(killAfterMs)   // the child is now writing about 25 KB per write in a loop
            p.destroyForcibly().waitFor()
            val ds = open()
            val topics = SettingsStore.topicsFlow(ds).first()
            assertEquals("round $round (killAfterMs=$killAfterMs): the topic added before 'ready' is there", expectedTopics, topics.size)
            val kw = SettingsStore.rawKeywordsFlow(ds).first()
            assertTrue("round $round: keywords are one complete write", kw.isNotEmpty() && Regex("v(\\d+)").matchEntire(kw.first())?.let { m -> kw.drop(1).all { it.startsWith("line${m.groupValues[1]}-") } } == true)
            assertTrue("round $round: no corrupt backup (a torn file): ${backups()}", backups().isEmpty())
        }
    }

    // ---------------- empty, blank and NUL files
    @Test fun emptyBlankAndNulFilesGiveDefaultsAndStillAcceptWrites() = runBlocking {
        val cases = mapOf("0 bytes" to ByteArray(0), "spaces" to "     ".toByteArray(), "newlines" to "\n\n\r\n".toByteArray(), "tab and space" to " \t ".toByteArray(),
            "NUL x4096" to ByteArray(4096), "single NUL" to byteArrayOf(0), "BOM only" to byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), "json braces" to "{}".toByteArray())
        for ((name, bytes) in cases) {
            file.delete(); File(dir, "ytfocus_prefs.bak").delete(); backups().forEach { it.delete() }; file.writeBytes(bytes)
            var ds = open()
            assertEquals("$name: no keywords", emptyList<String>(), SettingsStore.rawKeywordsFlow(ds).first())
            assertEquals("$name: no topics", emptyList<Topic>(), SettingsStore.topicsFlow(ds).first())
            SettingsStore.configFlow(ds).first()
            val kept = backups()
            if (bytes.isEmpty()) assertTrue("$name needs no backup", kept.isEmpty())
            else assertTrue("$name: either parsed as an empty file or kept byte for byte", kept.isEmpty() || kept.all { it.readBytes().contentEquals(bytes) })
            SettingsStore.setKeywords(ds, "after $name"); SettingsStore.addTopic(ds, Topic("t"))
            ds = open()
            assertEquals(listOf("after $name"), SettingsStore.rawKeywordsFlow(ds).first()); assertEquals(1, SettingsStore.topicsFlow(ds).first().size)
        }
    }
    @Test fun aFileThatIsADirectoryOrAHugeSparseFileDoesNotCrashTheFlows() = runBlocking {
        file.mkdir()
        val ds = open()
        val r = runCatching { SettingsStore.configFlow(ds).first() }
        /* exactly one of two outcomes is fine: it returns a config, or it fails with an IOException. Anything else (another exception) fails the test. */
        assertTrue("reading a directory: returned ${r.getOrNull()} or threw ${r.exceptionOrNull()}", r.isSuccess || r.exceptionOrNull() is java.io.IOException)
        assertTrue("the user's folder is not deleted by a read", file.isDirectory)
        file.deleteRecursively()
        java.io.RandomAccessFile(file, "rw").use { it.setLength(64L * 1024 * 1024) }
        val ds2 = open()
        SettingsStore.configFlow(ds2).first(); assertTrue(SettingsStore.topicsFlow(ds2).first().isEmpty())
    }

    // ---------------- write permission lost (RED by reading) and read permission lost (RED by reading)
    private fun readOnlyDirIsEnforced(): Boolean { dir.setWritable(false); return com.ytfocus.app.Perms.createBlocked(dir) }
    @Test fun aReadOnlyDirectoryKeepsTheOldSettingsAndNeverThrowsFromAMutator() = runBlocking {
        var ds = open(); SettingsStore.addTopic(ds, Topic("old")); assertTrue("a write that lands says so", SettingsStore.setKeywords(ds, "old kw")); SettingsStore.setToggle(ds, Config.TOGGLE_FIELDS.first(), true)
        val before = file.readBytes()
        assumeTrue("directory permissions are not enforced here (running as root?)", readOnlyDirIsEnforced())
        val thrown = ArrayList<String>()
        suspend fun attempt(n: String, f: suspend () -> Unit) { try { f() } catch (e: Throwable) { thrown.add("$n: ${e.javaClass.simpleName}") } }
        attempt("setKeywords") { assertFalse("a refused write must say it did not land", SettingsStore.setKeywords(ds, "new kw")) }
        attempt("addTopic") { SettingsStore.addTopic(ds, Topic("new")) }
        attempt("addPreset") { SettingsStore.addPreset(ds, "p", com.ytfocus.app.inject.Preset("id", false, listOf("k"))) }
        attempt("updateTopic") { SettingsStore.updateTopic(ds, 0) { it.copy(name = "renamed") } }
        attempt("removeTopic") { SettingsStore.removeTopic(ds, 0) }
        attempt("removeTopicIfEmpty") { SettingsStore.removeTopicIfEmpty(ds, 0, "x") }
        attempt("setToggle") { SettingsStore.setToggle(ds, Config.TOGGLE_FIELDS.first(), false) }
        restore()
        assertTrue("mutators threw (an uncaught exception in scope.launch kills the app): $thrown", thrown.isEmpty())
        assertArrayEquals("the file on disk is byte for byte what it was", before, file.readBytes())
        assertTrue("no stray temp or backup files: ${dir.list()?.toList()}", dir.list().orEmpty().all { it == file.name })
        ds = open()
        assertEquals(listOf("old"), SettingsStore.topicsFlow(ds).first().map { it.name }); assertEquals(listOf("old kw"), SettingsStore.rawKeywordsFlow(ds).first())
        SettingsStore.setKeywords(ds, "later"); assertEquals("writes work again once the directory is writable", listOf("later"), SettingsStore.rawKeywordsFlow(open()).first())
    }
    @Test fun aFailedWriteDoesNotChangeWhatTheRunningAppReads() = runBlocking {
        val ds = open(); SettingsStore.setKeywords(ds, "old kw"); SettingsStore.rawKeywordsFlow(ds).first()
        assumeTrue("directory permissions are not enforced here", readOnlyDirIsEnforced())
        try { SettingsStore.setKeywords(ds, "new kw") } catch (_: Throwable) { }
        restore()
        assertEquals("memory and disk agree after a failed write", listOf("old kw"), SettingsStore.rawKeywordsFlow(ds).first())
    }
    @Test fun aDirectoryDeletedUnderneathTheRunningStoreDoesNotThrowFromAMutator(): Unit = runBlocking<Unit> {
        val ds = open(); SettingsStore.setKeywords(ds, "x")
        dir.deleteRecursively()
        try { SettingsStore.setKeywords(ds, "y"); SettingsStore.addTopic(ds, Topic("t")) } catch (e: Throwable) { fail("mutator threw ${e.javaClass.name}: ${e.message}") }
    }
    @Test fun anUnreadableFileGivesDefaultsFromTheFlowsAndIsNeverOverwritten() = runBlocking {
        var ds = open(); SettingsStore.addTopic(ds, Topic("old")); SettingsStore.setKeywords(ds, "old kw")
        scopes.forEach { it.coroutineContext[kotlinx.coroutines.Job]!!.cancelAndJoin() }
        val before = file.readBytes()
        file.setReadable(false); assumeTrue("file permissions are not enforced here (running as root?)", !file.canRead() && !(try { file.readBytes(); true } catch (_: Exception) { false }))
        ds = open()
        val thrown = ArrayList<String>()
        try { SettingsStore.configFlow(ds).first() } catch (e: Throwable) { thrown.add("configFlow ${e.javaClass.simpleName}") }
        try { SettingsStore.rawKeywordsFlow(ds).first() } catch (e: Throwable) { thrown.add("rawKeywordsFlow ${e.javaClass.simpleName}") }
        try { SettingsStore.topicsFlow(ds).first() } catch (e: Throwable) { thrown.add("topicsFlow ${e.javaClass.simpleName}") }
        try { SettingsStore.setKeywords(ds, "overwrite attempt") } catch (e: Throwable) { thrown.add("setKeywords ${e.javaClass.simpleName}") }
        restore()
        assertTrue("flows or mutators threw on an unreadable file (YtVpnService does runBlocking { configFlow.first() }): $thrown", thrown.isEmpty())
        assertArrayEquals("an unreadable file is not replaced by defaults", before, file.readBytes())
        assertEquals(listOf("old"), SettingsStore.topicsFlow(open()).first().map { it.name })
    }
}
