package com.ytfocus.app.inject

import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/* The bundled filters/filters.json is copied byte for byte to ytfocus-filters and signed there (RELEASING section 2).
   The signature covers the exact bytes and the app verifies on strictly decoded UTF-8, so these properties of the real file are pinned. */
class BundledFilterFileTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val bytes: ByteArray by lazy { File("../filters/filters.json").readBytes() }

    @Test fun noBomNoCrValidUtf8OneFinalNewline() {
        assertFalse("BOM", bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte())
        assertFalse("CR: line endings must be LF", bytes.any { it == '\r'.code.toByte() })
        Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes))
        assertEquals('\n'.code.toByte(), bytes.last())
        assertTrue("exactly one final LF", bytes[bytes.size - 2] != '\n'.code.toByte())
    }

    @Test fun parsesAndIsNotAKillSwitch() {
        val l = FilterList.parse(String(bytes, Charsets.UTF_8))
        assertNotNull("the app would reject the bundled list", l)
        assertFalse("bundled list must not carry disabled=true", l!!.disabled)
    }
}
