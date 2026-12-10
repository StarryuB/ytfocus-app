package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

/** Pins the contract the screens' remember relies on: one call to fileNameOrGeneric loads the CA exactly once, on success and on failure (no internal retry). Synthetic. The remember itself (Compose) is NOT testable on the JVM. */
class CaFileNameOnceTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun loadsOnceOnFailure() { var n = 0; CaInstall.fileNameOrGeneric { n++; throw IOException("x") }; assertEquals(1, n) }
    @Test fun loadsOnceOnSuccess() { var n = 0; val m = loadOrGenerateCa(java.nio.file.Files.createTempDirectory("ytf-once").toFile()); CaInstall.fileNameOrGeneric { n++; m.cert }; assertEquals(1, n) }
}
