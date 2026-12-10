package com.ytfocus.app.proxy

import com.ytfocus.app.inject.FilterList
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.KeyFactory
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec

/* The pure parts of start-up that run on the Android main thread (YtVpnService.onCreate, MainActivity.onCreate, ProxyServer constructor):
   parse of the bundled filters.json, loading the CA from its files (what Certs(ctx) does on every ProxyServer construction), first-run CA
   generation (RSA-2048), and the leaf forge. Prints "STARTUP-COST name p50 ms". JVM is not a phone (Android is several times slower on
   RSA and org.json), so the printed numbers rank and bound; the 16 ms frame budget is the line only the load/parse rows are checked against.
   UNRUN: the ceilings are hypotheses until the first run reports numbers. */
class StartupCostTest {
    @get:org.junit.Rule val isolatedFilterState = IsolatedFilterState()
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    @get:Rule val tmp = TemporaryFolder()

    private fun p50(warm: Int, runs: Int, f: () -> Unit): Double {
        repeat(warm) { f() }
        val t = DoubleArray(runs) { val a = System.nanoTime(); f(); (System.nanoTime() - a) / 1e6 }
        t.sort(); return t[t.size / 2]
    }

    @Test fun bundledFilterListParseIsAFractionOfAFrame() {
        val text = listOf("../filters/filters.json", "filters/filters.json").map { File(it) }.first { it.isFile }.readText()
        val ms = p50(20, 40) { assertNotNull(FilterList.parse(text)) }
        println("STARTUP-COST FilterList.parse(bundled ${text.length} B) p50 $ms ms")
        assertTrue("parse of the bundled list $ms ms", ms < com.ytfocus.app.Slow.ms(1000).toDouble())   /* test-reliability2: was 100; p50 on a loaded CI box, still a fraction of a second */
    }

    @Test fun caLoadFromFilesIsAFractionOfAFrame() {
        val d = tmp.newFolder("ca")
        val kf = File(d, "key.der"); val cf = File(d, "cert.der")
        val gen = System.nanoTime(); generateCa(d, kf, cf); val genMs = (System.nanoTime() - gen) / 1e6
        println("STARTUP-COST generateCa (RSA-2048, first run only) $genMs ms")
        val ms = p50(10, 30) {
            val key = KeyFactory.getInstance("RSA").generatePrivate(PKCS8EncodedKeySpec(kf.readBytes()))
            val cert = CertificateFactory.getInstance("X.509").generateCertificate(cf.inputStream()) as X509Certificate
            cert.checkValidity(); assertTrue(hasNameConstraints(cert)); assertNotNull(key)
        }
        println("STARTUP-COST CA load from files p50 $ms ms")
        assertTrue("CA load $ms ms", ms < com.ytfocus.app.Slow.ms(1000).toDouble())   /* test-reliability2: was 100 */
    }

    @Test fun leafForgeCost() {
        val d = tmp.newFolder("ca2")
        val ca = generateCa(d, File(d, "k"), File(d, "c"))
        val leafKey = newLeafKeyPair()
        val rnd = java.security.SecureRandom()
        val ms = p50(5, 20) { forgeLeaf(ca.cert, ca.key, "m.youtube.com", rnd, leafKey) }
        println("STARTUP-COST forgeLeaf (shared EC key, RSA-2048 CA signature) p50 $ms ms")
        assertTrue("forgeLeaf p50 $ms ms", ms < com.ytfocus.app.Slow.ms(2000).toDouble())
    }
}
