package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* What TcpBridge.worker does with a first flight it cannot read an SNI from: sni == null => FlowRoute.DIRECT (the bytes go to the original
   IP untouched, no CONNECT to the MITM proxy, nothing dropped). Pure-function pin of the decision (parseSni + FlowRoute.of); the socket
   plumbing in worker() is NOT run here. SYNTHETIC hellos. RED/GREEN status: expected green on the code as written, NOT run. */
class NoSniRouteTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun ext(t: Int, d: ByteArray) = u16(t) + u16(d.size) + d
    private fun hello(exts: ByteArray?, tail: ByteArray = ByteArray(0)): ByteArray {
        val e = if (exts == null) ByteArray(0) else u16(exts.size) + exts
        val body = byteArrayOf(3, 3) + ByteArray(32) + byteArrayOf(0) + u16(2) + u16(0x1301) + byteArrayOf(1, 0) + e
        return byteArrayOf(1, (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()) + body + tail
    }
    private fun sni(n: String) = ext(0, u16(n.length + 3) + byteArrayOf(0) + u16(n.length) + n.toByteArray())
    private fun record(h: ByteArray) = byteArrayOf(0x16, 3, 1) + u16(h.size) + h
    private fun route(stream: ByteArray): FlowRoute {
        val hs = TcpUtil.assembleHandshake(stream)
        val s = if (hs != null) TcpUtil.parseSni(hs) else null
        return FlowRoute.of(s, mitm = true)
    }

    @Test fun helloWithoutSniGoesDirect() {
        assertEquals(FlowRoute.DIRECT, route(record(hello(null))))                                  // no extensions at all (TLS 1.2 style)
        assertEquals(FlowRoute.DIRECT, route(record(hello(ext(0x0010, u16(0))))))                  // extensions, none is server_name
        assertEquals(FlowRoute.DIRECT, route(record(hello(ext(0x002b, byteArrayOf(2, 3, 4))))))
    }
    @Test fun helloWithBadOrDamagedSniGoesDirect() {
        for (n in listOf("a..b", "-", ".", "a.com..", "-a.com", "x".repeat(64) + ".com", "a b.com")) assertEquals(n, FlowRoute.DIRECT, route(record(hello(sni(n)))))
        val h = record(hello(sni("m.youtube.com")))
        assertEquals("truncated", FlowRoute.DIRECT, route(h.copyOf(h.size - 3)))
        val broken = hello(sni("m.youtube.com") + u16(0xfe0d) + u16(900) + ByteArray(4))
        assertEquals("extension runs past the message", FlowRoute.DIRECT, route(record(broken)))
    }
    @Test fun nonTlsOrIncompleteFirstFlightGoesDirect() {
        assertNull(TcpUtil.assembleHandshake("GET / HTTP/1.1\r\n\r\n".toByteArray()))
        assertEquals(FlowRoute.DIRECT, route("GET / HTTP/1.1\r\n\r\n".toByteArray()))
        assertEquals(FlowRoute.DIRECT, route(ByteArray(0)))
        assertEquals(FlowRoute.DIRECT, route(byteArrayOf(0x16, 3, 1, 0x40, 0)))                       // record header claims 16 KB, nothing follows
    }
    @Test fun validSniStillTakesTheProxyRouteWhenDecrypted() {
        assertEquals(FlowRoute.PROXY, route(record(hello(sni("m.youtube.com")))))
        assertEquals(FlowRoute.DIRECT, FlowRoute.of("m.youtube.com", mitm = false))
    }
}
