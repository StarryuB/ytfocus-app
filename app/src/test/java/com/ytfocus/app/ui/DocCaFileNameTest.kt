package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/** The certificate file is YTFocus-CA-<hash>.pem (CaInstall.fileName); both READMEs say so. YTFocus-CA.pem is only the fallback when the CA cannot be read. */
class DocCaFileNameTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p")).first { it.isFile }.readText()

    @Test fun bothReadmesNameTheHashedFile() {
        for (p in listOf("docs/GUIDE.md", "docs/GUIDE.vi.md")) {
            val t = file(p)
            assertTrue("$p: YTFocus-CA-<hash>.pem", t.contains("`YTFocus-CA-<hash>.pem`"))
            assertTrue("$p still names the fallback file as the normal one", !t.contains("`YTFocus-CA.pem`"))
        }
    }
}
