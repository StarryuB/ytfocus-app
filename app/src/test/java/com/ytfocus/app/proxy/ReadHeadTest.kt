package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.net.SocketTimeoutException

class ReadHeadTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun normalHead() {
        val h = "GET / HTTP/1.1\r\nHost: a\r\n\r\nBODY"
        assertEquals("GET / HTTP/1.1\r\nHost: a\r\n\r\n", String(readRequestHead(ByteArrayInputStream(h.toByteArray()))!!))
    }

    @Test fun emptyStreamIsNull() {
        assertNull(readRequestHead(ByteArrayInputStream(ByteArray(0))))
    }

    @Test fun dribbledHeadHitsTotalDeadline() {
        var t = 0L
        val slow = object : java.io.InputStream() { override fun read(): Int { t += 5_000; return 'a'.code } }
        try { readRequestHead(slow, 15_000, { t }); fail("must time out") } catch (e: SocketTimeoutException) { }
    }
}
