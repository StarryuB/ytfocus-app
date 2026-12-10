package com.ytfocus.app.proxy

import com.ytfocus.app.inject.FilterConfig
import org.bouncycastle.asn1.ASN1OctetString
import org.bouncycastle.asn1.x509.AuthorityKeyIdentifier
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Random
import javax.net.ssl.*

/* lane/mitm-tls-oracle. Forged-leaf and handshake rules written from RFC 5280 (4.1.2.2 serial, 4.2.1.1 AKI, 4.2.1.2 SKI, 4.2.1.3 KU, 4.2.1.9 BC, 4.2.1.10 NC, 4.2.1.12 EKU),
   RFC 6125 (dNSName SAN, no CN reliance, no IP in dNSName) and RFC 7301 (ALPN: no ALPN answer means HTTP/1.1; the relay only speaks HTTP/1.1).
   Seed fixed, cases from FuzzSize. NOT COMPILED, NOT RUN. */
class MitmTlsOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val seed = System.getProperty("ytf.fuzz.seed")?.toLong() ?: 20261207L
    private val cases = com.ytfocus.app.FuzzSize.cases()
    private val ca: CaMaterial by lazy { val d = File.createTempFile("ytfca", "").let { it.delete(); it.mkdirs(); it }; generateCa(d, File(d, "k"), File(d, "c")) }
    private val serverAuth = "1.3.6.1.5.5.7.3.1"
    private val src: String by lazy { File("src/main/java/com/ytfocus/app/proxy/MitmSession.kt").readText() }

    private fun norm(h: String) = h.trim().lowercase(java.util.Locale.ROOT).trimEnd('.')
    private fun san(c: X509Certificate): List<Pair<Int, String>> = (c.subjectAlternativeNames ?: emptyList()).map { (it[0] as Int) to it[1].toString() }
    private fun permitted(host: String): Boolean {
        val nc = NameConstraints.getInstance(ASN1OctetString.getInstance(ca.cert.getExtensionValue("2.5.29.30")).octets)
        val v = org.bouncycastle.jce.provider.PKIXNameConstraintValidator()
        v.intersectPermittedSubtree(nc.permittedSubtrees)
        return try { v.checkPermitted(GeneralName(GeneralName.dNSName, host)); true } catch (e: Exception) { false }
    }
    private fun hostFrom(r: Random): String {
        val labels = listOf("www", "m", "music", "i", "xn--80ak6aa92e", "a-b", "r1---sn-abc_d", "0", "yt3", "studio", "x".repeat(63))
        val sub = (0 until r.nextInt(3)).joinToString("") { labels[r.nextInt(labels.size)] + "." }
        var h = sub + "youtube.com"
        if (r.nextInt(3) == 0) h = h.uppercase()
        if (r.nextInt(4) == 0) h += "."
        return h
    }

    /* ---- pins: the current behaviour is right, these must PASS on RED and stay so ---- */

    @Test fun seededLeafIdentityAgainstTheRfcOracle() {
        val certs = Certs(ca)
        val r = Random(seed)
        val serials = HashSet<BigInteger>()
        /* Certs keeps a bounded access-order LRU (MAX_LEAF_CONTEXTS): a repeat still inside the window is served the cached
           leaf (same serial); a repeat evicted meanwhile is re-forged with a fresh, still unique serial - mirror the window */
        val byHost = object : LinkedHashMap<String, BigInteger>(16, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BigInteger>?): Boolean = size > MAX_LEAF_CONTEXTS
        }
        val now = System.currentTimeMillis()
        repeat(cases) { i ->
            val host = hostFrom(r)
            certs.serverContext(host)
            val leaf = certs.leafFor(host)!!
            val want = norm(host)
            assertEquals("case $i SAN of $host", listOf(GeneralName.dNSName to want), san(leaf))
            assertFalse("a dNSName never carries an IP literal", want.matches(Regex("[0-9.]+")))
            assertEquals(ca.cert.subjectX500Principal, leaf.issuerX500Principal)
            leaf.verify(ca.cert.publicKey)
            assertTrue("serial positive and at most 20 octets", leaf.serialNumber.signum() > 0 && leaf.serialNumber.toByteArray().size <= 20)
            val k = norm(host)
            val prevSerial = byHost[k]   /* the get refreshes the entry's access order, like the cache hit does */
            if (prevSerial == null) { assertTrue("case $i serial unique", serials.add(leaf.serialNumber)); byHost[k] = leaf.serialNumber }
            else assertEquals("case $i a repeated host inside the cache window keeps its cached leaf", prevSerial, leaf.serialNumber)
            assertTrue("notBefore at least 23 h back (clock skew)", leaf.notBefore.time <= now - 23L * 3600_000)
            assertTrue("valid now", leaf.notBefore.time <= now && leaf.notAfter.time > now)
            assertTrue("lifetime within the 398 day browser limit", leaf.notAfter.time - leaf.notBefore.time <= 399L * 86_400_000)
            assertTrue("leaf does not outlive the CA", leaf.notAfter.time <= ca.cert.notAfter.time)
            assertTrue("signature is SHA-256 or better", leaf.sigAlgName.uppercase().startsWith("SHA256") || leaf.sigAlgName.uppercase().startsWith("SHA384") || leaf.sigAlgName.uppercase().startsWith("SHA512"))
            assertTrue("CA name constraints permit $want", permitted(want))
        }
    }

    @Test fun seededWhichHostsGetDecrypted() {
        val r = Random(seed + 1)
        val pool = listOf("youtube.com", "m.youtube.com", "YouTube.COM", "youtube.com.", "www.youtube.com.", "xn--abc.youtube.com", "1.2.3.4", "[::1]", "::1", "youtube.com.evil.com", "evilyoutube.com", "notyoutube.com",
            "youtube.com\u0000.evil.com", "yo\u00fctube.com", "b\u00fccher.youtube.com", "a b.youtube.com", "a..youtube.com", ".youtube.com", "youtube.com..", "", ".", "googlevideo.com", "play.google.com", "youtube.com:443", "a/b.youtube.com", "*.youtube.com", "a@youtube.com", "a,b.youtube.com", "a=b.youtube.com", "a+b.youtube.com")
        fun ref(h: String): Boolean {
            val x = h.lowercase().removeSuffix(".")
            if (x.isEmpty() || x.length > 253) return false
            val labels = x.split('.')
            if (labels.any { l -> l.isEmpty() || !l.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' } }) return false
            return x == "youtube.com" || x.endsWith(".youtube.com")
        }
        for (h in pool) assertEquals("[$h]", ref(h), FilterConfig.isTarget(h))
        repeat(cases) { i ->
            val a = pool[r.nextInt(pool.size)]; val b = pool[r.nextInt(pool.size)]
            val h = when (r.nextInt(3)) { 0 -> a; 1 -> b + "." + a; else -> a + b }
            assertEquals("case $i [$h]", ref(h), FilterConfig.isTarget(h))
        }
    }

    @Test fun noAlpnIsAnsweredSoTheBrowserFallsBackToHttp11() {
        val ctx = Certs(ca).serverContext("m.youtube.com")
        val trustAll = object : X509TrustManager {
            override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
            override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        val cctx = SSLContext.getInstance("TLS").apply { init(null, arrayOf<TrustManager>(trustAll), SecureRandom()) }
        var srvProto: String? = "unset"; var srvErr: Throwable? = null
        ServerSocket(0, 1, InetAddress.getLoopbackAddress()).use { ss ->
            val t = Thread {
                try {
                    val raw = ss.accept()
                    val s = ctx.socketFactory.createSocket(raw, "m.youtube.com", 443, false) as SSLSocket
                    s.useClientMode = false
                    s.soTimeout = 10_000
                    try { s.startHandshake(); srvProto = s.applicationProtocol } finally { s.close() }
                } catch (e: Throwable) { srvErr = e }
            }
            t.isDaemon = true; t.start()
            val c = cctx.socketFactory.createSocket(InetAddress.getLoopbackAddress(), ss.localPort) as SSLSocket
            c.soTimeout = 10_000
            val p = c.sslParameters
            p.applicationProtocols = arrayOf("h2", "http/1.1")
            p.serverNames = listOf(SNIHostName("m.youtube.com"))
            c.sslParameters = p
            c.use { it.startHandshake(); assertTrue("client sees no h2: ${it.applicationProtocol}", it.applicationProtocol.isNullOrEmpty()) }
            t.join(10_000)
        }
        assertNull("server side failed: $srvErr", srvErr)
        assertTrue("server negotiated no ALPN: [$srvProto]", srvProto.isNullOrEmpty())
    }

    /* ---- RED: the gaps ---- */

    @Test fun leafCarriesTheEndEntityExtensionsRfc5280Expects() {
        val certs = Certs(ca)
        val caKeyId = JcaX509ExtensionUtils().createSubjectKeyIdentifier(ca.cert.publicKey).keyIdentifier
        for (h in listOf("m.youtube.com", "WWW.YouTube.com.", "youtube.com")) {
            certs.serverContext(h)
            val l = certs.leafFor(h)!!
            assertEquals("$h: basicConstraints CA:false present", -1, l.basicConstraints)
            assertTrue("$h: basicConstraints critical", l.criticalExtensionOIDs?.contains("2.5.29.19") == true)
            val ku = l.keyUsage
            assertNotNull("$h: keyUsage present", ku)
            assertTrue("$h: digitalSignature (ECDSA leaf)", ku!![0])
            assertFalse("$h: no keyCertSign", ku[5]); assertFalse("$h: no cRLSign", ku[6])
            assertTrue("$h: EKU serverAuth", l.extendedKeyUsage?.contains(serverAuth) == true)
            val akiExt = l.getExtensionValue("2.5.29.35")
            assertNotNull("$h: authorityKeyIdentifier (RFC 5280 4.2.1.1 MUST for non-self-signed)", akiExt)
            assertArrayEquals("$h: AKI keyid is the CA key hash", caKeyId, AuthorityKeyIdentifier.getInstance(ASN1OctetString.getInstance(akiExt).octets).keyIdentifier)
        }
    }

    @Test fun caIsAnIssuerOnlyForLeavesAndCarriesAKeyId() {
        val c = ca.cert
        assertEquals("pathLenConstraint 0: it cannot sign another CA", 0, c.basicConstraints)
        assertTrue("SKI present (RFC 5280 4.2.1.2 MUST for a CA)", c.getExtensionValue("2.5.29.14") != null)
        val ku = c.keyUsage!!
        assertTrue(ku[5]); assertFalse("a CA key never signs TLS handshakes", ku[0])
        assertTrue("name constraints stay critical", hasNameConstraints(c))
    }

    @Test fun seededProtocolSelectionOnlyKeepsTls12And13() {
        val r = Random(seed + 2)
        val all = listOf("SSLv2Hello", "SSLv3", "TLSv1", "TLSv1.1", "TLSv1.2", "TLSv1.3")
        repeat(cases) { i ->
            val supported = all.filter { r.nextBoolean() || it == "TLSv1.2" }.toTypedArray()
            val want = supported.filter { it == "TLSv1.2" || it == "TLSv1.3" }
            assertEquals("case $i from ${supported.toList()}", want, mitmProtocols(supported).toList())
        }
        try { mitmProtocols(arrayOf("SSLv3", "TLSv1", "TLSv1.1")); fail("no modern protocol: refuse, never fall back to an old one") } catch (e: javax.net.ssl.SSLException) { }
    }

    @Test fun mitmServeAppliesTheProtocolFloorBeforeTheHandshake() {
        val a = src.indexOf("ssl.useClientMode = false")
        val p = src.indexOf("mitmProtocols(ssl.supportedProtocols)")
        val h = src.indexOf("handshakeOrThrow(ssl)")
        assertTrue(a > 0 && h > 0)
        assertTrue("protocol floor must be set between useClientMode and the handshake", p in a until h)
    }
}
