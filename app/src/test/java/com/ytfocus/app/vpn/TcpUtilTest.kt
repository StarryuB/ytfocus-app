package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream

class TcpUtilTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun hello(sni: String?, padExt: Boolean = false): ByteArray {
        val ext = ByteArrayOutputStream()
        if (padExt) { ext.write(byteArrayOf(0x00, 0x15, 0x00, 0x04, 0, 0, 0, 0)) } // padding ext first
        if (sni != null) {
            val n = sni.toByteArray(Charsets.US_ASCII)
            val list = byteArrayOf(0x00, (n.size shr 8).toByte(), n.size.toByte()) + n
            val body = byteArrayOf((list.size shr 8).toByte(), list.size.toByte()) + list
            ext.write(byteArrayOf(0x00, 0x00, (body.size shr 8).toByte(), body.size.toByte()))
            ext.write(body)
        }
        val e = ext.toByteArray()
        val ch = ByteArrayOutputStream()
        ch.write(byteArrayOf(0x03, 0x03)); ch.write(ByteArray(32))
        ch.write(0)                                   // session id len
        ch.write(byteArrayOf(0x00, 0x02, 0x13, 0x01)) // 1 cipher suite
        ch.write(byteArrayOf(0x01, 0x00))             // compression
        ch.write(byteArrayOf((e.size shr 8).toByte(), e.size.toByte())); ch.write(e)
        val c = ch.toByteArray()
        return byteArrayOf(0x01, 0, (c.size shr 8).toByte(), c.size.toByte()) + c
    }
    private fun record(payload: ByteArray) =
        byteArrayOf(0x16, 0x03, 0x01, (payload.size shr 8).toByte(), payload.size.toByte()) + payload

    @Test fun sniParsed() {
        assertEquals("m.youtube.com", TcpUtil.parseSni(hello("m.youtube.com")))
        assertEquals("m.youtube.com", TcpUtil.parseSni(hello("m.youtube.com", padExt = true)))
    }
    @Test fun noSniIsNull() = assertNull(TcpUtil.parseSni(hello(null)))
    @Test fun garbageIsNull() {
        assertNull(TcpUtil.parseSni(ByteArray(60) { 0x01 }))
        assertNull(TcpUtil.parseSni(ByteArray(3)))
    }
    @Test fun truncatedNameIsNullNotCrash() {
        val h = hello("m.youtube.com")
        assertNull(TcpUtil.parseSni(h.copyOf(h.size - 4)))
    }
    @Test fun singleRecordAssembles() {
        val h = hello("a.example.com")
        assertArrayEquals(h, TcpUtil.assembleHandshake(record(h)))
    }
    @Test fun multiRecordAssembles() {
        val h = hello("a.example.com")
        val cut = 20
        val two = record(h.copyOfRange(0, cut)) + record(h.copyOfRange(cut, h.size))
        assertArrayEquals(h, TcpUtil.assembleHandshake(two))
    }
    @Test fun incompleteReturnsNull() {
        val h = hello("a.example.com")
        assertNull(TcpUtil.assembleHandshake(record(h).copyOf(30)))
        assertNull(TcpUtil.assembleHandshake(record(h.copyOfRange(0, 20))))
    }
    @Test fun nonHandshakeRecordIsNull() =
        assertNull(TcpUtil.assembleHandshake(byteArrayOf(0x17, 0x03, 0x03, 0, 1, 0)))

    @Test fun checksumRfc1071Example() {
        val d = byteArrayOf(0x00, 0x01, 0xf2.toByte(), 0x03, 0xf4.toByte(), 0xf5.toByte(), 0xf6.toByte(), 0xf7.toByte())
        assertEquals(0x220d, TcpUtil.csum(d, 0, d.size, 0))
    }
    @Test fun checksumOddLength() {
        val d = byteArrayOf(0x01, 0x02, 0x03)
        // 0x0102 + 0x0300 = 0x0402 -> ~ = 0xfbfd
        assertEquals(0xfbfd, TcpUtil.csum(d, 0, 3, 0))
    }
    @Test fun seqWrap() {
        assertTrue(TcpUtil.seqGt(5, 0xFFFFFFFFL))
        assertFalse(TcpUtil.seqGt(0xFFFFFFFFL, 5))
        assertFalse(TcpUtil.seqGt(7, 7))
    }
}
