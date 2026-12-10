package com.ytfocus.app.vpn

import java.io.File
import java.util.Random
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * coverage-map gaps in YtVpnService: filterDns, dnsQuery(One) receive loop, dnsQueryOneTcp read loop,
 * and ipChecksum (PacketBuild, counted with the service's entries). Replica + mutant + source pins.
 * SYNTHETIC, pure JVM. Written from reading the code, NOT COMPILED, NOT RUN (gradle paused).
 */
class YtVpnCoverageGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText()
    private val pkt = File("src/main/java/com/ytfocus/app/vpn/PacketBuild.kt").readText()

    /* ---- ipChecksum ---- */

    /** RFC 1071 reference, written independently of PacketBuild. */
    private fun refChecksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L; var i = 0
        while (i + 1 < len) { sum += ((b[off + i].toInt() and 0xFF) shl 8) or (b[off + i + 1].toInt() and 0xFF); i += 2 }
        if (i < len) sum += (b[off + i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return sum.inv().toInt() and 0xFFFF
    }

    @Test fun checksumKnownVectors() {
        assertEquals(0xFFFF, refChecksum(ByteArray(0), 0, 0))
        assertEquals(0xFEFF, refChecksum(byteArrayOf(0x01), 0, 1))
        assertEquals(0, refChecksum(byteArrayOf(0xFF.toByte(), 0xFF.toByte()), 0, 2))
    }

    @Test fun checksumPropertyHoldsForSeededBuffersAtAnyOffset() {
        val r = Random(20261208)
        for (round in 0 until 200) {
            val off = r.nextInt(4)
            val len = r.nextInt(40) + 1   /* odd and even */
            val b = ByteArray(off + len + 2) { r.nextInt(256).toByte() }
            for (i in 0 until len) b[off + i] = 0
            val c = refChecksum(b, off, len)
            /* place the checksum INSIDE the covered range at an even position and recompute: the whole must sum to 0 */
            val pos = off + 2 * r.nextInt(len / 2 + 1)
            if (pos + 1 < off + len) {
                b[pos] = (c shr 8).toByte(); b[pos + 1] = (c and 0xFF).toByte()
                assertEquals("round $round len $len", 0, refChecksum(b, off, len))
            }
        }
    }

    @Test fun checksumMutantsAreCaught() {
        val data = byteArrayOf(0xFF.toByte(), 0xFF.toByte(), 0xFF.toByte())   /* odd, forces carries */
        val noFold: (ByteArray) -> Int = { b ->
            var s = 0L; var i = 0
            while (i + 1 < b.size) { s += ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF); i += 2 }
            if (i < b.size) s += (b[i].toInt() and 0xFF) shl 8
            s.inv().toInt() and 0xFFFF
        }
        val signed: (ByteArray) -> Int = { b ->
            var s = 0L; var i = 0
            while (i + 1 < b.size) { s += (b[i].toInt() shl 8) or b[i + 1].toInt(); i += 2 }
            while (s shr 16 != 0L) s = (s and 0xFFFF) + (s shr 16)
            s.inv().toInt() and 0xFFFF
        }
        assertNotEquals(refChecksum(data, 0, data.size), noFold(data))
        assertNotEquals(refChecksum(data, 0, data.size), signed(data))
    }

    @Test fun checksumSourcePins() {
        assertTrue(pkt.contains("while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)"))
        assertTrue(pkt.contains("return sum.inv().toInt() and 0xFFFF"))
    }

    /* ---- filterDns: NODATA first, then NXDOMAIN ---- */

    private fun filterDnsModel(nodata: () -> ByteArray?, nxdomain: () -> ByteArray?): ByteArray? = nodata() ?: nxdomain()

    @Test fun nodataWinsAndNxdomainIsNotConsulted() {
        var nxCalled = false
        val nd = byteArrayOf(1); val nx = byteArrayOf(2)
        val out = filterDnsModel({ nd }, { nxCalled = true; nx })
        assertArrayEquals(nd, out)
        assertTrue("short-circuit: a NODATA answer ends the decision", !nxCalled)
    }

    @Test fun nxdomainOnlyWhenNodataPasses() {
        assertArrayEquals(byteArrayOf(2), filterDnsModel({ null }, { byteArrayOf(2) }))
        assertNull(filterDnsModel({ null }, { null }))
    }

    @Test fun swappedOrderMutantDiffers() {
        /* a query that is BOTH an HTTPS/SVCB blank and a private-DNS name: the order decides the answer */
        val swapped: (() -> ByteArray?, () -> ByteArray?) -> ByteArray? = { nd, nx -> nx() ?: nd() }
        assertNotEquals(filterDnsModel({ byteArrayOf(1) }, { byteArrayOf(2) })!!.toList(), swapped({ byteArrayOf(1) }, { byteArrayOf(2) })!!.toList())
    }

    @Test fun filterDnsSourcePin() {
        assertTrue(svc.contains("DnsUtil.nodataFor(query) ?: DnsUtil.nxdomainFor(query)"))
    }

    /* ---- dnsQueryOne: only a matching transaction ID is accepted ---- */

    private class UdpScript(vararg val arrivals: Pair<Int, ByteArray>)   /* (arrivalMs, packet) */

    private fun udpLoop(script: UdpScript, queryId: Int, deadlineMs: Int, acceptAny: Boolean = false): ByteArray? {
        var now = 0
        for ((at, p) in script.arrivals) {
            now = maxOf(now, at)
            if (now >= deadlineMs) return null   /* soTimeout expired before this packet */
            val id = ((p[0].toInt() and 0xFF) shl 8) or (p[1].toInt() and 0xFF)
            if (acceptAny || id == queryId) return p
            /* wrong ID: ignored, the loop keeps waiting inside the same deadline */
        }
        return null
    }

    private fun dns(id: Int, payload: Byte = 7) = byteArrayOf((id shr 8).toByte(), id.toByte(), payload)

    @Test fun aLateReplyWithAStaleIdIsIgnoredAndTheRealAnswerWins() {
        val out = udpLoop(UdpScript(10 to dns(0x1111), 20 to dns(0x2222)), queryId = 0x2222, deadlineMs = 100)
        assertArrayEquals(dns(0x2222), out)
    }

    @Test fun onlyStaleRepliesMeansTimeout() {
        assertNull(udpLoop(UdpScript(10 to dns(0x1111)), queryId = 0x2222, deadlineMs = 100))
    }

    @Test fun aReplyPastTheDeadlineIsNotTaken() {
        assertNull(udpLoop(UdpScript(150 to dns(0x2222)), queryId = 0x2222, deadlineMs = 100))
    }

    @Test fun acceptAnyIdMutantIsCaught() {
        val script = UdpScript(10 to dns(0x1111), 20 to dns(0x2222))
        assertNotEquals(udpLoop(script, 0x2222, 100)!!.toList(), udpLoop(script, 0x2222, 100, acceptAny = true)!!.toList())
    }

    @Test fun udpLoopSourcePins() {
        assertTrue(svc.contains("if (DnsUtil.isReplyTo(query, buf, resp.length)) out = buf.copyOf(resp.length)"))
        assertTrue(svc.contains("socket.soTimeout = left"))
    }

    /* ---- dnsQueryOneTcp: length-prefixed reads inside one deadline ---- */

    private class TcpScript(chunks: List<Pair<Int, ByteArray>>) {   /* (arrivalMs, bytes); empty byteArray = EOF */
        val chunks = chunks.toMutableList()
    }

    private fun tcpLoop(script: TcpScript, queryId: Int, deadlineMs: Int, checkLen: Boolean = true, checkId: Boolean = true): ByteArray? {
        var now = 0; var ci = 0
        fun left(): Int { val l = deadlineMs - now; return l }
        fun readN(n: Int): ByteArray? {
            val b = ByteArray(n); var got = 0
            while (got < n) {
                if (ci >= script.chunks.size) return null
                val (at, chunk) = script.chunks[ci]
                now = maxOf(now, at)   /* the clock moves to the arrival first: a byte that lands past the deadline is a timeout */
                if (left() <= 0) return null
                if (chunk.isEmpty()) { ci++; return null }   /* EOF */
                val take = minOf(chunk.size, n - got)
                System.arraycopy(chunk, 0, b, got, take)
                got += take
                if (take == chunk.size) ci++ else script.chunks[ci] = at to chunk.copyOfRange(take, chunk.size)
            }
            return b
        }
        val h = readN(2) ?: return null
        val n = ((h[0].toInt() and 0xFF) shl 8) or (h[1].toInt() and 0xFF)
        if (checkLen && n < 12) return null
        val b = readN(n) ?: return null
        val id = ((b[0].toInt() and 0xFF) shl 8) or (b[1].toInt() and 0xFF)
        return if (checkId && id != queryId) null else b
    }

    private fun tcpMsg(id: Int, bodyLen: Int): ByteArray {
        val b = ByteArray(bodyLen) { 9 }; b[0] = (id shr 8).toByte(); b[1] = id.toByte()
        return byteArrayOf((bodyLen shr 8).toByte(), bodyLen.toByte()) + b
    }

    @Test fun splitHeaderAndBodyReassemble() {
        val m = tcpMsg(0x1234, 20)
        val s = TcpScript(listOf(5 to m.copyOfRange(0, 1), 8 to m.copyOfRange(1, 3), 12 to m.copyOfRange(3, m.size)))
        assertArrayEquals(m.copyOfRange(2, m.size), tcpLoop(s, 0x1234, 100))
    }

    @Test fun eofMidBodyIsNull() {
        val m = tcpMsg(0x1234, 20)
        val s = TcpScript(listOf(5 to m.copyOfRange(0, 5), 6 to byteArrayOf()))
        assertNull(tcpLoop(s, 0x1234, 100))
    }

    @Test fun aLengthBelowAHeaderIsRefused() {
        val m = byteArrayOf(0, 11) + ByteArray(11) { 1 }
        assertNull(tcpLoop(TcpScript(listOf(5 to m)), 0, 100))
    }

    @Test fun aMismatchedIdIsRefused() {
        assertNull(tcpLoop(TcpScript(listOf(5 to tcpMsg(0x9999, 20))), 0x1234, 100))
    }

    @Test fun aTricklingServerCannotStretchTheDeadline() {
        val m = tcpMsg(0x1234, 20)
        val s = TcpScript(listOf(90 to m.copyOfRange(0, 2), 150 to m.copyOfRange(2, m.size)))
        assertNull("the second chunk lands past the deadline", tcpLoop(s, 0x1234, 100))
    }

    @Test fun tcpMutantsAreCaught() {
        val short = byteArrayOf(0, 11) + ByteArray(11) { 1 }   /* body id = 0x0101 so only the length check can refuse it */
        assertNotEquals(tcpLoop(TcpScript(listOf(5 to short)), 0x0101, 100), tcpLoop(TcpScript(listOf(5 to short)), 0x0101, 100, checkLen = false))
        val wrongId = tcpMsg(0x9999, 20)
        assertNotEquals(tcpLoop(TcpScript(listOf(5 to wrongId)), 0x1234, 100), tcpLoop(TcpScript(listOf(5 to wrongId)), 0x1234, 100, checkId = false))
    }

    @Test fun tcpLoopSourcePins() {
        assertTrue(svc.contains("if (n < 12) return null"))
        assertTrue(svc.contains("if (DnsUtil.isReplyTo(query, b)) b else null"))
        assertTrue(svc.contains("val l = left(); if (l <= 0) return null"))
    }
}
