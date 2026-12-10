package com.ytfocus.app.vpn

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.OutputStream
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * A SYN to port 853 (DNS-over-TLS): refused with RST in automatic Private DNS mode (Android falls back to plain DNS),
 * accepted (SYN+ACK) in strict mode, where DoT is the phone's only DNS.
 */
class TcpBridgeDotTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flagsQ = LinkedBlockingQueue<Int>()
    private val wire = object : OutputStream() {
        override fun write(b: Int) = throw UnsupportedOperationException()
        override fun write(b: ByteArray, off: Int, len: Int) {
            val ihl = (b[off].toInt() and 0xF) * 4
            flagsQ.add(b[off + ihl + 13].toInt() and 0xFF)
        }
    }
    private val bridge = TcpBridge({ }, wire, 1)
    @After fun down() { bridge.shutdown() }

    private fun syn(dPort: Int): ByteArray {
        val p = ByteArray(40)
        p[0] = 0x45; p[2] = 0; p[3] = 40; p[8] = 64; p[9] = 6
        byteArrayOf(10, 0, 0, 2).copyInto(p, 12)
        byteArrayOf(127, 0, 0, 1).copyInto(p, 16)
        val cPort = 40000
        p[20] = (cPort shr 8).toByte(); p[21] = cPort.toByte(); p[22] = (dPort shr 8).toByte(); p[23] = dPort.toByte()
        p[27] = 0x10 // seq = 4096
        p[32] = 0x50.toByte(); p[33] = 0x02; p[34] = 0xFF.toByte(); p[35] = 0xFF.toByte()
        return p
    }

    @Test fun automaticModeResetsPort853() {
        bridge.strictPrivateDns = { false }
        val p = syn(853); bridge.handle(p, p.size, 20)
        val f = flagsQ.poll(2, TimeUnit.SECONDS)
        assertNotNull(f)
        assertTrue("RST expected, flags=$f", f!! and 0x04 != 0)
    }

    @Test fun strictModeAcceptsPort853() {
        bridge.strictPrivateDns = { true }
        val p = syn(853); bridge.handle(p, p.size, 20)
        val f = flagsQ.poll(2, TimeUnit.SECONDS)
        assertNotNull(f)
        assertEquals("SYN+ACK expected, flags=$f", 0x12, f!! and 0x17)
    }

    @Test fun otherPortsAreUnaffectedByTheMode() {
        bridge.strictPrivateDns = { false }
        val p = syn(443); bridge.handle(p, p.size, 20)
        val f = flagsQ.poll(2, TimeUnit.SECONDS)
        assertEquals(0x12, f!! and 0x17)
    }
}
