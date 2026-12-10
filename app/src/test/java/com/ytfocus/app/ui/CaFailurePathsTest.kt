package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* lane/ca-failure-paths. Where the CA install can fail, the user must be told on the screen (not only by a Toast, which is gone in 3.5 s and not read by TalkBack as part of the page), and keep a way forward.
   Found by reading SetupScreen.openCertInstall / onCert and CertScreen:
   (1) Setup step 2: the CA could not be made or the installer could not open -> certFallback was set silently, no line said so (CertScreen has cert_install_failed).
   (2) export to Downloads failed -> only a Toast, then Settings opens with the file missing and the steps still say "pick <file> in Downloads".
   Existing strings only. Source pins (the Compose run is n/v). NOT RUN. */
class CaFailurePathsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(n: String) = listOf("src/main/java/com/ytfocus/app/ui/$n", "app/src/main/java/com/ytfocus/app/ui/$n").map { File(it) }.first { it.exists() }.readText().replace(Regex("\\s+"), "")

    @Test fun setupSaysSoWhenTheCertificateInstallFailed() {
        val s = flat("SetupScreen.kt")
        assertTrue("onCert's catch must set certFailed", s.contains("certFallback=true;certFailed=true"))
        assertTrue("step 2 draws the failure", s.contains("if(certFailed)Label(stringResource(R.string.cert_install_failed)"))
        assertTrue("and it is announced", Regex("R\\.string\\.cert_install_failed\\),size=[^;]{0,220}liveRegion").containsMatchIn(s))
    }

    @Test fun anExportFailureIsALineOnTheScreenNotOnlyAToast() {
        for (f in listOf("SetupScreen.kt", "CertScreen.kt")) {
            val s = flat(f)
            assertFalse("$f: a Toast alone is gone before the user reaches Settings", s.contains("Toast.makeText(ctx,R.string.cert_export_failed"))
            assertTrue("$f draws the export failure", s.contains("if(exportFailed)Label(stringResource(R.string.cert_export_failed)"))
            assertTrue("$f announces it", Regex("R\\.string\\.cert_export_failed\\),size=[^;]{0,220}liveRegion").containsMatchIn(s))
            assertTrue("$f still checks the export result", s.contains("if(!prep.exported)"))
        }
    }

    @Test fun aNewAttemptClearsBothLines() {
        assertTrue(flat("SetupScreen.kt").contains("certFailed=false;exportFailed=false"))
        assertTrue(flat("CertScreen.kt").contains("exportFailed=false"))
    }
}
