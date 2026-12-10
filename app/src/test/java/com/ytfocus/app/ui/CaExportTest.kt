package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class CaExportTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = File("src/main/$p").readText().replace(Regex("\\s+"), "")
    @Test fun exportReportsWhetherTheFileWasWritten() {
        assertTrue(src("java/com/ytfocus/app/ui/CaExport.kt").contains("exportCaToDownloads(ctx:Context,cert:X509Certificate):Boolean"))
    }
    @Test fun bothInstallEntriesTellTheUserWhenTheExportFailed() {
        for (f in listOf("SetupScreen", "CertScreen")) {
            val s = src("java/com/ytfocus/app/ui/$f.kt")
            assertTrue("$f ignores export result", s.contains("if(!prep.exported)"))
            assertTrue("$f no message", s.contains("R.string.cert_export_failed"))
        }
    }
    @Test fun exportFailedTextExistsInBothLanguages() {
        for (v in listOf("values", "values-vi"))
            assertTrue(v, src("res/$v/strings.xml").contains("name=\"cert_export_failed\""))
    }
}
