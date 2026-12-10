package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.io.IOException

/**
 * CertScreen/SetupScreen read the CA file name while composing. If the CA cannot be created (disk refuses the write) Certs(ctx) throws
 * IOException and, outside a click handler, that escapes composition = crash. caFileNameOrGeneric is the pure part of the fix.
 * Synthetic; expected values derived from reading CaInstall.fileName. RED at the parent commit: the function does not exist (compile error).
 */
class CaFileNameFailTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = java.nio.file.Files.createTempDirectory("ytf-cafn").toFile()

    @Test fun goodCaGivesTheHashedName() {
        val m = loadOrGenerateCa(tmp())
        assertEquals(CaInstall.fileName(m.cert), CaInstall.fileNameOrGeneric { m.cert })
    }

    @Test fun ioFailureGivesAGenericNameAndIsRecorded() {
        val before = SwallowLog.count()
        val n = try { CaInstall.fileNameOrGeneric { throw IOException("CA key could not be written") } } catch (e: Throwable) { fail("threw $e"); return }
        assertTrue(n.endsWith(".pem") && n.startsWith("YTFocus-CA"))
        assertEquals(before + 1, SwallowLog.count())
    }

    @Test fun anyOrdinaryExceptionIsAbsorbed() {
        for (e in listOf<Exception>(IOException(), IllegalStateException(), SecurityException(), RuntimeException("x"), java.security.GeneralSecurityException()))
            try { CaInstall.fileNameOrGeneric { throw e } } catch (t: Throwable) { fail("threw $t for $e") }
    }

    @Test fun outOfMemoryIsNotHidden() {
        try { CaInstall.fileNameOrGeneric { throw OutOfMemoryError() }; fail("OOM swallowed") } catch (_: OutOfMemoryError) {}
    }

    /** the real chain with a real unwritable CA dir: loadOrGenerateCa throws IOException, the name helper turns it into the generic name. */
    @Test fun realUnwritableDirectoryEndToEnd() {
        val base = tmp(); val d = File(base, "ca"); d.writeText("a file where the directory should be")
        val n = CaInstall.fileNameOrGeneric { loadOrGenerateCa(d).cert }
        assertTrue(n.endsWith(".pem"))
    }
}
