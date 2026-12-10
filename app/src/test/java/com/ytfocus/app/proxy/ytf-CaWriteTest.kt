package com.ytfocus.app.proxy

import java.io.File
import java.io.IOException
import org.junit.Assert.*
import org.junit.Test

class CaWriteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun tmp() = java.nio.file.Files.createTempDirectory("ytf-cawrite").toFile()

    /** cert.der is a non-empty directory, so the rename of cert.tmp onto it fails. */
    @Test fun aFailedCertRenameIsAnErrorNotAHalfWrittenCa() {
        val d = tmp()
        File(d, "cert.der").apply { mkdirs() }.let { File(it, "x").writeText("x") }
        try { loadOrGenerateCa(d); fail("the CA files could not be written, this must throw so CaFailPolicy can retry") }
        catch (_: IOException) {}
    }

    /** a normal write leaves both files and no temp files behind */
    @Test fun aGoodWriteLeavesBothFilesAndNoTemp() {
        val d = tmp()
        loadOrGenerateCa(d)
        assertTrue(File(d, "key.der").isFile && File(d, "cert.der").isFile)
        assertFalse(File(d, "key.tmp").exists()); assertFalse(File(d, "cert.tmp").exists())
    }

    /** damaged key bytes: a new CA is made (documented) and the swallow is logged through the safe logger */
    @Test fun aDamagedCaIsReplacedAndTheReasonIsRecorded() {
        val d = tmp()
        loadOrGenerateCa(d)
        File(d, "key.der").writeBytes(byteArrayOf(1, 2, 3))
        val before = SwallowLog.count()
        loadOrGenerateCa(d)
        assertEquals(before + 1, SwallowLog.count())
    }
}
