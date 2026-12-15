package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random

/* Seeded fuzz of the TLS ClientHello helpers in TcpUtil (assembleHandshake, parseSni, hasEch). SYNTHETIC hellos, no real capture.
   Defaults: 3000 cases (FuzzSize: FUZZ_CASES env for big runs), seed 20261207 (-Dytf.fuzz.cases / -Dytf.fuzz.seed). RED first, NOT run (gradle paused). */
class ClientHelloSeedFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()

    /* ---- independent strict reference (ByteBuffer based) ---- */
    private class Ref(val sni: String?, val ech: Boolean)
    private fun validHost(n: String): Boolean {
        if (n.isEmpty() || n.length > 253) return false
        for (l in n.split('.')) {
            if (l.isEmpty() || l.length > 63 || l.startsWith("-") || l.endsWith("-")) return false
            if (!l.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it == '-' || it == '_' }) return false
        }
        return true
    }
    private fun ref(b: ByteArray): Ref {
        val none = Ref(null, false)
        try {
            if (b.size < 4 || b[0].toInt() != 1) return none
            val bb = java.nio.ByteBuffer.wrap(b)
            val len = ((b[1].toInt() and 0xFF) shl 16) or ((b[2].toInt() and 0xFF) shl 8) or (b[3].toInt() and 0xFF)
            val end = 4 + len
            if (end > b.size) return none
            bb.limit(end); bb.position(4)
            if (bb.remaining() < 34) return none
            bb.position(bb.position() + 34)
            val sid = bb.get().toInt() and 0xFF; if (bb.remaining() < sid) return none; bb.position(bb.position() + sid)
            if (bb.remaining() < 2) return none
            val cs = bb.short.toInt() and 0xFFFF; if (bb.remaining() < cs) return none; bb.position(bb.position() + cs)
            if (bb.remaining() < 1) return none
            val cm = bb.get().toInt() and 0xFF; if (bb.remaining() < cm) return none; bb.position(bb.position() + cm)
            if (!bb.hasRemaining()) return none
            if (bb.remaining() < 2) return none
            val el = bb.short.toInt() and 0xFFFF
            if (el > bb.remaining()) return none
            val extEnd = bb.position() + el
            bb.limit(extEnd)
            var sni: String? = null; var snis = 0; var ech = false
            while (bb.remaining() >= 4) {
                val t = bb.short.toInt() and 0xFFFF; val l = bb.short.toInt() and 0xFFFF
                if (l > bb.remaining()) return none
                val dataStart = bb.position()
                if (t == 0xfe0d) ech = true
                if (t == 0) {
                    snis++
                    val d = ByteArray(l); bb.get(d); bb.position(dataStart)
                    sni = sniFrom(d)
                }
                bb.position(dataStart + l)
            }
            if (bb.hasRemaining()) return none
            if (snis > 1) sni = null
            return Ref(sni, ech)
        } catch (e: Throwable) { return none }
    }
    private fun sniFrom(d: ByteArray): String? {
        if (d.size < 2) return null
        val listLen = ((d[0].toInt() and 0xFF) shl 8) or (d[1].toInt() and 0xFF)
        if (listLen != d.size - 2) return null
        var p = 2
        while (p + 3 <= d.size) {
            val t = d[p].toInt() and 0xFF; val l = ((d[p + 1].toInt() and 0xFF) shl 8) or (d[p + 2].toInt() and 0xFF)
            if (p + 3 + l > d.size) return null
            if (t == 0) { val n0 = String(d, p + 3, l, Charsets.ISO_8859_1); val n = if (n0.endsWith(".")) n0.dropLast(1) else n0; return if (validHost(n)) n else null }
            p += 3 + l
        }
        return null
    }

    /* ---- generator ---- */
    private fun u16(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())
    private fun ext(t: Int, d: ByteArray) = u16(t) + u16(d.size) + d
    private val goodNames = listOf("m.youtube.com", "www.google.com", "a.b-c.d_e.org", "x".repeat(63) + ".com", "xn--bcher-kva.example", "1.2.3.4", "WWW.YouTube.COM", "i.ytimg.com", "rr1---sn-abc.googlevideo.com")
    private val badNames = listOf("a..b", "-", ".", "a.com..", "-a.com", "a-.com", "a b.com", "a.com\u0000", "a.com\r\nX: y", "a.com:443", "[::1]", "", "x".repeat(64) + ".com", ("x".repeat(60) + ".").repeat(5) + "com", "a/b", "a.com\u00e9")
    private fun rname(r: Random): ByteArray = when (r.nextInt(6)) {
        0, 1, 2 -> goodNames[r.nextInt(goodNames.size)].toByteArray(Charsets.ISO_8859_1)
        3 -> badNames[r.nextInt(badNames.size)].toByteArray(Charsets.ISO_8859_1)
        4 -> ByteArray(r.nextInt(40)).also { r.nextBytes(it) }
        else -> "h${r.nextInt(100000)}.example.net".toByteArray()
    }
    private fun sniExt(r: Random): ByteArray {
        val list = ByteArrayOutputStream()
        repeat(1 + (if (r.nextInt(5) == 0) r.nextInt(3) else 0)) {
            val t = if (r.nextInt(6) == 0) 1 + r.nextInt(5) else 0
            val n = rname(r); list.write(t); list.write(u16(n.size)); list.write(n)
        }
        val l = list.toByteArray()
        val ll = if (r.nextInt(12) == 0) maxOf(0, l.size + r.nextInt(7) - 3) else l.size
        return ext(0, u16(ll) + l)
    }
    private fun otherExt(r: Random): ByteArray = when (r.nextInt(8)) {
        0 -> ext(0x0010, u16(0))                                                          // ALPN, empty list
        1 -> ext(0x0010, u16(3) + byteArrayOf(2, 'h'.code.toByte(), '2'.code.toByte()))   // ALPN h2
        2 -> ext(0x0010, u16(1) + byteArrayOf(0))                                         // ALPN with an empty protocol name
        3 -> ext(0xfe0d, ByteArray(r.nextInt(300)).also { r.nextBytes(it) })              // ECH (real or fake)
        4 -> ext(0x0a0a, ByteArray(r.nextInt(3)))                                         // GREASE
        5 -> ext(0x0015, ByteArray(r.nextInt(500)))                                       // padding
        6 -> ext(1 + r.nextInt(65535), ByteArray(r.nextInt(50)).also { r.nextBytes(it) })
        else -> ext(0x002b, byteArrayOf(4, 3, 4, 3, 3))
    }
    private fun hello(r: Random): ByteArray {
        val exts = ByteArrayOutputStream()
        val parts = ArrayList<ByteArray>()
        if (r.nextInt(10) > 0) parts += sniExt(r)
        if (r.nextInt(25) == 0) parts += sniExt(r)                      // duplicate server_name extension
        repeat(r.nextInt(6)) { parts += otherExt(r) }
        parts.shuffle(r)
        for (p in parts) exts.write(p)
        val e = exts.toByteArray()
        val sid = ByteArray(if (r.nextInt(8) == 0) r.nextInt(256) else if (r.nextBoolean()) 32 else 0)
        val cs = ByteArray(2 * (1 + r.nextInt(30)))
        val body = ByteArrayOutputStream()
        body.write(byteArrayOf(3, 3)); body.write(ByteArray(32).also { r.nextBytes(it) }); body.write(sid.size); body.write(sid)
        body.write(u16(cs.size)); body.write(cs); val cm = 1 + r.nextInt(3); body.write(cm); body.write(ByteArray(cm))
        if (r.nextInt(30) > 0) { body.write(u16(e.size)); body.write(e) }
        val bd = body.toByteArray()
        return byteArrayOf(1, (bd.size shr 16).toByte(), (bd.size shr 8).toByte(), bd.size.toByte()) + bd
    }
    private fun mutate(r: Random, h: ByteArray): ByteArray {
        var m = h.copyOf()
        when (r.nextInt(7)) {
            0 -> repeat(1 + r.nextInt(6)) { m[r.nextInt(m.size)] = r.nextInt(256).toByte() }
            1 -> m = m.copyOf(r.nextInt(m.size + 1))
            2 -> m += ByteArray(r.nextInt(20)).also { r.nextBytes(it) }                        // bytes after the message (second handshake message)
            3 -> if (m.size > 50) { val i = 4 + r.nextInt(m.size - 5); m[i] = (m[i] + 1 + r.nextInt(250)).toByte() }   // length skew somewhere
            4 -> if (m.size > 5) { m[1] = r.nextInt(256).toByte(); m[2] = r.nextInt(256).toByte(); m[3] = r.nextInt(256).toByte() }  // message length
            5 -> { m = ByteArray(r.nextInt(120)); r.nextBytes(m); if (m.isNotEmpty() && r.nextBoolean()) m[0] = 1 }
        }
        return m
    }

    @Test fun parsersMatchTheStrictReferenceOnValidAndDamagedHellos() {
        val r = Random(seed); val fails = ArrayList<String>()
        fun f(i: Int, m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i $m") }
        for (i in 0 until cases) {
            val h = hello(r)
            val b = if (r.nextBoolean()) h else mutate(r, h)
            val t0 = System.nanoTime()
            try {
                val e = ref(b)
                val s = TcpUtil.parseSni(b); val ech = TcpUtil.hasEch(b)
                if (s != e.sni) f(i, "parseSni=${s?.map { it.code }} reference=${e.sni?.map { it.code }} len=${b.size}")
                if (ech != e.ech) f(i, "hasEch=$ech reference=${e.ech} len=${b.size}")
                if (s != null && !validHost(s)) f(i, "unsafe sni returned")
            } catch (x: Throwable) { f(i, "threw ${x.javaClass.simpleName} len=${b.size}") }
            if ((System.nanoTime() - t0) / 1_000_000 > com.ytfocus.app.Slow.ms(2000)) f(i, "slow")
        }
        assertTrue("ClientHello invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun nameIsExtractedExactlyFromAValidHello() {
        val r = Random(seed + 1)
        for (i in 0 until cases) {
            val name = goodNames[r.nextInt(goodNames.size)]
            val n = name.toByteArray()
            val sni = ext(0, u16(n.size + 3) + byteArrayOf(0) + u16(n.size) + n)
            val before = (0 until r.nextInt(4)).fold(ByteArray(0)) { a, _ -> a + otherExt(r).takeIf { it[0].toInt() != 0 || it[1].toInt() != 0 }!! }
            val after = (0 until r.nextInt(4)).fold(ByteArray(0)) { a, _ -> a + otherExt(r).takeIf { it[0].toInt() != 0 || it[1].toInt() != 0 }!! }
            val e = before + sni + after
            val body = byteArrayOf(3, 3) + ByteArray(32) + byteArrayOf(0) + u16(2) + u16(0x1301) + byteArrayOf(1, 0) + u16(e.size) + e
            val h = byteArrayOf(1, (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()) + body
            assertEquals("seed=$seed case=$i", name, TcpUtil.parseSni(h))
        }
    }

    @Test fun multipleNamesAndTypesInTheListTakeTheFirstHostName() {
        fun h(list: ByteArray): ByteArray {
            val e = ext(0, u16(list.size) + list)
            val body = byteArrayOf(3, 3) + ByteArray(32) + byteArrayOf(0) + u16(2) + u16(0x1301) + byteArrayOf(1, 0) + u16(e.size) + e
            return byteArrayOf(1, (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()) + body
        }
        fun ent(t: Int, n: String) = byteArrayOf(t.toByte()) + u16(n.length) + n.toByteArray()
        assertEquals("a.example.com", TcpUtil.parseSni(h(ent(0, "a.example.com") + ent(0, "b.example.com"))))
        assertEquals("host_name after another name type", "a.example.com", TcpUtil.parseSni(h(ent(1, "zzz") + ent(0, "a.example.com"))))
        assertNull(TcpUtil.parseSni(h(ent(0, "a..b"))))
    }

    @Test fun extensionLongerThanTheMessageIsMalformedNotParsed() {
        val n = "m.youtube.com".toByteArray()
        val sni = ext(0, u16(n.size + 3) + byteArrayOf(0) + u16(n.size) + n)
        val e = sni + u16(0xfe0d) + u16(500) + ByteArray(5)            // ECH claims 500 bytes, 5 present
        val body = byteArrayOf(3, 3) + ByteArray(32) + byteArrayOf(0) + u16(2) + u16(0x1301) + byteArrayOf(1, 0) + u16(e.size) + e
        val h = byteArrayOf(1, (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()) + body
        assertFalse("ECH ext that runs past the extensions block", TcpUtil.hasEch(h))
        assertNull(TcpUtil.parseSni(h))
    }

    @Test fun sniBeyondTheMessageEndIsNotReadFromTrailingBytes() {
        /* extensions block declares 0 bytes, but the bytes after the message look like an SNI extension (second handshake message in the same record) */
        val n = "evil.example.com".toByteArray()
        val sni = ext(0, u16(n.size + 3) + byteArrayOf(0) + u16(n.size) + n)
        val body = byteArrayOf(3, 3) + ByteArray(32) + byteArrayOf(0) + u16(2) + u16(0x1301) + byteArrayOf(1, 0) + u16(0)
        val h = byteArrayOf(1, (body.size shr 16).toByte(), (body.size shr 8).toByte(), body.size.toByte()) + body + sni
        assertNull(TcpUtil.parseSni(h))
    }

    @Test fun assembleHandshakeRebuildsAnyRecordSplit() {
        val r = Random(seed + 2); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val h = hello(r)
            val o = ByteArrayOutputStream(); var p = 0
            while (p < h.size) {
                val n = minOf(h.size - p, 1 + r.nextInt(if (r.nextInt(5) == 0) 20 else 700))
                o.write(byteArrayOf(0x16, 3, 1)); o.write(u16(n)); o.write(h, p, n); p += n
            }
            val stream = o.toByteArray()
            val t0 = System.nanoTime()
            val got = try { TcpUtil.assembleHandshake(stream) } catch (x: Throwable) { fails.add("seed=$seed case=$i threw ${x.javaClass.simpleName}"); continue }
            if (got == null || !got.contentEquals(h)) { if (fails.size < 20) fails.add("seed=$seed case=$i split stream of ${stream.size} bytes not reassembled (got ${got?.size})"); continue }
            val cut = stream.copyOf(r.nextInt(stream.size))
            if (TcpUtil.assembleHandshake(cut) != null && cut.size < stream.size && TcpUtil.assembleHandshake(cut)!!.size != h.size) fails.add("seed=$seed case=$i truncated stream gave a different message")
            val bad = stream.copyOf(); bad[0] = (0x17 + r.nextInt(3)).toByte()
            if (TcpUtil.assembleHandshake(bad) != null) fails.add("seed=$seed case=$i non-handshake first record accepted")
            if ((System.nanoTime() - t0) / 1_000_000 > com.ytfocus.app.Slow.ms(2000)) fails.add("seed=$seed case=$i slow")
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }
}
