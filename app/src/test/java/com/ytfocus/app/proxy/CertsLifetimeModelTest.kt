package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.util.Random

/* lane/certs-lifetime-oracle. Invariants, checked by a seeded model and by fixed disk cases (no Android, no network):
   (I1) serverContext never returns a context whose leaf is expired or not yet valid at the clock the Certs sees, whose signature does not verify under the CA it holds,
        or that outlives that CA; when the CA itself is past its end the call throws (the connection is then tunnelled, never served with an old leaf).
   (I2) the CA the app loads always has its private key matching its certificate; whatever is on disk (half files, empty, garbage, a key of another CA, expired) is replaced,
        a second load then returns the same CA and says nothing was replaced, and no *.tmp file is left.
   (I3) the PEM file name is YTFocus-CA-<8 hex>.pem, follows the certificate (not the load), and differs between two CAs.
   Clock cases: now, +1 h, -2 h, -3 d, -400 d, +40 d, CA end + 1 d, 2038-01-19 03:14:07 UTC (2^31-1 s) and back. No product gap found by reading; pins. NOT COMPILED, NOT RUN. */
class CertsLifetimeModelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261208L
    private val ops = minOf(com.ytfocus.app.FuzzSize.cases(), 200)
    private val day = 24L * 3600 * 1000

    private fun tmp(): File = File.createTempFile("ytfl", "").let { it.delete(); it.mkdirs(); it }
    private fun gen(nowMs: Long = System.currentTimeMillis(), validityMs: Long = CA_VALIDITY_MS): Pair<File, CaMaterial> {
        val d = tmp(); return d to generateCa(d, File(d, "key.der"), File(d, "cert.der"), nowMs, validityMs)
    }
    private val caA by lazy { gen().second }
    private val caB by lazy { gen().second }
    private fun copyDir(from: File): File { val d = tmp(); from.listFiles()!!.forEach { it.copyTo(File(d, it.name)) }; return d }
    private val base by lazy { gen().first }

    private fun assertCaOk(m: CaMaterial) {
        assertTrue("key matches cert", keyMatchesCert(m.key, m.cert))
        assertTrue("CN prefix", m.cert.subjectX500Principal.name.startsWith("CN=YTFocus CA "))
        assertTrue("name constraints", hasNameConstraints(m.cert))
    }

    /* ---------- I1: the model ---------- */

    @Test fun seededClockAndCaRotationNeverServeAnInvalidLeaf() {
        val r = Random(seed)
        val real = System.currentTimeMillis()
        val y2038 = 2_147_483_647_000L
        var now = real
        var cur = caA
        val certs = Certs(caA, clock = { now }, maxHosts = 4, source = { cur })
        val hosts = listOf("www.youtube.com", "m.youtube.com", "music.youtube.com", "i.youtube.com", "studio.youtube.com", "YOUTUBE.com.", "xn--80ak6aa92e.youtube.com")
        var served = 0; var refused = 0
        repeat(ops) { i ->
            when (r.nextInt(4)) {
                0 -> now = when (r.nextInt(9)) {
                    0 -> now; 1 -> now + 3_600_000L; 2 -> now - 2 * 3_600_000L; 3 -> now - 3 * day; 4 -> now - 400 * day
                    5 -> now + 40 * day; 6 -> cur.cert.notAfter.time + day; 7 -> y2038; else -> real
                }
                1 -> cur = if (cur === caA) caB else caA
                else -> {
                    val h = hosts[r.nextInt(hosts.size)]
                    val caEnded = cur.cert.notAfter.time <= now
                    val ok = try { certs.serverContext(h); true } catch (e: Exception) { false }
                    if (!ok) {
                        refused++
                        assertTrue("op $i: refused for $h but the CA is still valid (now=$now, caEnd=${cur.cert.notAfter.time})", caEnded)
                    } else {
                        served++
                        assertFalse("op $i: served $h with a CA past its end", caEnded)
                        val leaf = certs.leafFor(h)!!
                        assertTrue("op $i: leaf expired (end=${leaf.notAfter.time} now=$now)", leaf.notAfter.time > now)
                        assertTrue("op $i: leaf not yet valid (start=${leaf.notBefore.time} now=$now)", leaf.notBefore.time <= now)
                        assertTrue("op $i: leaf outlives the CA", leaf.notAfter.time <= certs.caCert.notAfter.time)
                        assertArrayEquals("op $i: Certs holds the current CA", cur.cert.encoded, certs.caCert.encoded)
                        leaf.verify(certs.caCert.publicKey)
                        assertTrue("op $i: the CA key matches", keyMatchesCert(cur.key, cur.cert))
                        assertTrue("cache bounded", certs.cachedCount() <= 4)
                    }
                }
            }
        }
        assertTrue("model exercised serving ($served) and refusing ($refused)", served > 0)
    }

    @Test fun clockInYear2038WithTheCaValidIsServedAndWithTheCaExpiredIsRefused() {
        val y2038 = 2_147_483_647_000L
        val (_, longCa) = gen(nowMs = y2038 - 100 * day)
        val ok = Certs(longCa, clock = { y2038 })
        ok.serverContext("www.youtube.com")
        val leaf = ok.leafFor("www.youtube.com")!!
        assertTrue(leaf.notBefore.time <= y2038 && leaf.notAfter.time > y2038)
        leaf.verify(longCa.cert.publicKey)
        val late = Certs(caA, clock = { y2038 })
        try { late.serverContext("www.youtube.com"); fail("CA ended long before 2038") } catch (e: Exception) { /* expected */ }
        assertNull(late.leafFor("www.youtube.com"))
    }

    /* ---------- I2: disk ---------- */

    private fun load(d: File) = loadOrGenerateCaReport(d)
    private fun assertStableAfter(d: File, first: CaLoad) {
        assertCaOk(first.material)
        val second = load(d)
        assertFalse("second load replaces nothing", second.replacedExisting)
        assertArrayEquals("second load returns the same CA", first.material.cert.encoded, second.material.cert.encoded)
        assertTrue("files agree with the loaded CA", parseCa(File(d, "key.der").readBytes(), File(d, "cert.der").readBytes())!!.cert.encoded.contentEquals(first.material.cert.encoded))
        assertEquals("no tmp file left", emptyList<String>(), d.list()!!.filter { it.endsWith(".tmp") })
    }

    @Test fun anIntactPairIsKept() {
        val d = copyDir(base); val before = File(d, "cert.der").readBytes()
        val l = load(d)
        assertFalse(l.replacedExisting); assertArrayEquals(before, l.material.cert.encoded); assertStableAfter(d, l)
    }

    @Test fun firstRunInAnEmptyDirectoryIsNotAReplacement() {
        val d = tmp(); val l = load(d)
        assertFalse(l.replacedExisting); assertStableAfter(d, l)
    }

    @Test fun everyKindOfDamagedPairIsReplacedAndSaidSo() {
        val k = File(base, "key.der").readBytes(); val c = File(base, "cert.der").readBytes()
        val other = gen().second
        val expiredDir = gen(nowMs = System.currentTimeMillis() - 5 * day, validityMs = day).first
        val cases = ArrayList<Pair<String, (File) -> Unit>>()
        fun case(name: String, damage: (File) -> Unit) { cases.add(Pair(name, damage)) }
        case("cert truncated to half") { d -> File(d, "cert.der").writeBytes(c.copyOf(c.size / 2)) }
        case("key truncated to half") { d -> File(d, "key.der").writeBytes(k.copyOf(k.size / 2)) }
        case("both empty") { d -> File(d, "key.der").writeBytes(ByteArray(0)); File(d, "cert.der").writeBytes(ByteArray(0)) }
        case("key missing") { d -> File(d, "key.der").delete() }
        case("cert missing") { d -> File(d, "cert.der").delete() }
        case("key of another CA") { d -> File(d, "key.der").writeBytes(other.key.encoded) }
        case("garbage") { d -> File(d, "key.der").writeBytes("not a key".toByteArray()); File(d, "cert.der").writeBytes("not a cert".toByteArray()) }
        case("cert is the key bytes") { d -> File(d, "cert.der").writeBytes(k) }
        case("expired CA pair") { d -> File(expiredDir, "key.der").copyTo(File(d, "key.der"), true); File(expiredDir, "cert.der").copyTo(File(d, "cert.der"), true) }
        for ((name, damage) in cases) {
            val d = copyDir(base); damage(d)
            val l = load(d)
            assertTrue("$name: replacement is reported", l.replacedExisting)
            assertFalse("$name: the old CA is not kept", l.material.cert.encoded.contentEquals(c))
            assertStableAfter(d, l)
        }
    }

    @Test fun aCaMadeWithAClockAheadIsKeptNotReplaced() {
        val (d, ahead) = gen(nowMs = System.currentTimeMillis() + 10 * day)
        val l = load(d)
        assertFalse("only the end date decides (CertsSkewTest)", l.replacedExisting)
        assertArrayEquals(ahead.cert.encoded, l.material.cert.encoded)
    }

    @Test fun seededByteFlipsAlwaysEndInAValidStablePair() {
        val r = Random(seed)
        val k = File(base, "key.der").readBytes(); val c = File(base, "cert.der").readBytes()
        repeat(minOf(ops, 60)) { i ->
            val d = copyDir(base)
            val kb = k.copyOf(); val cb = c.copyOf()
            val which = r.nextInt(3)
            if (which != 1) { val at = r.nextInt(cb.size); cb[at] = (cb[at].toInt() xor (1 shl r.nextInt(8))).toByte() }
            if (which != 0) { val at = r.nextInt(kb.size); kb[at] = (kb[at].toInt() xor (1 shl r.nextInt(8))).toByte() }
            File(d, "cert.der").writeBytes(cb); File(d, "key.der").writeBytes(kb)
            val l = try { load(d) } catch (e: Exception) { fail("case $i: load threw ${e.javaClass.simpleName}: ${e.message}"); return }
            assertStableAfter(d, l)
        }
    }

    /* ---------- I3: the PEM file name ---------- */

    @Test fun pemFileNameFollowsTheCertificate() {
        val re = Regex("YTFocus-CA-[0-9a-f]{8}\\.pem")
        val a = CaInstall.fileName(caA.cert); val b = CaInstall.fileName(caB.cert)
        assertTrue(a, re.matches(a)); assertTrue(b, re.matches(b))
        assertNotEquals("two CAs, two names", a, b)
        val d = copyDir(base)
        val n1 = CaInstall.fileName(load(d).material.cert); val n2 = CaInstall.fileName(load(d).material.cert)
        assertEquals("a reload keeps the name", n1, n2)
        assertEquals("a failing CA load falls back to the generic name", "YTFocus-CA.pem", CaInstall.fileNameOrGeneric { throw java.io.IOException("disk") })
    }
}
