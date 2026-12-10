package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** lane/ca-main-thread. The install button ran Certs(ctx) (first run: RSA-2048 keygen, file write; a held lock) and the Downloads export (MediaStore query, delete, insert, write)
 *  on the main thread, in CertScreen and in SetupScreen. Both now go through prepareCaInstall, which runs on Dispatchers.IO. Source-text test like MainThreadIoTest. NOT RUN. */
class CaInstallOffMainTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(n: String) = listOf("src/main/java/com/ytfocus/app/ui/$n", "app/src/main/java/com/ytfocus/app/ui/$n").map(::File).first { it.exists() }.readText()

    @Test fun clickHandlersDoNotLoadTheCaOrExportOnMain() {
        for (f in listOf("CertScreen.kt", "SetupScreen.kt")) {
            val s = src(f)
            assertFalse("$f: export on the click thread", s.contains("exportCaToDownloads("))
            assertFalse("$f: Certs(ctx) on the click thread", s.contains("val cert = Certs(ctx.applicationContext).caCert"))
            assertTrue("$f: prepareCaInstall", s.contains("prepareCaInstall("))
        }
    }

    @Test fun prepareCaInstallRunsOnIo() {
        val s = src("CaInstallPrep.kt")
        assertTrue(s.contains("suspend fun prepareCaInstall("))
        assertTrue(s.contains("withContext(kotlinx.coroutines.Dispatchers.IO)"))
        val body = s.substring(s.indexOf("withContext(kotlinx.coroutines.Dispatchers.IO)"))
        assertTrue(body.contains("Certs(") && body.contains("exportCaToDownloads("))
    }

    @Test fun cancellationIsNotTurnedIntoAnInstallFailure() {
        for (f in listOf("CertScreen.kt", "SetupScreen.kt"))
            assertTrue("$f", src(f).contains("CancellationException"))
    }
}
