package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.Random

/* Seeded fuzz of the DNS parsers (questionEnd, qname, nodataFor, nxdomainFor, aRecords) and DohBlock. SYNTHETIC packets.
   Defaults: 3000 cases (FuzzSize: FUZZ_CASES env for big runs), seed 20261207 (-Dytf.fuzz.cases / -Dytf.fuzz.seed). RED first, NOT run (gradle paused). */
class DnsParserSeedFuzzTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private val doh = DohBlock.NAMES.toList()

    /* independent strict reference for the first question of a QUERY: RFC 1035 (labels <= 63, no pointers/reserved bits, encoded name <= 255) */
    private class Ref(val name: String, val end: Int, val hasDot: Boolean)
    private fun ref(q: ByteArray): Ref? {
        if (q.size < 17) return null
        var i = 12; var total = 1; val labels = ArrayList<String>(); var dot = false
        while (true) {
            if (i >= q.size) return null
            val b = q[i].toInt() and 0xFF
            if (b == 0) { i++; break }
            if (b > 63) return null
            total += b + 1; if (total > 255) return null
            if (i + 1 + b > q.size) return null
            val s = StringBuilder(); for (k in 1..b) { val c = q[i + k].toInt() and 0xFF; if (c == '.'.code) dot = true; s.append(c.toChar()) }
            labels += s.toString(); i += 1 + b
        }
        if (i + 4 > q.size) return null
        return Ref(labels.joinToString(".").lowercase(), i + 4, dot)
    }

    private fun hdr(r: Random, qd: Int = 1, an: Int = 0, flags: Int = 0x0100): ByteArray {
        val h = ByteArray(12); h[0] = r.nextInt(256).toByte(); h[1] = r.nextInt(256).toByte()
        h[2] = (flags shr 8).toByte(); h[3] = flags.toByte(); h[4] = (qd shr 8).toByte(); h[5] = qd.toByte(); h[6] = (an shr 8).toByte(); h[7] = an.toByte(); return h
    }
    private fun label(r: Random, n: Int): ByteArray {
        val o = ByteArrayOutputStream(); o.write(n)
        repeat(n) { var c = 'a'.code + r.nextInt(26); if (r.nextInt(40) == 0) c = r.nextInt(256); if (c == '.'.code) c = 'x'.code; o.write(c) }
        return o.toByteArray()
    }
    private fun nameBytes(r: Random): ByteArray {
        val o = ByteArrayOutputStream()
        when (r.nextInt(9)) {
            0 -> { val n = doh[r.nextInt(doh.size)]; for (l in n.split('.')) { val b = l.toByteArray(); o.write(b.size); o.write(if (r.nextBoolean()) String(b).uppercase().toByteArray() else b) }; o.write(0) }
            1 -> { var left = 250 + r.nextInt(12); while (left > 0) { val n = minOf(left - 1, 1 + r.nextInt(63)); if (n <= 0) break; o.write(label(r, n)); left -= n + 1 }; o.write(0) }   // around the 255 limit
            2 -> { repeat(1 + r.nextInt(200)) { o.write(label(r, 1 + r.nextInt(63))) }; if (r.nextBoolean()) o.write(0) }       // very long, maybe unterminated
            3 -> { o.write(label(r, 1 + r.nextInt(63))); o.write(0xC0); o.write(r.nextInt(40)) }                                 // pointer (also to itself / forward)
            4 -> { o.write(64 + r.nextInt(192)); repeat(r.nextInt(100)) { o.write(r.nextInt(256)) }; if (r.nextBoolean()) o.write(0) } // reserved or oversize label
            5 -> o.write(0)
            6 -> { repeat(r.nextInt(5)) { o.write(label(r, 1 + r.nextInt(63))) }; o.write(0) }
            7 -> { o.write(label(r, 63)); o.write(label(r, 63)); o.write(label(r, 63)); o.write(label(r, 63 - r.nextInt(4))); o.write(0) }   // 255 +- a few
            else -> { val b = ByteArray(r.nextInt(60)); r.nextBytes(b); o.write(b) }
        }
        return o.toByteArray()
    }
    private fun query(r: Random): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(hdr(r, if (r.nextInt(8) == 0) r.nextInt(70000) else 1, 0, if (r.nextInt(6) == 0) r.nextInt(65536) else 0x0100))
        o.write(nameBytes(r))
        val qt = intArrayOf(1, 28, 64, 65, 5, 255, r.nextInt(65536))[r.nextInt(7)]
        o.write(qt shr 8); o.write(qt); o.write(0); o.write(1)
        if (r.nextInt(3) == 0) { val x = ByteArray(r.nextInt(60)); r.nextBytes(x); o.write(x) }   // EDNS or junk
        var b = o.toByteArray()
        if (r.nextInt(6) == 0) b = b.copyOf(r.nextInt(b.size + 1))
        return b
    }

    @Test fun parsersAgreeWithTheStrictReferenceAndNeverMisbehave() {
        val r = Random(seed); val fails = ArrayList<String>()
        fun f(i: Int, m: String) { if (fails.size < 20) fails.add("seed=$seed case=$i $m") }
        for (i in 0 until cases) {
            val q = query(r)
            val t0 = System.nanoTime()
            try {
                val ref = ref(q)
                val qe = DnsUtil.questionEnd(q)
                if (qe != (ref?.end ?: -1)) f(i, "questionEnd=$qe reference=${ref?.end ?: -1} len=${q.size}")
                val qn = DnsUtil.qname(q)
                val expectName = if (ref != null && !ref.hasDot && ref.name.isNotEmpty()) ref.name else null
                if (qn != expectName) f(i, "qname=$qn reference=$expectName")
                val nd = DnsUtil.nodataFor(q)
                val nx = DnsUtil.nxdomainFor(q) { null }
                for ((label, rep, rcode) in listOf(Triple("nodata", nd, 0x80), Triple("nxdomain", nx, 0x83))) {
                    if (rep == null) continue
                    if (ref == null) f(i, "$label answered a query that is not well-formed")
                    if (rep.size != qe || rep.size > q.size || rep.size < 17) f(i, "$label size ${rep.size} vs question end $qe")
                    if (rep[0] != q[0] || rep[1] != q[1]) f(i, "$label txid")
                    if ((rep[2].toInt() and 0xFF) != 0x81 || (rep[3].toInt() and 0xFF) != rcode) f(i, "$label flags ${rep[2]} ${rep[3]}")
                    if (DnsUtil.u16(rep, 4) != 1 || (6..11).any { rep[it].toInt() != 0 }) f(i, "$label counts")
                    if (!rep.copyOfRange(12, rep.size).contentEquals(q.copyOfRange(12, rep.size))) f(i, "$label question not echoed")
                    if ((q[2].toInt() and 0xF8) != 0) f(i, "$label answered a reply/non-QUERY opcode")
                    if (DnsUtil.u16(q, 4) != 1) f(i, "$label answered QDCOUNT != 1")
                }
                if (nx != null && (ref == null || ref.name !in DohBlock.NAMES)) f(i, "NXDOMAIN for a name that is not a DoH name: ${ref?.name}")
                if (nd != null && nx != null && !DnsTcpAnswer.answer(q, { null }, null).contentEquals(nd)) f(i, "a DoH name asked for HTTPS/SVCB/AAAA: DnsTcpAnswer must answer NODATA first (nodata wins over nxdomain by design)")
            } catch (e: Throwable) { f(i, "threw ${e.javaClass.simpleName} len=${q.size}") }
            if ((System.nanoTime() - t0) / 1_000_000 > com.ytfocus.app.Slow.ms(2000)) f(i, "slow parse")
        }
        assertTrue("DNS parser invariants broken:\n" + fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun everyDohNameInAnyCaseAndWithTrailingJunkIsBlockedUnlessExempt() {
        val r = Random(seed + 1)
        for (i in 0 until cases) {
            val n = doh[r.nextInt(doh.size)]
            val o = ByteArrayOutputStream(); o.write(hdr(r, 1, 0, 0x0100))
            for (l in n.split('.')) { val b = l.toByteArray(); o.write(b.size); o.write(if (r.nextBoolean()) String(b).uppercase().toByteArray() else b) }
            o.write(0); val qt = intArrayOf(1, 28, 5, 16, 65, 255, r.nextInt(65536))[r.nextInt(7)]
            o.write(qt shr 8); o.write(qt); o.write(0); o.write(1)
            repeat(r.nextInt(80)) { o.write(r.nextInt(256)) }
            val q = o.toByteArray()
            val allow: String? = when (r.nextInt(5)) { 0 -> n.uppercase() + "."; 1 -> " $n "; 2 -> doh[r.nextInt(doh.size)]; else -> null }
            val exempt = allow != null && allow.trim().trimEnd('.').lowercase() == n
            val x = DnsUtil.nxdomainFor(q) { allow }
            assertEquals("seed=$seed case=$i name=$n allow=$allow", exempt, x == null)
        }
    }

    @Test fun allowIsNotReadForOtherNamesOrBrokenPackets() {
        val r = Random(seed + 2); var asked = 0
        for (i in 0 until cases) { val q = query(r); val ref = ref(q); asked = 0; DnsUtil.nxdomainFor(q) { asked++; null }; if (asked > 0 && (ref == null || ref.name !in DohBlock.NAMES)) fail("seed=$seed case=$i allow() read for ${ref?.name}") }
    }

    private fun reply(r: Random, ips: List<Int>, an: Int): ByteArray {
        val o = ByteArrayOutputStream(); o.write(hdr(r, 1, an, 0x8180))
        o.write(byteArrayOf(3, 'w'.code.toByte(), 'w'.code.toByte(), 'w'.code.toByte(), 0)); o.write(0); o.write(1); o.write(0); o.write(1)
        for (ip in ips) {
            if (r.nextBoolean()) { o.write(0xC0); o.write(12) } else o.write(byteArrayOf(3, 'w'.code.toByte(), 'w'.code.toByte(), 'w'.code.toByte(), 0))
            o.write(0); o.write(1); o.write(0); o.write(1); val ttl = r.nextInt(1_000_000)
            o.write(ttl ushr 24); o.write(ttl ushr 16); o.write(ttl ushr 8); o.write(ttl); o.write(0); o.write(4)
            o.write(ip ushr 24); o.write(ip ushr 16); o.write(ip ushr 8); o.write(ip)
        }
        return o.toByteArray()
    }

    @Test fun aRecordsExactOnValidRepliesBoundedAndSafeOnDamagedOnes() {
        val r = Random(seed + 3); val fails = ArrayList<String>()
        for (i in 0 until cases) {
            val ips = List(r.nextInt(90)) { r.nextInt() }
            val ok = reply(r, ips, ips.size)
            val got = DnsUtil.aRecords(ok)
            if (got.map { it.first } != ips.take(64)) { if (fails.size < 20) fails.add("seed=$seed case=$i valid reply: got ${got.size} want ${minOf(64, ips.size)}"); continue }
            val b = ok.copyOf(); repeat(1 + r.nextInt(6)) { b[r.nextInt(b.size)] = r.nextInt(256).toByte() }
            val d = if (r.nextInt(3) == 0) b.copyOf(r.nextInt(b.size + 1)) else b
            if (r.nextInt(4) == 0 && d.size > 7) { d[6] = 0xFF.toByte(); d[7] = 0xFF.toByte(); d[4] = 0xFF.toByte(); d[5] = 0xFF.toByte() }   // huge counts
            val t0 = System.nanoTime()
            try { val x = DnsUtil.aRecords(d); if (x.size > 64) fails.add("seed=$seed case=$i ${x.size} records > 64") } catch (e: Throwable) { fails.add("seed=$seed case=$i aRecords threw ${e.javaClass.simpleName}") }
            if ((System.nanoTime() - t0) / 1_000_000 > com.ytfocus.app.Slow.ms(2000)) fails.add("seed=$seed case=$i aRecords slow")
        }
        assertTrue(fails.joinToString("\n"), fails.isEmpty())
    }

    @Test fun dohBlockTableIsExact() {
        assertTrue(DohBlock.isDohName(" DNS.Google. ")); assertFalse(DohBlock.isDohName("dns.google.evil.org")); assertFalse(DohBlock.isDohName("xdns.google")); assertFalse(DohBlock.isDohName(""))
        val ips = listOf(intArrayOf(8, 8, 8, 8), intArrayOf(8, 8, 4, 4), intArrayOf(1, 1, 1, 1), intArrayOf(1, 0, 0, 1), intArrayOf(9, 9, 9, 9), intArrayOf(149, 112, 112, 112), intArrayOf(208, 67, 222, 222), intArrayOf(208, 67, 220, 220))
        fun ip(a: IntArray) = (a[0] shl 24) or (a[1] shl 16) or (a[2] shl 8) or a[3]
        for (a in ips) { assertTrue(DohBlock.refuseTcp(ip(a), 443)); assertFalse("DoT/other ports are not this rule", DohBlock.refuseTcp(ip(a), 853)); assertFalse(DohBlock.refuseTcp(ip(a), 80)) }
        val r = Random(seed + 4); val set = ips.map { ip(it) }.toSet()
        for (i in 0 until cases) { val a = r.nextInt(); assertEquals(a in set, DohBlock.refuseTcp(a, 443)) }
    }

    @Test fun allowThrowingMeansNotBlocked() {
        val r = Random(seed + 5)
        for (i in 0 until 2000) {
            val n = doh[r.nextInt(doh.size)]
            val o = ByteArrayOutputStream(); o.write(hdr(r, 1, 0, 0x0100))
            for (l in n.split('.')) { val b = l.toByteArray(); o.write(b.size); o.write(b) }
            o.write(0); o.write(0); o.write(1); o.write(0); o.write(1)
            val q = o.toByteArray()
            for (ex in listOf<Throwable>(RuntimeException("x"), IllegalStateException(), SecurityException(), StackOverflowError(), OutOfMemoryError())) {
                val x = try { DnsUtil.nxdomainFor(q) { throw ex } } catch (e: Throwable) { fail("allow() threw ${ex.javaClass.simpleName} and it escaped nxdomainFor"); null }
                assertNull("seed=$seed case=$i $n", x)
            }
        }
        /* a name that is not a DoH name never calls allow(), so a throwing allow() does not matter there */
        val o = ByteArrayOutputStream(); o.write(hdr(r, 1, 0, 0x0100)); for (l in "www.example.org".split('.')) { o.write(l.length); o.write(l.toByteArray()) }; o.write(0); o.write(0); o.write(1); o.write(0); o.write(1)
        assertNull(DnsUtil.nxdomainFor(o.toByteArray()) { throw RuntimeException() })
    }
}
