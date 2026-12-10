package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random

/* Seeded fuzz of the ClientHello readers (assembleHandshake, parseSni, hasEch) for the faults the older fuzz tests do not name: other handshake types, odd record versions,
   a record that is not a handshake in the middle, extension lengths off by a few, early data / PSK / ECH / ALPN next to the name, and the shapes of the name
   (case, one trailing dot, IP literal, IDN, empty). SYNTHETIC hellos. Fixed seed (-Dytf.fuzz.seed). NOT COMPILED, NOT RUN. */
class MitmHelloFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()

    private fun w16(o: ByteArrayOutputStream, v: Int) { o.write(v shr 8); o.write(v) }
    private fun ext(type: Int, data: ByteArray): ByteArray { val o = ByteArrayOutputStream(); w16(o, type); w16(o, data.size); o.write(data); return o.toByteArray() }
    private fun sniExt(name: ByteArray): ByteArray { val l = ByteArrayOutputStream(); l.write(0); w16(l, name.size); l.write(name); val d = ByteArrayOutputStream(); w16(d, l.size()); d.write(l.toByteArray()); return ext(0, d.toByteArray()) }
    private fun sniExt(name: String) = sniExt(name.toByteArray(Charsets.ISO_8859_1))
    private val alpn = ext(16, byteArrayOf(0, 12, 2, 'h'.code.toByte(), '2'.code.toByte(), 8, 'h'.code.toByte(), 't'.code.toByte(), 't'.code.toByte(), 'p'.code.toByte(), '/'.code.toByte(), '1'.code.toByte(), '.'.code.toByte(), '1'.code.toByte()))
    private val earlyData = ext(0x2a, ByteArray(0))
    private val psk = ext(0x29, ByteArray(40) { 9 })
    private val versions = ext(43, byteArrayOf(4, 3, 4, 3, 3))
    private val keyShare = ext(51, ByteArray(40) { 3 })
    private fun ech(n: Int = 30) = ext(0xfe0d, ByteArray(n) { 5 })

    /** the handshake message (type 1 unless [type] says else) */
    private fun hello(exts: List<ByteArray>, type: Int = 1, sidLen: Int = 32): ByteArray {
        val b = ByteArrayOutputStream(); w16(b, 0x0303); b.write(ByteArray(32) { 1 }); b.write(sidLen); b.write(ByteArray(sidLen) { 2 })
        w16(b, 4); w16(b, 0x1301); w16(b, 0x1302); b.write(1); b.write(0)
        val e = ByteArrayOutputStream(); exts.forEach { e.write(it) }; w16(b, e.size()); b.write(e.toByteArray())
        val body = b.toByteArray(); val o = ByteArrayOutputStream(); o.write(type); o.write(body.size shr 16); w16(o, body.size and 0xFFFF); o.write(body); return o.toByteArray()
    }
    private fun records(hs: ByteArray, sizes: List<Int>, version: Int = 0x0301): ByteArray {
        val o = ByteArrayOutputStream(); var p = 0; var i = 0
        while (p < hs.size) { val n = minOf(sizes[i++ % sizes.size], hs.size - p); o.write(0x16); w16(o, version); w16(o, n); o.write(hs, p, n); p += n }
        return o.toByteArray()
    }
    private val rich get() = hello(listOf(sniExt("www.youtube.com"), alpn, versions, keyShare))

    /* 1: only a ClientHello (type 1) carries a name: every other handshake type gives no name and no ECH */
    @Test fun otherHandshakeTypesGiveNothing() {
        for (t in 0..255) { if (t == 1) continue
            val hs = hello(listOf(sniExt("www.youtube.com"), ech()), type = t)
            assertNull("type $t", TcpUtil.parseSni(hs)); assertFalse("type $t", TcpUtil.hasEch(hs)) }
        assertEquals("www.youtube.com", TcpUtil.parseSni(rich))
    }

    /* 2: the record version is not looked at (TLS 1.0 compatibility value 0x0301 is what real clients send; anything else is read the same), the content type is */
    @Test fun recordVersionIsIgnoredButTheContentTypeIsNot() {
        val r = Random(seed); val hs = rich
        repeat(cases) { c ->
            val v = if (r.nextInt(3) == 0) r.nextInt(65536) else intArrayOf(0x0301, 0x0302, 0x0303)[r.nextInt(3)]
            val rec = records(hs, listOf(1 + r.nextInt(300), 1 + r.nextInt(50)), v)
            val got = TcpUtil.assembleHandshake(rec)
            assertNotNull("case $c version 0x%04x".format(v), got); assertArrayEquals(hs, got)
            assertEquals("www.youtube.com", TcpUtil.parseSni(got!!))
        }
        val two = records(hs, listOf(40, 1000)); val p2 = 5 + 40
        for (bad in listOf(0x14, 0x15, 0x17, 0x00, 0x80, 0xFF)) { val x = two.copyOf(); x[p2] = bad.toByte(); assertNull("record type 0x%02x in the middle".format(bad), TcpUtil.assembleHandshake(x)) }
    }

    /* 3: cut at every byte of a record stream: nothing until the whole message is there, then the message, never an exception */
    @Test fun nothingUntilTheLastByteArrives() {
        val r = Random(seed + 1)
        repeat(minOf(cases, 200)) { c ->
            val hs = rich; val rec = records(hs, List(1 + r.nextInt(4)) { 1 + r.nextInt(120) })
            for (n in 0..rec.size) {
                val got = try { TcpUtil.assembleHandshake(rec.copyOf(n)) } catch (e: Throwable) { fail("case $c cut $n threw $e"); null }
                if (n < rec.size) assertNull("case $c: ${n} of ${rec.size} bytes is not a whole hello", got) else assertArrayEquals(hs, got)
            }
        }
    }

    /* 4: a length that is off by a few, on ANY extension (or the extension block, or the message): the name is the true one or nothing, never another name and never an exception */
    @Test fun falseLengthsGiveTheNameOrNothing() {
        val r = Random(seed + 2)
        val hs = rich; val ok = "www.youtube.com"
        val offsets = ArrayList<Int>()   /* offsets of every 2-byte extension length, found by walking the true message */
        run { var p = 4 + 34; p += 1 + (hs[p].toInt() and 0xFF); p += 2 + TcpUtil.u16(hs, p); p += 1 + (hs[p].toInt() and 0xFF); offsets.add(p); val end = p + 2 + TcpUtil.u16(hs, p); p += 2
              while (p + 4 <= end) { offsets.add(p + 2); p += 4 + TcpUtil.u16(hs, p + 2) } }
        assertTrue(offsets.size >= 5)
        repeat(cases) { c ->
            val x = hs.copyOf(); val at = offsets[r.nextInt(offsets.size)]; val d = intArrayOf(-3, -2, -1, 1, 2, 3, 255, 4096, -4096)[r.nextInt(9)]
            val v = (TcpUtil.u16(x, at) + d) and 0xFFFF; x[at] = (v shr 8).toByte(); x[at + 1] = v.toByte()
            val got = try { TcpUtil.parseSni(x) } catch (e: Throwable) { fail("case $c at $at delta $d threw $e"); null }
            assertTrue("case $c at $at delta $d gave '$got'", got == null || got == ok)
            try { TcpUtil.hasEch(x) } catch (e: Throwable) { fail("case $c hasEch threw $e") }
        }
        val m = hs.copyOf(); m[2] = (m[2] + 1).toByte(); assertNull("the message length one too long: not complete", TcpUtil.parseSni(m))
    }

    /* 5: early data, PSK, ALPN, supported_versions and key_share around the name do not hide it; ECH is seen, and the OUTER name is what is read */
    @Test fun earlyDataPskAlpnAndEchBesideTheName() {
        val r = Random(seed + 3)
        val others = listOf(alpn, earlyData, psk, versions, keyShare, ext(0x0a, ByteArray(8)), ext(0x0d, ByteArray(12)), ext(0x15, ByteArray(100)), ext(0xFFFF, ByteArray(0)))
        repeat(cases) { c ->
            val exts = others.filter { r.nextBoolean() }.toMutableList(); val withEch = r.nextBoolean()
            if (withEch) exts.add(r.nextInt(exts.size + 1), ech(1 + r.nextInt(300)))
            exts.add(r.nextInt(exts.size + 1), sniExt("outer.example.com"))
            val hs = hello(exts, sidLen = r.nextInt(33))
            assertEquals("case $c name", "outer.example.com", TcpUtil.parseSni(hs)); assertEquals("case $c ech", withEch, TcpUtil.hasEch(hs))
            assertEquals("case $c via records", "outer.example.com", TcpUtil.parseSni(TcpUtil.assembleHandshake(records(hs, listOf(1 + r.nextInt(200))))!!))
        }
        assertNull("two server_name extensions are malformed", TcpUtil.parseSni(hello(listOf(sniExt("a.example.com"), sniExt("b.example.com")))))
        assertNull("no extensions: no name", TcpUtil.parseSni(hello(emptyList())))
    }

    /* 6: the shapes of the name. What is returned goes into "CONNECT $name:443", so anything unsafe is refused. Case is kept (callers lower-case), one trailing dot is dropped (needs the parseSni fix of the udp lane) and a literal IP is pinned as it is today. */
    @Test fun shapesOfTheName() {
        fun sni(n: String) = TcpUtil.parseSni(hello(listOf(sniExt(n))))
        assertEquals("WWW.YouTube.COM", sni("WWW.YouTube.COM")); assertTrue(YtIpSet.isYtName(sni("WWW.YouTube.COM")!!))
        assertEquals("xn--bcher-kva.example", sni("xn--bcher-kva.example"))
        assertNull("empty", sni(""))
        assertNull("raw UTF-8 (IDN must arrive as punycode)", TcpUtil.parseSni(hello(listOf(sniExt("bücher.example".toByteArray(Charsets.UTF_8))))))
        assertEquals("one trailing dot is the same name (it must not send a YouTube flow out unfiltered)", "www.youtube.com", sni("www.youtube.com."))
        assertEquals("IP literal (pinned: passed on as a name today, RFC 6066 forbids it)", "93.184.216.34", sni("93.184.216.34"))
        for (bad in listOf(".", "..", "a.com..", "a..b", "-a.com", "a-.com", "a b.com", "a:443", "a/b", "a\r\nb", "a\u0000b", "a@b", "a.com\n", "[::1]", "a,b.com", "a%2e.com")) assertNull("'" + bad.replace("\r", "\\r").replace("\n", "\\n").replace("\u0000", "\\0") + "'", sni(bad))
        assertNull(sni("a".repeat(64) + ".com")); assertNotNull(sni("a".repeat(63) + ".com"))
        val long = (1..5).joinToString(".") { "b".repeat(60) }; assertTrue(long.length > 253 - 60); assertNull(sni(long + ".com"))
    }

    /* 7: random garbage in front of valid structure, random sizes, same seed: no exception anywhere, and a returned name is always a safe host */
    @Test fun neverAnUnsafeNameNeverAnException() {
        val r = Random(seed + 4); val hs = rich
        repeat(cases) { c ->
            val x = hs.copyOf(); repeat(1 + r.nextInt(6)) { x[r.nextInt(x.size)] = r.nextInt(256).toByte() }
            val rec = records(x, List(1 + r.nextInt(3)) { 1 + r.nextInt(200) }, r.nextInt(65536))
            try {
                val a = TcpUtil.assembleHandshake(rec); val n = if (a != null) TcpUtil.parseSni(a) else null; if (a != null) TcpUtil.hasEch(a)
                if (n != null) assertTrue("case $c unsafe name '$n'", n.length in 1..253 && n.all { it.isLetterOrDigit() && it.code < 128 || it == '.' || it == '-' || it == '_' })
            } catch (e: Throwable) { fail("case $c threw $e") }
        }
    }

    /* 8: a TLS 1.3 0-RTT flight: the early-data record follows the complete hello. Assembly returns at the first
       complete message and ignores what follows, so the flight still routes by its name and the trailing record
       stays in the first flight the bridge forwards (the origin sees it untouched). */
    @Test fun earlyDataRecordAfterTheHelloStillGivesTheName() {
        val hs = hello(listOf(sniExt("m.youtube.com"), earlyData))
        val flight = records(hs, listOf(37, hs.size - 37)) + byteArrayOf(0x17, 3, 3, 0, 4) + ByteArray(4) { 9 }
        val a = TcpUtil.assembleHandshake(flight)
        assertArrayEquals(hs, a)
        assertEquals("m.youtube.com", TcpUtil.parseSni(a!!))
        assertEquals(FlowRoute.PROXY, FlowRoute.of(TcpUtil.parseSni(a), mitm = true))
    }
}
