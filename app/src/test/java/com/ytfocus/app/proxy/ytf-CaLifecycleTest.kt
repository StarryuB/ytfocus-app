package com.ytfocus.app.proxy

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CaLifecycleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = java.nio.file.Files.createTempDirectory("ytf-calife").toFile()
    private fun installed(store: List<ByteArray>, ca: ByteArray) =
        CaInstall.scanStore(ca, store.indices.map { "user:$it" }) { store[it.removePrefix("user:").toInt()] }.matched

    /** GREEN pin: three restarts give the same CA, and the "installed" copy keeps matching */
    @Test fun threeRestartsKeepTheSameInstalledCa() {
        val d = tmp()
        val first = loadOrGenerateCa(d).cert.encoded
        val store = listOf(first)
        repeat(3) {
            val again = loadOrGenerateCa(d).cert.encoded
            assertArrayEquals(first, again)
            assertTrue(installed(store, again))
            assertEquals(CaNote.NONE, caNote(installed(store, again), 300, false))
        }
    }

    /** cert deleted, key kept: a new CA is made, the replacement is recorded, Home says the CA is missing (needs install again) */
    @Test fun lostCertIsReplacedRecordedAndHomeAsksToReinstall() {
        val d = tmp()
        val old = loadOrGenerateCa(d).cert.encoded
        val store = listOf(old)
        File(d, "cert.der").delete()
        val before = SwallowLog.count()
        val fresh = loadOrGenerateCa(d).cert.encoded
        assertFalse(old.contentEquals(fresh))
        assertEquals("the replacement must be recorded", before + 1, SwallowLog.count())
        assertEquals(CaNote.MISSING, caNote(installed(store, fresh), 300, false))
        /* and from then on it is stable again */
        assertArrayEquals(fresh, loadOrGenerateCa(d).cert.encoded)
    }

    /** a first run (no files at all) is not a loss and records nothing */
    @Test fun firstRunRecordsNothing() {
        val before = SwallowLog.count()
        loadOrGenerateCa(tmp())
        assertEquals(before, SwallowLog.count())
    }

    @Test fun unreadableExpiryIsUnknownNotHidden() {
        assertEquals(CA_DAYS_UNKNOWN, caDaysLeftOr { throw IllegalStateException("x") })
        assertEquals(42, caDaysLeftOr { 42 })
    }

    @Test fun unknownExpiryOnAnInstalledCaShowsUnknown() {
        assertEquals(CaNote.UNKNOWN, caNote(true, CA_DAYS_UNKNOWN, false))
    }

    @Test fun unknownExpiryNeverHidesMissingOrPaused() {
        assertEquals(CaNote.MISSING, caNote(false, CA_DAYS_UNKNOWN, false))
        assertEquals(CaNote.PAUSED, caNote(true, CA_DAYS_UNKNOWN, true))
        assertEquals(CaNote.NONE, caNote(null, CA_DAYS_UNKNOWN, false))
    }
}
