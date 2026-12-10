package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.OutputStream

/** Downloads/YTFocus-CA-*.pem export, the failure cases. Written, NOT run (no gradle on the rig). */
class CaExportWriteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val data = "-----BEGIN CERTIFICATE-----\nAAAA\n-----END CERTIFICATE-----\n".toByteArray()

    @Test fun goodWriteKeepsTheEntryAndSaysTrue() {
        val bos = ByteArrayOutputStream(); val deleted = mutableListOf<String>()
        assertTrue(writeExport({ "u1" }, { bos }, { deleted += it }, data))
        assertArrayEquals(data, bos.toByteArray()); assertTrue(deleted.isEmpty())
    }

    @Test fun noEntryMeansFalseAndNothingToDelete() {
        val deleted = mutableListOf<String>()
        assertFalse(writeExport<String>({ null }, { ByteArrayOutputStream() }, { deleted += it }, data))
        assertTrue(deleted.isEmpty())
    }

    @Test fun insertThrowingMeansFalse() {
        assertFalse(writeExport<String>({ throw SecurityException("denied") }, { ByteArrayOutputStream() }, { }, data))
    }

    @Test fun noStreamRemovesTheEmptyEntry() {
        val deleted = mutableListOf<String>()
        assertFalse(writeExport({ "u1" }, { null }, { deleted += it }, data))
        assertEquals("an empty YTFocus-CA-*.pem was left in Downloads", listOf("u1"), deleted)
    }

    @Test fun writeFailureRemovesTheCutEntry() {
        val deleted = mutableListOf<String>()
        val bad = object : OutputStream() { override fun write(b: Int) { throw IOException("disk full") } }
        assertFalse(writeExport({ "u1" }, { bad }, { deleted += it }, data))
        assertEquals("a cut YTFocus-CA-*.pem was left in Downloads", listOf("u1"), deleted)
    }

    @Test fun failingDeleteDoesNotThrow() {
        assertFalse(writeExport({ "u1" }, { null }, { throw SecurityException("not ours") }, data))
    }
}
