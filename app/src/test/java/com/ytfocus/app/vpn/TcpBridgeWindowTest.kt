package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.OutputStream
import java.net.InetAddress
import java.net.ServerSocket

/**
 * lane/fuzz-net. A client that ignores the advertised window. SYNTHETIC packets, local loopback only. Written, NOT yet run.
 * RED by reading TcpBridge.handle: in-order data is queued in Flow.toUp whatever the window we advertised (advWindow = 65535 - queued),
 * so one flow whose upstream is stuck (here: a proxy that never answers the CONNECT) can hold unbounded memory.
 */
class TcpBridgeWindowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun put16(b: ByteArray, o: Int, v: Int) { b[o] = (v shr 8).toByte(); b[o + 1] = v.toByte() }
    private fun put32(b: ByteArray, o: Int, v: Long) { put16(b, o, (v shr 16).toInt() and 0xFFFF); put16(b, o + 2, (v and 0xFFFF).toInt()) }
    private fun pkt(cPort: Int, sPort: Int, seq: Long, ack: Long, flags: Int, data: ByteArray): ByteArray {
        val p = ByteArray(40 + data.size)
        p[0] = 0x45; put16(p, 2, p.size); p[8] = 64; p[9] = 6
        p[12] = 10; p[15] = 2; p[16] = 127; p[19] = 1                  // 10.0.0.2 -> 127.0.0.1
        put16(p, 20, cPort); put16(p, 22, sPort); put32(p, 24, seq); put32(p, 28, ack)
        p[32] = 0x50; p[33] = flags.toByte(); put16(p, 34, 65535)
        System.arraycopy(data, 0, p, 40, data.size); return p
    }
    private fun clientHello(name: String): ByteArray {
        val nm = name.toByteArray()
        val sni = byteArrayOf(0, 0, 0, (nm.size + 5).toByte(), 0, (nm.size + 3).toByte(), 0, 0, nm.size.toByte()) + nm
        val ext = byteArrayOf(0, sni.size.toByte()) + sni
        val body = byteArrayOf(3, 3) + ByteArray(32) + byteArrayOf(0, 0, 2, 0x13, 0x01, 1, 0) + ext
        val hs = byteArrayOf(1, 0, (body.size shr 8).toByte(), body.size.toByte()) + body
        return byteArrayOf(0x16, 3, 1, (hs.size shr 8).toByte(), hs.size.toByte()) + hs
    }
    private val sink = object : OutputStream() { override fun write(b: Int) {}; override fun write(b: ByteArray, o: Int, l: Int) {} }

    @Test fun queuedBytesStayWithinTheAdvertisedWindow() {
        val stuck = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1"))
        val accepted = Thread { try { stuck.accept(); Thread.sleep(30_000) } catch (_: Exception) {} }.apply { isDaemon = true; start() }
        val bridge = TcpBridge({ }, sink, stuck.localPort)
        val log = java.util.concurrent.CopyOnWriteArrayList<String>()
        bridge.testLog = { log.add(it) }
        try {
            val cp = 40000; var seq = 1000L
            bridge.handle(pkt(cp, 443, seq, 0, 0x02, ByteArray(0)).also { }, 40, 20)
            seq++
            val hello = clientHello("m.youtube.com")
            bridge.handle(pkt(cp, 443, seq, 1, 0x18, hello), 40 + hello.size, 20); seq += hello.size
            /* wait for the observable event instead of sleeping 800 ms: the worker logs "tcp flow <port> first=<n>B
               sni=..." once it holds the hello and is about to wait for the proxy reply. On a loaded box 800 ms may
               not be enough, and then the flood below would be measured against a flow that has not started. */
            assertTrue("the worker took the hello and resolved its SNI (no 'first=' line within the bound)",
                com.ytfocus.app.Eventually.waitUntil(com.ytfocus.app.Slow.ms(5_000)) { log.any { it.startsWith("tcp flow ") && it.contains("first=") } })
            val chunk = ByteArray(1400) { 7 }
            repeat(200) {   // 280 000 bytes, window ignored
                bridge.handle(pkt(cp, 443, seq, 1, 0x18, chunk), 40 + chunk.size, 20); seq += chunk.size
            }
            assertTrue("peak queued " + bridge.peakQueued.get() + " B for one flow with a 65535 B window", bridge.peakQueued.get() <= 65535)
        } finally { bridge.shutdown(); stuck.close(); accepted.interrupt() }
    }
}
