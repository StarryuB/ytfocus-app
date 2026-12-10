package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.util.Random

class PacketGuardTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(proto: Int, payload: ByteArray, ihl: Int = 20, flagsFrag: Int = 0x4000, totalOverride: Int? = null): ByteArray {
        val total = totalOverride ?: (ihl + payload.size)
        val p = ByteArray(ihl + payload.size)
        p[0] = (0x40 or (ihl / 4)).toByte()
        p[2] = (total shr 8).toByte(); p[3] = total.toByte()
        p[6] = (flagsFrag shr 8).toByte(); p[7] = flagsFrag.toByte()
        p[8] = 64; p[9] = proto.toByte()
        System.arraycopy(payload, 0, p, ihl, payload.size)
        return p
    }
    private fun udp(len: Int?, data: Int): ByteArray {
        val b = ByteArray(8 + data)
        val l = len ?: (8 + data)
        b[4] = (l shr 8).toByte(); b[5] = l.toByte()
        return b
    }

    @Test fun normalUdpParses() {
        val p = ip(17, udp(null, 20)); val i = PacketGuard.parse(p, p.size)!!
        assertEquals(20, i.ihl); assertEquals(17, i.proto); assertEquals(48, i.total)
    }
    @Test fun badVersionIhlAndLengthsAreDropped() {
        val p = ip(17, udp(null, 4))
        assertNull(PacketGuard.parse(p, 19))                              // short
        val v6 = p.copyOf(); v6[0] = 0x60; assertNull(PacketGuard.parse(v6, v6.size))
        val ihl4 = p.copyOf(); ihl4[0] = 0x44; assertNull(PacketGuard.parse(ihl4, ihl4.size)) // ihl 16
        val ihlBig = p.copyOf(); ihlBig[0] = 0x4F; assertNull(PacketGuard.parse(ihlBig, 40))  // ihl 60 > n
        assertNull(PacketGuard.parse(ip(17, udp(null, 4), totalOverride = 5), 32))           // total < ihl
        assertNull(PacketGuard.parse(ip(17, udp(null, 4), totalOverride = 9000), 32))        // total > n
    }
    @Test fun fragmentsAreDropped() {
        assertNull(PacketGuard.parse(ip(17, udp(null, 4), flagsFrag = 0x2000), 32)) // MF
        assertNull(PacketGuard.parse(ip(17, udp(null, 4), flagsFrag = 0x00B9), 32)) // offset
        assertNotNull(PacketGuard.parse(ip(17, udp(null, 4), flagsFrag = 0x4000), 32)) // DF only is fine
    }
    @Test fun trailingBytesBeyondTotalAreIgnored() {
        val p = ip(17, udp(null, 4) + ByteArray(10), totalOverride = 32)
        assertEquals(32, PacketGuard.parse(p, p.size)!!.total)
    }
    @Test fun udpPayloadBounds() {
        val ok = ip(17, udp(null, 0)); val i = PacketGuard.parse(ok, ok.size)!!
        assertEquals(28 to 0, PacketGuard.udpPayload(ok, i))                          // len=8 -> empty payload
        val p = ip(17, udp(null, 30)); val i2 = PacketGuard.parse(p, p.size)!!
        assertEquals(28 to 30, PacketGuard.udpPayload(p, i2))
        val short = ip(17, udp(7, 4)); assertNull(PacketGuard.udpPayload(short, PacketGuard.parse(short, short.size)!!))   // udp len < 8
        val long = ip(17, udp(500, 4)); assertNull(PacketGuard.udpPayload(long, PacketGuard.parse(long, long.size)!!))     // udp len > packet
        val zero = ip(17, udp(0, 4)); assertNull(PacketGuard.udpPayload(zero, PacketGuard.parse(zero, zero.size)!!))
        val tiny = ip(17, ByteArray(5)); assertNull(PacketGuard.udpPayload(tiny, PacketGuard.parse(tiny, tiny.size)!!))     // no full udp header
    }
    @Test fun udpLenSmallerThanPacketTrimsPayload() {
        val p = ip(17, udp(12, 20)); assertEquals(28 to 4, PacketGuard.udpPayload(p, PacketGuard.parse(p, p.size)!!))
    }
    @Test fun tcpHeaderOffsetBounds() {
        val seg = ByteArray(20); seg[12] = 0x50
        assertTrue(PacketGuard.tcpOk(seg, 0, 20, 20))
        seg[12] = 0x40; assertFalse(PacketGuard.tcpOk(seg, 0, 20, 20))   // data offset 16 < 20
        seg[12] = 0xF0.toByte(); assertFalse(PacketGuard.tcpOk(seg, 0, 20, 20)) // 60 > segment
        assertFalse(PacketGuard.tcpOk(ByteArray(19), 0, 19, 19))
    }
    @Test fun flowAdmission() {
        assertTrue(PacketGuard.admitFlow(0, 512)); assertTrue(PacketGuard.admitFlow(511, 512))
        assertFalse(PacketGuard.admitFlow(512, 512)); assertFalse(PacketGuard.admitFlow(5000, 512))
        assertTrue(PacketGuard.admitFlow(255, 256)); assertFalse(PacketGuard.admitFlow(256, 256))
    }
    @Test fun randomBytesNeverThrow() {
        val r = Random(42)
        repeat(20_000) {
            val n = r.nextInt(200); val b = ByteArray(n); r.nextBytes(b)
            if (n > 0 && r.nextBoolean()) b[0] = (0x40 or r.nextInt(16)).toByte()
            val i = PacketGuard.parse(b, n)
            if (i != null) {
                assertTrue(i.ihl in 20..i.total && i.total <= n)
                PacketGuard.udpPayload(b, i)?.let { (off, len) -> assertTrue(off >= 0 && len >= 0 && off + len <= i.total) }
            }
        }
    }
    @Test fun mutatedValidPacketsNeverThrow() {
        val r = Random(7); val base = ip(6, ByteArray(40).also { it[12] = 0x50 })
        repeat(20_000) {
            val b = base.copyOf(); repeat(1 + r.nextInt(4)) { b[r.nextInt(b.size)] = r.nextInt(256).toByte() }
            val n = if (r.nextInt(4) == 0) r.nextInt(b.size + 1) else b.size
            val i = PacketGuard.parse(b, n)
            if (i != null) assertTrue(i.total <= n && i.ihl <= i.total)
        }
    }
    @Test fun ipv6ExtensionHeaderPacketIsDropped() {
        val v6 = ByteArray(60); v6[0] = 0x60; v6[6] = 0 // hop-by-hop ext header
        assertNull(PacketGuard.parse(v6, v6.size))
    }
}
