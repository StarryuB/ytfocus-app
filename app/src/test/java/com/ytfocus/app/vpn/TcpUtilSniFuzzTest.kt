package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

/**
 * lane/fuzz-net. ClientHello parser fuzz. SYNTHETIC hellos built here, no real capture. Written, NOT yet run (gradle paused).
 * RED by reading TcpUtil.parseSni: (1) the name length is read without checking it against the extension length, (2) the
 * name type is not checked, (3) the name is not validated, yet it goes straight into "CONNECT $sni:$port" in proxyConnect.
 */
class TcpUtilSniFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun b(vararg x: Int) = ByteArray(x.size) { x[it].toByte() }
    private fun u16(v: Int) = b(v shr 8, v and 0xFF)
    private fun ext(type: Int, data: ByteArray) = u16(type) + u16(data.size) + data
    private fun sniExt(name: ByteArray, nameType: Int = 0) = ext(0, u16(name.size + 3) + b(nameType) + u16(name.size) + name)
    private fun sniExt(name: String) = sniExt(name.toByteArray(Charsets.ISO_8859_1))
    private fun hello(vararg exts: ByteArray): ByteArray {
        val e = exts.fold(ByteArray(0)) { a, x -> a + x }
        val body = u16(0x0303) + ByteArray(32) + b(0) + u16(2) + u16(0x1301) + b(1, 0) + u16(e.size) + e
        return b(1, (body.size shr 16) and 0xFF, (body.size shr 8) and 0xFF, body.size and 0xFF) + body
    }

    @Test fun validNames() {
        assertEquals("m.youtube.com", TcpUtil.parseSni(hello(sniExt("m.youtube.com"))))
        assertEquals("_dmarc.example.org", TcpUtil.parseSni(hello(sniExt("_dmarc.example.org"))))
        assertEquals("xn--bcher-kva.example", TcpUtil.parseSni(hello(sniExt("xn--bcher-kva.example"))))
    }
    @Test fun zeroLengthSniExtensionDoesNotReadTheNextExtension() {
        val alpn = u16(0x0010) + u16(256) + b(4, 'e'.code, 'v'.code, 'i'.code, 'l'.code) + ByteArray(251)
        val h = hello(u16(0) + u16(0), alpn)   // server_name with an empty body, then ALPN
        assertNull("name taken from the bytes of another extension", TcpUtil.parseSni(h))
    }
    @Test fun nameLongerThanItsExtensionIsRejected() {
        val bad = ext(0, u16(6) + b(0) + u16(10) + "abc".toByteArray())          // claims 10 bytes, carries 3
        val next = ext(0x000a, "defghijklmnop".toByteArray())
        assertNull(TcpUtil.parseSni(hello(bad, next)))
    }
    @Test fun nameTypeOtherThanHostNameIsRejected() {
        assertNull(TcpUtil.parseSni(hello(sniExt("a.example.com".toByteArray(), nameType = 1))))
    }
    @Test fun emptyNameIsRejected() { assertNull(TcpUtil.parseSni(hello(sniExt(ByteArray(0))))) }
    @Test fun controlCharactersSpacesAndColonsAreRejected() {
        for (n in listOf("a.com\r\nX-YTF-Auth: x", "a.com HTTP/1.1", "a.com:8443", "a b.com", "a.com\u0000", "a/b.com", "a.com\u00e9", "[::1]", "-", " ")) {
            val r = TcpUtil.parseSni(hello(sniExt(n)))
            assertNull("sni " + n.replace("\r", "\\r").replace("\n", "\\n") + " must not reach the CONNECT line", r)
        }
    }
    @Test fun nameOver253IsRejected() {
        assertNull(TcpUtil.parseSni(hello(sniExt("a".repeat(63) + "." + "b".repeat(63) + "." + "c".repeat(63) + "." + "d".repeat(63) + ".com"))))
        assertNotNull(TcpUtil.parseSni(hello(sniExt("a".repeat(63) + ".com"))))
    }

    private val SAFE = Regex("^[A-Za-z0-9._-]{1,253}$")
    @Test fun everyTruncationIsHandled() {
        val h = hello(sniExt("m.youtube.com"), ext(0xfe0d, ByteArray(20)), ext(0x0010, b(0, 3, 2, 'h'.code, '2'.code)))
        assertEquals("the full hello yields its name", "m.youtube.com", TcpUtil.parseSni(h))
        for (n in 0..h.size) { val t = h.copyOf(n); val r = TcpUtil.parseSni(t); TcpUtil.hasEch(t)
            assertTrue("cut at $n: a truncated hello gives no name or the same name, never another: $r", r == null || r == "m.youtube.com") }
    }
    @Test fun randomMutationsNeverThrowAndNeverYieldAnUnsafeName() {
        val base = hello(sniExt("m.youtube.com"), ext(0xfe0d, ByteArray(20)), ext(0x0010, b(0, 3, 2, 'h'.code, '2'.code)))
        val rnd = Random(20261207)
        repeat(20000) {
            val m = base.copyOf()
            repeat(1 + rnd.nextInt(6)) { m[rnd.nextInt(m.size)] = rnd.nextInt(256).toByte() }
            val r = TcpUtil.parseSni(m)
            if (r != null) assertTrue("unsafe sni '" + r.map { it.code }.joinToString(",") + "'", SAFE.matches(r))
            TcpUtil.hasEch(m)
        }
    }
    @Test fun randomBytesAndRecordsNeverThrow() {
        val rnd = Random(7)
        repeat(5000) {
            val x = ByteArray(rnd.nextInt(200)).also { rnd.nextBytes(it) }
            if (x.isNotEmpty() && rnd.nextBoolean()) x[0] = 0x16
            TcpUtil.assembleHandshake(x); TcpUtil.parseSni(x); TcpUtil.hasEch(x)
        }
    }
    @Test fun zeroLengthRecordsTerminate() {
        val rec = b(0x16, 3, 1, 0, 0)
        val x = ByteArray(5 * 4000) { rec[it % 5] }
        assertNull(TcpUtil.assembleHandshake(x))
    }
    @Test fun hugeHandshakeLengthIsNotAssembled() {
        val x = b(0x16, 3, 1, 0, 8, 1, 0xFF, 0xFF, 0xFF, 0, 0, 0, 0)
        assertNull(TcpUtil.assembleHandshake(x))
    }
}
