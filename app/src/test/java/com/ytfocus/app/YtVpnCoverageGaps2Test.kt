package com.ytfocus.app

import com.ytfocus.app.vpn.FlowOpen
import com.ytfocus.app.vpn.PacketBuild
import com.ytfocus.app.vpn.UdpNat
import com.ytfocus.app.vpn.dnsTcpFallback
import com.ytfocus.app.vpn.pickSystemDns
import com.ytfocus.app.vpn.v4Bytes
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

/** coverage-ytvpn-2: direct tests for the five YtVpnService functions the coverage map listed.
    buildUdpPacket and buildIcmpUnreachable are pure packet builders (exact golden bytes computed offline).
    dnsQueryForTcp, openUdpFlow and systemDnsServers are Android/socket-bound, so their pure decisions were
    lifted out of the service unchanged (v4Bytes, dnsTcpFallback, pickSystemDns) and are tested directly here,
    with source pins proving the service really uses them; openUdpFlow's reader-loop policy also gets a replica
    and its FlowOpen seam is exercised for every failure path. */
class YtVpnCoverageGaps2Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val svcFlat: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }

    private fun hexOf(s: String): ByteArray =
        ByteArray(s.length / 2) { ((Character.digit(s[2 * it], 16) shl 4) or Character.digit(s[2 * it + 1], 16)).toByte() }

    /* ---- buildUdpPacket (vpn/PacketBuild.kt) ---- */

    @Test fun buildUdpPacket_exactBytesEvenPayload() {
        val p = PacketBuild.buildUdpPacket(byteArrayOf(10, 0, 0, 2), byteArrayOf(8, 8, 8, 8), 12345, 53, byteArrayOf(0x61, 0x62))
        assertArrayEquals(hexOf("4500001e00004000401120be0a0000020808080830390035000a53f86162"), p)
    }

    @Test fun buildUdpPacket_exactBytesOddPayload() {
        val p = PacketBuild.buildUdpPacket(byteArrayOf(192.toByte(), 168.toByte(), 1, 5), byteArrayOf(1, 1, 1, 1), 53, 5353, byteArrayOf(0x61, 0x62, 0x63))
        assertArrayEquals(hexOf("4500001f000040004011771fc0a8010501010101003514e9000b62a8616263"), p)
    }

    /** A UDP checksum that computes to zero must go on the wire as 0xFFFF (zero means "no checksum"). */
    @Test fun buildUdpPacket_zeroChecksumBecomesFFFF() {
        val p = PacketBuild.buildUdpPacket(byteArrayOf(10, 0, 0, 2), byteArrayOf(8, 8, 8, 8), 12345, 53, hexOf("b55a"))
        assertArrayEquals(hexOf("4500001e00004000401120be0a0000020808080830390035000affffb55a"), p)
    }

    @Test fun buildUdpPacket_headerChecksumSelfConsistent() {
        val p = PacketBuild.buildUdpPacket(byteArrayOf(1, 2, 3, 4), byteArrayOf(5, 6, 7, 8), 1, 65535, ByteArray(1472))
        assertEquals(1500, p.size)
        assertEquals(0, PacketBuild.ipChecksum(p, 0, 20)) // a valid IP header checksums to zero
        assertEquals(0x45, p[0].toInt() and 0xFF)
        assertEquals(64, p[8].toInt() and 0xFF) // TTL
        assertEquals(17, p[9].toInt() and 0xFF) // UDP
        assertEquals(0xE449, ((p[26].toInt() and 0xFF) shl 8) or (p[27].toInt() and 0xFF)) // the UDP checksum of these inputs (the all-ones case is pinned by the zero-checksum test)
    }

    /* ---- buildIcmpUnreachable (vpn/PacketBuild.kt) ---- */

    private fun origPacket(n: Int): ByteArray {
        val o = ByteArray(n)
        o[0] = 0x45
        o[12] = 192.toByte(); o[13] = 168.toByte(); o[14] = 1; o[15] = 5
        o[16] = 10; o[17] = 0; o[18] = 0; o[19] = 9
        for (i in 20 until n) o[i] = (i and 0xFF).toByte()
        return o
    }

    @Test fun buildIcmpUnreachable_exactBytes() {
        val e = PacketBuild.buildIcmpUnreachable(origPacket(100), 20, 100)
        assertArrayEquals(hexOf("450000380000400040016f0f0a000009c0a8010503038fe500000000450000000000000000000000c0a801050a0000091415161718191a1b"), e)
    }

    @Test fun buildIcmpUnreachable_nEqualsIhlQuotesOnlyTheHeader() {
        val e = PacketBuild.buildIcmpUnreachable(origPacket(20), 20, 20)
        assertArrayEquals(hexOf("450000300000400040016f170a000009c0a801050303ec4500000000450000000000000000000000c0a801050a000009"), e)
    }

    @Test fun buildIcmpUnreachable_swapsAddressesAndQuotesAtMost8PastHeader() {
        val o = origPacket(500)
        val e = PacketBuild.buildIcmpUnreachable(o, 20, 500)
        assertEquals(56, e.size) // quote capped at ihl + 8
        assertEquals(1, e[9].toInt() and 0xFF) // ICMP
        assertEquals(3, e[20].toInt() and 0xFF) // destination unreachable
        assertEquals(3, e[21].toInt() and 0xFF) // port unreachable
        assertArrayEquals(byteArrayOf(10, 0, 0, 9), e.copyOfRange(12, 16)) // source = original destination
        assertArrayEquals(byteArrayOf(192.toByte(), 168.toByte(), 1, 5), e.copyOfRange(16, 20)) // destination = original source
        assertArrayEquals(o.copyOfRange(0, 28), e.copyOfRange(28, 56))
        assertEquals(0, PacketBuild.ipChecksum(e, 0, 20))
        assertEquals(0, PacketBuild.ipChecksum(e, 20, e.size - 20))
    }

    /* ---- dnsQueryForTcp via dnsTcpFallback ---- */

    @Test fun dnsQueryForTcp_noUdpReplyIsNullAndTcpNeverRuns() {
        var tcpCalls = 0
        assertNull(dnsTcpFallback({ null }) { tcpCalls++; byteArrayOf(9) })
        assertEquals(0, tcpCalls)
    }

    @Test fun dnsQueryForTcp_plainUdpReplyPassesThroughUntouched() {
        var tcpCalls = 0
        val r = byteArrayOf(1, 2, 0x00, 4)
        assertTrue(dnsTcpFallback({ r }) { tcpCalls++; byteArrayOf(9) } === r)
        assertEquals(0, tcpCalls)
    }

    @Test fun dnsQueryForTcp_tcBitAsksTcpAndTakesItsAnswer() {
        var tcpCalls = 0
        val out = dnsTcpFallback({ byteArrayOf(1, 2, 0x02, 4) }) { tcpCalls++; byteArrayOf(9, 9) }
        assertEquals(1, tcpCalls)
        assertArrayEquals(byteArrayOf(9, 9), out)
    }

    @Test fun dnsQueryForTcp_tcpFailureFallsBackToTheTruncatedUdpReply() {
        val r = byteArrayOf(1, 2, 0x02, 4)
        assertTrue(dnsTcpFallback({ r }) { null } === r)
    }

    @Test fun dnsQueryForTcp_replyUnder4BytesNeverReachesTheTcCheck() {
        var tcpCalls = 0
        val r = byteArrayOf(1, 2, 0x02) // TC bit set but too short to be a DNS header
        assertTrue(dnsTcpFallback({ r }) { tcpCalls++; byteArrayOf(9) } === r)
        assertEquals(0, tcpCalls)
    }

    @Test fun dnsQueryForTcp_tcIsBit1OfByte2() {
        var tcpCalls = 0
        dnsTcpFallback({ byteArrayOf(1, 2, 0x01, 4) }) { tcpCalls++; null } // RD only: no TCP
        assertEquals(0, tcpCalls)
        dnsTcpFallback({ byteArrayOf(1, 2, 0x03, 4) }) { tcpCalls++; null } // TC set among other flags
        assertEquals(1, tcpCalls)
    }

    @Test fun dnsQueryForTcp_serviceDelegatesToTheTestedLeg() {
        assertTrue(svcFlat.contains("dnsQueryForTcp(query:ByteArray):ByteArray?=dnsTcpFallback({dnsQuery(query)})"))
        assertTrue(svcFlat.contains("returntcp()?:r")) // the TCP failure fallback a mutant would drop
    }

    /* ---- openUdpFlow ---- */

    @Test fun openUdpFlow_dstBytesBigEndian() {
        assertArrayEquals(byteArrayOf(8, 8, 8, 8), v4Bytes(0x08080808))
        assertArrayEquals(byteArrayOf(192.toByte(), 168.toByte(), 1, 5), v4Bytes(0xC0A80105.toInt()))
        assertArrayEquals(byteArrayOf(255.toByte(), 0, 0, 1), v4Bytes(0xFF000001.toInt()))
    }

    @Test fun openUdpFlow_serviceUsesTheTestedSeams() {
        assertTrue(svcFlat.contains("valdstB=v4Bytes(k.dstIp)"))
        assertTrue(svcFlat.contains("buildUdpPacket(dstB,src,k.dstPort,k.srcPort,payload)")) // reply direction: server to client
        val touch = svcFlat.indexOf("udpNat?.touch(k,System.currentTimeMillis())")
        val guard = svcFlat.indexOf("if(dp.length>1472)continue")
        assertTrue(touch >= 0 && guard >= 0 && touch < guard) // replies keep the flow alive even when dropped as oversized
        assertTrue(svcFlat.contains("isThreadStartFailure(e)"))
        assertTrue(svcFlat.contains("RejectedExecutionException(\"nothreadfortheudpreader\")"))
        assertTrue(svcFlat.contains("catch(_:OutOfMemoryError){try{flow.sock.close()}")) // heap OOM in a reader ends that flow only
    }

    /** Replica of the openUdpFlow reader loop's policy: every reply touches the NAT entry, replies over 1472 bytes
        are dropped, the rest go back to the client as a tun packet from the server address. */
    @Test fun openUdpFlow_readerLoopReplica() {
        var touches = 0
        val written = mutableListOf<ByteArray>()
        val src = byteArrayOf(10, 0, 0, 2) // the client inside the tun
        val k = UdpNat.Key(12345, 0x08080808, 53)
        val dstB = v4Bytes(k.dstIp)
        val replies = listOf(ByteArray(100) { 1 }, ByteArray(1472) { 2 }, ByteArray(1473) { 3 }, ByteArray(2000) { 4 })
        for (dp in replies) {
            touches++ // udpNat.touch: a reply keeps the flow alive, even one that is then dropped
            if (dp.size > 1472) continue
            written.add(PacketBuild.buildUdpPacket(dstB, src, k.dstPort, k.srcPort, dp))
        }
        assertEquals(4, touches)
        assertEquals(2, written.size) // 1472 passes, 1473 and 2000 drop
        val w = written[0]
        assertArrayEquals(dstB, w.copyOfRange(12, 16)) // from the server
        assertArrayEquals(src, w.copyOfRange(16, 20)) // to the client
        assertEquals(53, ((w[20].toInt() and 0xFF) shl 8) or (w[21].toInt() and 0xFF))
        assertEquals(12345, ((w[22].toInt() and 0xFF) shl 8) or (w[23].toInt() and 0xFF))
    }

    /** FlowOpen is openUdpFlow's seam: any failure after the open must close the socket and return null. */
    @Test fun openUdpFlow_flowOpenSeamFailuresCloseAndReport() {
        val events = mutableListOf<String>()
        val err: (String) -> Unit = { events += "err:" + it }
        assertNull(FlowOpen.open({ events += "open"; throw java.io.IOException("x") }, { s: String -> s }, { }, { s: String -> events += "close:" + s }, err))
        assertEquals(listOf("open", "err:IOException"), events)

        events.clear()
        assertNull(FlowOpen.open({ "sock" }, { throw java.net.SocketException("p") }, { f: String -> events += "start:" + f }, { s: String -> events += "close:" + s }, err))
        assertEquals(listOf("close:sock", "err:SocketException"), events)

        events.clear()
        assertNull(FlowOpen.open({ "sock" }, { s: String -> "flow:" + s }, { throw IllegalStateException("s") }, { s: String -> events += "close:" + s }, err))
        assertEquals(listOf("close:sock", "err:IllegalStateException"), events)
    }

    @Test fun openUdpFlow_flowOpenSeamSuccessReturnsTheFlow() {
        val events = mutableListOf<String>()
        val f = FlowOpen.open({ "sock" }, { s: String -> "flow:" + s }, { x: String -> events += "start:" + x }, { s: String -> events += "close:" + s }, { e: String -> events += "err:" + e })
        assertEquals("flow:sock", f)
        assertEquals(listOf("start:flow:sock"), events)
    }

    /* ---- systemDnsServers via pickSystemDns ---- */

    @Test fun systemDnsServers_keepsOnlyIpv4DistinctInOrder() {
        val out = pickSystemDns(listOf(
            InetAddress.getByName("1.2.3.4"),
            InetAddress.getByName("::1"),
            InetAddress.getByName("5.6.7.8"),
            InetAddress.getByName("1.2.3.4"),
        ))
        assertEquals(listOf("1.2.3.4", "5.6.7.8"), out)
        assertEquals(emptyList<String>(), pickSystemDns(emptyList()))
        assertEquals(emptyList<String>(), pickSystemDns(listOf(InetAddress.getByName("::1"))))
    }

    @Test fun systemDnsServers_capsGateAndSeamPinned() {
        assertTrue(svcFlat.contains("caps!=null&&!caps.hasTransport(android.net.NetworkCapabilities.TRANSPORT_VPN)"))
        val vpn = svcFlat.indexOf("TRANSPORT_VPN")
        val internet = svcFlat.indexOf("NET_CAPABILITY_INTERNET")
        val validated = svcFlat.indexOf("NET_CAPABILITY_VALIDATED")
        assertTrue(vpn >= 0 && internet > vpn && validated > internet) // gate order: not our VPN, reaches the internet, validated
        assertTrue(svcFlat.contains(".let{pickSystemDns(it)}"))
    }
}
