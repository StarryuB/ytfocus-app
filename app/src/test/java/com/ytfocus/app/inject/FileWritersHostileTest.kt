package com.ytfocus.app.inject

import com.ytfocus.app.proxy.loadOrGenerateCa
import org.junit.Assert.*
import org.junit.Assume.assumeFalse
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * Hostile disk for the file writers outside DataStore: FilterStore (filters.json, .sig, .etag, .checked, .prev, .tmp) and the CA files.
 * SYNTHETIC: temp directories only. "Disk full" is simulated by making the write target unwritable (a directory where the temp
 * file should be, a file where the directory should be, a read-only directory); a real ENOSPC is NOT tested.
 * Expected values come from reading the code at 0f924ac, not from running it.
 */
class FileWritersHostileTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = java.nio.file.Files.createTempDirectory("ytf-fw").toFile()
    private val sels = FilterList.REQUIRED.joinToString(",") { "\"$it\":[\".a\"]" }
    private fun json(v: Int) = "{\"schema\":1,\"version\":$v,\"css\":\".x{display:none}\",\"selectors\":{$sels},\"presets\":[]}"
    private fun store(d: File) = FilterStore(d) { _, _ -> true }
    private val isRoot = com.ytfocus.app.Perms.isRoot()
    private fun readOnly(d: File, f: () -> Unit) {
        assertTrue(d.setWritable(false))
        try { f() } finally { d.setWritable(true) }
    }
    private fun snapshot(d: File): Map<String, String> =
        (d.listFiles() ?: emptyArray()).filter { it.isFile }.associate { it.name to it.readBytes().joinToString(",") }

    @Test fun goodSaveThenLoad_regression() {
        val d = tmp(); val s = store(d)
        s.save(json(2), "\"e1\"", null)
        assertEquals(2, s.loadList()?.version)
        s.save(json(3), "e2", null)
        assertEquals(3, s.loadList()?.version)
        assertEquals(2, FilterStore(d) { _, _ -> true }.let { FilterList.parse(File(d, "filters.json.prev").readText())?.version })
        assertFalse(File(d, "filters.json.tmp").exists())
    }

    /** temp target is a directory: writeText throws FileNotFoundException. The old list must stay, save must not throw. */
    @Test fun saveWithBlockedTempFileKeepsOldListAndDoesNotThrow() {
        val d = tmp(); val s = store(d)
        s.save(json(2), "e1", null)
        val before = snapshot(d)
        File(d, "filters.json.tmp").mkdirs()
        try { s.save(json(3), "e2", null) } catch (e: Throwable) { fail("save threw " + e) }
        assertEquals(2, s.loadList()?.version)
        assertEquals(before, snapshot(d))
    }

    /** the directory path is a regular file: mkdirs fails, every write throws. */
    @Test fun saveWhereTheDirectoryIsAFileDoesNotThrow() {
        val base = tmp(); val d = File(base, "filters"); d.writeText("not a dir")
        val s = store(d)
        try { s.save(json(2), "e", null) } catch (e: Throwable) { fail("save threw " + e) }
        assertNull(s.loadList()); assertNull(s.etag()); assertEquals(0L, s.lastChecked())
        s.markChecked(5L)
        assertEquals("not a dir", d.readText())
    }

    /** read-only directory (skipped as root). */
    @Test fun saveInReadOnlyDirectoryDoesNotThrowAndKeepsEveryByte() {
        assumeFalse(isRoot)
        val d = tmp(); val s = store(d)
        s.save(json(2), "e1", "c2ln")
        val before = snapshot(d)
        readOnly(d) {
            try { s.save(json(3), "e2", "c2ln") } catch (e: Throwable) { fail("save threw " + e) }
            s.markChecked(9L); s.clear()
            assertEquals(before, snapshot(d))
            assertEquals(2, FilterStore(d) { _, _ -> true }.loadList()?.version)
        }
        s.save(json(4), "e3", null)
        assertEquals(4, s.loadList()?.version)
    }

    /** a save that fails halfway must never leave a pair that loads as the NEW json with the OLD signature as valid. Here verify is strict. */
    @Test fun tornPairNeverLoadsAsNewUnderStrictVerify() {
        val d = tmp()
        val strict = FilterStore(d) { t, sg -> sg == "sig:" + t.hashCode() }
        strict.save(json(2), "e1", "sig:" + json(2).hashCode())
        File(d, "filters.sig.tmp").mkdirs()
        try { strict.save(json(3), "e2", "sig:" + json(3).hashCode()) } catch (e: Throwable) { fail("save threw " + e) }
        val l = strict.loadList()
        assertNotNull(l); assertTrue("loaded v" + l!!.version, l.version == 2 || l.version == 3)
    }

    /** the updater must not throw (it runs in a bare Thread: an escape kills the process) when the disk refuses the save. */
    @Test fun updaterSurvivesAFailingSave() {
        val d = tmp(); val s = store(d)
        s.save(json(2), "e1", null)
        File(d, "filters.json.tmp").mkdirs()
        val cur = s.loadList()!!
        val f = object : FilterFetcher { override fun get(url: String, etag: String?) = FilterFetcher.R.Ok(json(3), "e2") }
        var applied = 0
        try { FilterUpdater.update(cur, s, f, 1_000_000_000L, true, urls = listOf("u")) { applied++ } }
        catch (e: Throwable) { fail("update threw " + e) }
        assertEquals(2, s.loadList()?.version)
    }

    /** empty, blank, NUL, BOM-only files in every cache slot: nothing throws, nothing loads, a later save works. */
    @Test fun hostileCacheFilesReadAsAbsent() {
        val blobs = listOf(ByteArray(0), " \n\t ".toByteArray(), ByteArray(4096), byteArrayOf(0), byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()), "{}".toByteArray(), "{\"schema\":1".toByteArray())
        for ((i, b) in blobs.withIndex()) {
            val d = tmp(); val s = store(d)
            for (n in listOf("filters.json", "filters.sig", "filters.etag", "filters.checked", "filters.json.prev", "filters.sig.prev")) File(d, n).writeBytes(b)
            try {
                assertNull("blob $i", s.loadList())
                if (i < 5) assertNull("etag $i", s.etag())   /* "{}" and "{\"schema\":1" are printable ASCII: a valid ETag text by the store's rule */
                assertEquals("checked $i", 0L, s.lastChecked())
                assertEquals(0L, s.lastCheckedAt(5L))
            } catch (e: Throwable) { fail("blob $i threw $e") }
            s.save(json(2), "e", null)
            assertEquals("blob $i", 2, s.loadList()?.version)
            assertEquals("e", s.etag())
        }
    }

    /** a half-written temp file from a killed save sits next to a good cache: it is ignored and overwritten. */
    @Test fun leftoverTempFilesAreIgnored() {
        val d = tmp(); val s = store(d)
        s.save(json(2), "e", null)
        File(d, "filters.json.tmp").writeText(json(9).take(40))
        File(d, "filters.sig.tmp").writeBytes(ByteArray(10))
        assertEquals(2, s.loadList()?.version)
        s.save(json(3), "e", null)
        assertEquals(3, s.loadList()?.version)
        assertFalse(File(d, "filters.json.tmp").exists())
    }

    /** the directory vanishes under a running store. */
    @Test fun directoryDeletedUnderneath() {
        val d = tmp(); val s = store(d)
        s.save(json(2), "e", null)
        d.deleteRecursively()
        try { assertNull(s.loadList()); s.markChecked(1L); s.save(json(3), "e", null) } catch (e: Throwable) { fail("threw $e") }
        assertEquals(3, s.loadList()?.version)
    }

    // ---- CA files ----
    /** key.der / cert.der empty, NUL, blank, or one missing: a new CA is made (documented), nothing throws. */
    @Test fun caHostileFilesAreReplaced() {
        val blobs = listOf(ByteArray(0), ByteArray(2048), " \n".toByteArray(), byteArrayOf(0))
        for ((i, b) in blobs.withIndex()) {
            val d = tmp(); loadOrGenerateCa(d)
            File(d, "key.der").writeBytes(b); File(d, "cert.der").writeBytes(b)
            val m = try { loadOrGenerateCa(d) } catch (e: Throwable) { fail("blob $i threw $e"); return }
            assertTrue(m.cert.encoded.isNotEmpty())
            assertEquals(m.cert, loadOrGenerateCa(d).cert)
        }
        val d = tmp(); loadOrGenerateCa(d); File(d, "cert.der").delete()
        assertNotNull(loadOrGenerateCa(d))
    }

    /** leftover half-written key.tmp / cert.tmp from a killed generate: ignored, overwritten, none remain. */
    @Test fun caLeftoverTempFiles() {
        val d = tmp()
        File(d, "key.tmp").writeBytes(ByteArray(7)); File(d, "cert.tmp").writeBytes(ByteArray(3))
        loadOrGenerateCa(d)
        assertFalse(File(d, "key.tmp").exists()); assertFalse(File(d, "cert.tmp").exists())
    }

    /** an unwritable CA directory is reported as IOException (the documented contract CaFailPolicy relies on): pin, and the old CA must survive. */
    @Test fun caReadOnlyDirectoryThrowsIOExceptionAndKeepsOldFiles() {
        assumeFalse(isRoot)
        val d = tmp(); val m = loadOrGenerateCa(d)
        val before = snapshot(d)
        // a valid CA needs no write; expiry would. Make the key unparseable so a rewrite is needed.
        File(d, "key.der").writeBytes(byteArrayOf(1, 2, 3))
        val damaged = snapshot(d)
        readOnly(d) {
            try { loadOrGenerateCa(d); fail("unwritable dir: expected IOException") } catch (_: IOException) {}
            assertEquals(damaged, snapshot(d))
        }
        assertNotNull(m); assertNotNull(before)
    }

    /** the directory path is a file. */
    @Test fun caDirectoryIsAFileThrowsIOException() {
        val base = tmp(); val d = File(base, "ca"); d.writeText("x")
        try { loadOrGenerateCa(d); fail("expected IOException") } catch (_: IOException) {}
        assertEquals("x", d.readText())
    }
}
