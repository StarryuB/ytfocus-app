package com.ytfocus.app.proxy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Written, NOT run (gradle paused). Pairs with tools/CaFileFlow.java (same file flow, real java.io.File). */
class CaStorageFailTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = File.createTempFile("ytfstore", "").let { it.delete(); it.mkdirs(); it }

    @Test fun aFailedReplacementStillCountsAsReplacementOnTheNextStart() {
        val d = tmp()
        File(d, "key.der").writeBytes(byteArrayOf(9)); File(d, "cert.der").writeBytes(byteArrayOf(9))
        File(d, "cert.tmp").mkdirs()   /* writing cert.tmp fails */
        assertTrue(runCatching { loadOrGenerateCaReport(d) }.isFailure)
        File(d, "cert.tmp").delete()
        assertTrue("the wizard must reopen: the installed CA no longer matches", loadOrGenerateCaReport(d).replacedExisting)
    }

    @Test fun failedWriteLeavesNoTempKeyBehind() {
        val d = tmp()
        File(d, "cert.tmp").mkdirs()
        assertTrue(runCatching { generateCa(d, File(d, "key.der"), File(d, "cert.der")) }.isFailure)
        assertFalse(File(d, "key.tmp").exists())
    }
}
