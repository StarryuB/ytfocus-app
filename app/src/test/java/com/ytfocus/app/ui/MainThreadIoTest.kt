package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/home-io. The wizard and the certificate page ran isCaInstalled (loads the CA, scans every system CA) and Certs(...).caCert (first run:
 * RSA-2048 key generation) inside remember on the main thread, on every resume. Both must run on Dispatchers.IO; the wizard shows an empty frame
 * (no wrong step) until the first scan is back. RED: direct calls in remember. NOT RUN (no gradle by instruction).
 */
class MainThreadIoTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(n: String) = listOf("src/main/java/com/ytfocus/app/ui/$n", "app/src/main/java/com/ytfocus/app/ui/$n").map(::File).first { it.exists() }.readText()

    @Test fun setupCertScanIsOffMain() {
        val s = src("SetupScreen.kt")
        assertFalse(s.contains("remember(tick) { isCaInstalled(ctx) }"))
        /* the scan moved into SetupReads.read, which the screen runs on IO */
        assertTrue(s.contains("withContext(Dispatchers.IO) { SetupReads.read(ctx) }"))
        assertTrue(s.contains("fun read(ctx: Context): Snap = Snap(notifOk(ctx), isCaInstalled(ctx), batteryOk(ctx),"))
    }
    @Test fun setupWaitsForTheFirstScanInsteadOfGuessingAStep() {
        val s = src("SetupScreen.kt")
        /* nothing is drawn until the first read is back: snap starts as the last result (null on a cold start) and the screen returns on null */
        assertTrue(s.contains("var snap by remember { mutableStateOf(SetupReads.last) }"))
        assertTrue(s.contains("val first = snap ?: return"))
    }
    @Test fun caFileNameIsLoadedOffMainOnBothScreens() {
        for (f in listOf("SetupScreen.kt", "CertScreen.kt")) {
            val s = src(f)
            assertFalse("$f: CA load inside remember", Regex("""remember \{ CaInstall\.fileNameOrGeneric""").containsMatchIn(s))
            assertTrue("$f", s.contains("withContext(kotlinx.coroutines.Dispatchers.IO) { CaInstall.fileNameOrGeneric"))
        }
    }
}
