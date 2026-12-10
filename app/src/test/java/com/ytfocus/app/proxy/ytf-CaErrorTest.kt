package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test

class CaErrorTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = java.nio.file.Files.createTempDirectory("ytf-caerr").toFile()
    private fun seeded(): java.io.File { val d = tmp(); loadOrGenerateCa(d); return d }

    /* a provider class that fails to load (NoClassDefFoundError, ExceptionInInitializerError) is an Error, not an Exception: the stored CA is unusable, so replace it and record it */
    @Test fun noClassDefFoundIsReplacedAndRecorded() {
        val d = seeded(); val old = java.io.File(d, "cert.der").readBytes(); val before = SwallowLog.count()
        val m = loadOrGenerateCa(d) { _, _ -> throw NoClassDefFoundError("x") }
        assertNotNull(m); assertFalse(old.contentEquals(m.cert.encoded)); assertEquals(before + 1, SwallowLog.count())
    }
    @Test fun initializerErrorIsReplacedAndRecorded() {
        val d = seeded(); val before = SwallowLog.count()
        assertNotNull(loadOrGenerateCa(d) { _, _ -> throw ExceptionInInitializerError("x") })
        assertEquals(before + 1, SwallowLog.count())
    }
    @Test fun linkageErrorIsReplaced() {
        val d = seeded()
        assertNotNull(loadOrGenerateCa(d) { _, _ -> throw UnsatisfiedLinkError("x") })
    }
    /* out of memory says nothing about the stored CA: never delete it for that */
    @Test fun outOfMemoryIsRethrownAndTheFilesStay() {
        val d = seeded(); val cert = java.io.File(d, "cert.der").readBytes()
        try { loadOrGenerateCa(d) { _, _ -> throw OutOfMemoryError("x") }; fail("must rethrow") } catch (_: OutOfMemoryError) {}
        assertArrayEquals(cert, java.io.File(d, "cert.der").readBytes())
    }
    @Test fun aGoodPairStillLoadsTheSame() {
        val d = tmp(); val a = loadOrGenerateCa(d).cert.encoded
        assertArrayEquals(a, loadOrGenerateCa(d).cert.encoded)
    }
}
