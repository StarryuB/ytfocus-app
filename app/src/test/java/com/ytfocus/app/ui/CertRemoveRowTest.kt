package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class CertRemoveRowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = File("src/main/$p").readText().replace(Regex("\\s+"), "")
    @Test fun certScreenShowsHowToRemoveTheCa() {
        assertTrue(src("java/com/ytfocus/app/ui/CertScreen.kt").contains("R.string.cert_remove"))
    }
    @Test fun removeTextExistsInBothLanguagesAndNamesTheCa() {
        for (v in listOf("values", "values-vi")) {
            val s = src("res/$v/strings.xml")
            assertTrue(v, s.contains("name=\"cert_remove\""))
            assertTrue(v, s.contains("YTFocusCA"))
        }
    }
}
