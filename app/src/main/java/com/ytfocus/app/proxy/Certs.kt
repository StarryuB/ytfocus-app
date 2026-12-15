package com.ytfocus.app.proxy

import android.content.Context
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.BasicConstraints
import org.bouncycastle.asn1.x509.GeneralSubtree
import org.bouncycastle.asn1.x509.NameConstraints
import org.bouncycastle.asn1.x509.Extension
import org.bouncycastle.asn1.x509.GeneralName
import org.bouncycastle.asn1.x509.GeneralNames
import org.bouncycastle.asn1.x509.KeyUsage
import org.bouncycastle.asn1.x509.ExtendedKeyUsage
import org.bouncycastle.asn1.x509.KeyPurposeId
import org.bouncycastle.cert.jcajce.JcaX509ExtensionUtils
import org.bouncycastle.cert.jcajce.JcaX509CertificateConverter
import org.bouncycastle.cert.jcajce.JcaX509v3CertificateBuilder
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder
import java.io.File
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.spec.PKCS8EncodedKeySpec
import java.util.Date
import javax.net.ssl.KeyManagerFactory
import javax.net.ssl.SSLContext

/** Backdate certs by a day so a phone clock that runs behind does not see them as not yet valid. */
internal const val CERT_BACKDATE_MS = 24L * 3600 * 1000
internal fun certNotBefore(nowMs: Long): Long = nowMs - CERT_BACKDATE_MS

internal const val LEAF_VALIDITY_MS = 90L * 24 * 3600 * 1000
internal const val LEAF_REFRESH_BEFORE_MS = 7L * 24 * 3600 * 1000
internal const val MAX_LEAF_CONTEXTS = 64

internal class CaMaterial(val cert: X509Certificate, val key: PrivateKey)

private val caLock = Any()
@Volatile private var caCache: CaMaterial? = null

private const val CA_CN_PREFIX = "CN=YTFocus CA "
internal const val CA_PERMITTED_DNS = "youtube.com"
private const val NAME_CONSTRAINTS_OID = "2.5.29.30"

/** True for a CA made by this version: carries the critical name-constraints extension. */
internal fun hasNameConstraints(c: X509Certificate): Boolean =
    c.criticalExtensionOIDs?.contains(NAME_CONSTRAINTS_OID) == true

internal const val CA_VALIDITY_MS = 730L * 24 * 3600 * 1000

internal fun generateCa(dir: File, keyFile: File, certFile: File, nowMs: Long = System.currentTimeMillis(), validityMs: Long = CA_VALIDITY_MS): CaMaterial {
    val rnd = SecureRandom()
    val suffix = ByteArray(4).also { rnd.nextBytes(it) }
        .joinToString("") { "%02x".format(it) }
    val kp = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.genKeyPair()
    val now = Date(nowMs)
    val name = X500Name(CA_CN_PREFIX + suffix)
    val cert = JcaX509v3CertificateBuilder(
        name, BigInteger(128, rnd),
        Date(certNotBefore(now.time)), Date(now.time + validityMs),
        name, kp.public
    ).apply {
        /* pathLen 0: the CA signs leaves only, never another CA (RFC 5280 4.2.1.9); SKI is a MUST for a CA (4.2.1.2) */
        addExtension(Extension.basicConstraints, true, BasicConstraints(0))
        addExtension(Extension.subjectKeyIdentifier, false, JcaX509ExtensionUtils().createSubjectKeyIdentifier(kp.public))
        addExtension(Extension.keyUsage, true,
            KeyUsage(KeyUsage.keyCertSign or KeyUsage.cRLSign))
        /* The CA can only vouch for youtube.com and its subdomains, so a leaked
           key cannot be used to impersonate banks or mail sites. */
        addExtension(Extension.nameConstraints, true,
            NameConstraints(arrayOf(GeneralSubtree(GeneralName(GeneralName.dNSName, CA_PERMITTED_DNS))), null))
    }.build(JcaContentSignerBuilder("SHA256withRSA").build(kp.private))
        .let { JcaX509CertificateConverter().getCertificate(it) }
    val tmpK = File(dir, "key.tmp")
    val tmpC = File(dir, "cert.tmp")
    try { tmpK.writeBytes(kp.private.encoded); tmpC.writeBytes(cert.encoded) }
    catch (e: Throwable) { tmpK.delete(); tmpC.delete(); throw e }   /* no half-written private key left in the directory */
    if (!tmpK.renameTo(keyFile)) { tmpK.delete(); tmpC.delete(); throw java.io.IOException("CA key could not be written") }
    if (!tmpC.renameTo(certFile)) { tmpC.delete(); keyFile.delete(); throw java.io.IOException("CA cert could not be written") }
    return CaMaterial(cert, kp.private)
}

/**
 * Per-install CA: generated on this device at first run, kept in app-private
 * storage. The key never leaves the device and is not bundled with the app.
 * The CN carries a random suffix so each install's CA is globally distinct.
 */
private fun caMaterial(ctx: Context): CaMaterial {
    caCache?.let { if (it.cert.notAfter.time > System.currentTimeMillis()) return it }
    synchronized(caLock) {
        /* an expired CA kept in memory by a long-running process is re-read: loadOrGenerateCa replaces it */
        caCache?.let { if (it.cert.notAfter.time > System.currentTimeMillis()) return it }
        val dir = File(ctx.applicationContext.filesDir, "ca").apply { mkdirs() }
        val load = loadOrGenerateCaReport(dir)
        val m = load.material
        if (load.replacedExisting) reopenSetup(ctx.applicationContext)
        if (load.replacedExisting) runCatching { com.ytfocus.app.vpn.StopAlert.showCaReplaced(ctx.applicationContext) }   /* nobody may have the app open: the new CA is not in the store yet */
        caCache = m
        return m
    }
}

/** The user's installed copy of the old CA is stale: show the wizard at the CA step on the next app open (flag read by SetupScreen.isSetupDone). */
internal fun reopenSetup(ctx: Context) {
    val p = ctx.getSharedPreferences("ytf_setup", Context.MODE_PRIVATE)
    p.edit().putBoolean("done", setupDoneAfterCaLoad(com.ytfocus.app.vpn.SafePrefs.bool(p, "done", false), true)).commit()
}

/** True when [key] signs data that [cert]'s public key verifies. */
internal fun keyMatchesCert(key: PrivateKey, cert: X509Certificate): Boolean = runCatching {
    val msg = ByteArray(16) { it.toByte() }
    val sig = java.security.Signature.getInstance("SHA256withRSA").apply { initSign(key); update(msg) }.sign()
    java.security.Signature.getInstance("SHA256withRSA").apply { initVerify(cert.publicKey); update(msg) }.verify(sig)
}.getOrDefault(false)

/** Loads the CA from [dir], or makes a new one when the files are missing, damaged, expired or from an older version. */
/** Parses the stored pair; null (recorded) when it is not a valid CA of this app. Throws on anything unexpected, the caller decides. */
internal fun parseCa(keyBytes: ByteArray, certBytes: ByteArray): CaMaterial? = parseCaAt(keyBytes, certBytes, System.currentTimeMillis())

internal fun parseCaAt(keyBytes: ByteArray, certBytes: ByteArray, nowMs: Long): CaMaterial? {
    val key = KeyFactory.getInstance("RSA")
        .generatePrivate(PKCS8EncodedKeySpec(keyBytes))
    val cert = CertificateFactory.getInstance("X.509")
        .generateCertificate(certBytes.inputStream()) as X509Certificate
    /* only the end date decides: a clock that is behind (RTC reset before network time arrives) must not throw away the CA the user installed;
       with the clock right again the same CA works, a new one would need a reinstall */
    cert.checkValidity(Date(maxOf(nowMs, cert.notBefore.time)))
    if (cert.subjectX500Principal.name.startsWith(CA_CN_PREFIX) && hasNameConstraints(cert) && keyMatchesCert(key, cert)) return CaMaterial(cert, key)
    SwallowLog.w("loadOrGenerateCa", IllegalStateException("CA rejected: prefix/constraints/key mismatch"))
    return null
}

/** [material] plus whether an existing CA on disk had to be thrown away (older version, expired, damaged): the copy the user installed then no longer matches. */
internal class CaLoad(val material: CaMaterial, val replacedExisting: Boolean)

/** Setup stays done unless an existing CA was replaced; a first run (nothing on disk) never counts. */
internal fun setupDoneAfterCaLoad(done: Boolean, replacedExisting: Boolean): Boolean = done && !replacedExisting

internal fun loadOrGenerateCa(dir: File, parse: (ByteArray, ByteArray) -> CaMaterial? = ::parseCa): CaMaterial = loadOrGenerateCaReport(dir, parse).material

internal fun loadOrGenerateCaReport(dir: File, parse: (ByteArray, ByteArray) -> CaMaterial? = ::parseCa): CaLoad {
    dir.mkdirs()
    val keyFile = File(dir, "key.der")
    val certFile = File(dir, "cert.der")
    val existed = keyFile.exists() || certFile.exists()
    var replaced = false
    var m: CaMaterial? = null
    val before = SwallowLog.count()
    if (keyFile.exists() && certFile.exists()) {
        /* a read error (IOException) is temporary: keep the files and fail. Only content that parses badly is replaced. */
        val keyBytes = keyFile.readBytes()
        val certBytes = certFile.readBytes()
        try { m = parse(keyBytes, certBytes) }
        catch (e: OutOfMemoryError) { throw e }   /* says nothing about the stored CA: keep it */
        catch (e: Throwable) { SwallowLog.w("loadOrGenerateCa", e) }   /* incl. NoClassDefFoundError, ExceptionInInitializerError: the stored CA is unusable */
    }
    if (m == null) {
        /* one file left without the other (or a damaged pair not yet recorded above): the CA is being replaced, say so */
        if ((keyFile.exists() || certFile.exists()) && SwallowLog.count() == before) SwallowLog.w("loadOrGenerateCa", IllegalStateException("CA files incomplete, replacing"))
        replaced = existed
        /* the old files stay until generateCa renames the new ones over them: a failure (disk full, killed process) in between leaves them, so the next start still knows a CA was replaced and reopens the wizard */
        m = generateCa(dir, keyFile, certFile)
    }
    return CaLoad(m!!, replaced)
}

/** Most leaf contexts kept in memory (least recently used leave first). */
internal const val MAX_CONTEXTS = 256

/** Forges per-host leaf certificates signed by this install's own CA. */
class Certs internal constructor(material: CaMaterial, private val clock: () -> Long = System::currentTimeMillis, private val maxHosts: Int = MAX_LEAF_CONTEXTS, private val source: (() -> CaMaterial)? = null) {
    constructor(ctx: Context) : this(caMaterial(ctx), source = { caMaterial(ctx) })
    /** Leaf certs forged so far (a cached host must not be forged again). */
    internal val forgedCount = java.util.concurrent.atomic.AtomicInteger()

    @Volatile var caCert: X509Certificate = material.cert
        private set
    @Volatile private var caKey: PrivateKey = material.key
    /* host -> forged context, least recently used first. The host comes from the CONNECT line, so the map is bounded (maxHosts). */
    private class Leaf(val ctx: SSLContext, val cert: X509Certificate)
    private val contexts = object : LinkedHashMap<String, Leaf>(16, 0.75f, true) {}
    private val lock: Any = contexts
    private val serial = SecureRandom()
    /* One leaf key per install (EC P-256), reused for every host: a key per host would cost a key generation on each first visit;
       each host still gets its own cert, serial and signature from the name-constrained CA (the signature is the CA's RSA-2048 private-key operation). */
    private val leafKey: java.security.KeyPair by lazy { newLeafKeyPair() }

    /** A new CA (the old one expired) drops every cached context: they were signed by the old key. */
    @Synchronized internal fun syncCa() {
        val m = source?.invoke() ?: return
        if (m.cert !== caCert && !m.cert.encoded.contentEquals(caCert.encoded)) {
            caCert = m.cert; caKey = m.key
            synchronized(contexts) { contexts.clear() }
            CaTrustState.onCaInstalled()   /* rejections judged against the old CA are stale: end every pause now */
        }
    }

    private fun key(host: String) = host.trim().lowercase(java.util.Locale.ROOT).trimEnd('.')

    /** The leaf in use for [host], or null when none is cached (a lookup refreshes its place in the LRU order). */
    internal fun leafFor(host: String): X509Certificate? = synchronized(lock) { contexts[key(host)]?.cert }
    internal fun cachedCount(): Int = synchronized(lock) { contexts.size }
    internal fun contextCount(): Int = cachedCount()

    /** A leaf with less than this left is forged again (unless the CA's own end date is what limits it). */
    private fun stale(l: Leaf, now: Long): Boolean =
        l.cert.notAfter.time <= now ||   /* a leaf past its end is never served, whatever ended it (a short CA caps the leaf at the CA's end) */
        (l.cert.notAfter.time - now < LEAF_REFRESH_BEFORE_MS && l.cert.notAfter.time < caCert.notAfter.time) ||
            l.cert.notBefore.time > now   /* the device clock went back by more than the 1 day backdate since this leaf was forged: the browser sees it as not yet valid */

    fun serverContext(host: String): SSLContext {
        syncCa()
        val k = key(host)
        synchronized(lock) {
            val now = clock()
            contexts[k]?.let { if (!stale(it, now)) return it.ctx }
            val l = build(k, now)   /* a failed forge throws before anything is stored */
            contexts[k] = l
            while (contexts.size > maxHosts) { val it = contexts.entries.iterator(); it.next(); it.remove() }
            return l.ctx
        }
    }

    /** Forge the key and the leaf contexts for [hosts] now (background at VPN start), so the first visit does not pay for them. */
    fun prewarm(hosts: List<String>) { for (h in hosts) runCatching { serverContext(h) } }

    private fun build(host: String, nowMs: Long): Leaf {
        forgedCount.incrementAndGet()
        val t0 = System.nanoTime()
        val (kpriv, leaf) = forgeLeaf(caCert, caKey, host, serial, leafKey, nowMs)
        val ks = KeyStore.getInstance(KeyStore.getDefaultType()).apply {
            load(null)
            setKeyEntry("leaf", kpriv, null, arrayOf(leaf, caCert))
        }
        val kmf = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm())
            .apply { init(ks, null) }
        return Leaf(SSLContext.getInstance("TLS").apply {
            init(kmf.keyManagers, null, null)
        }, leaf).also { TtfbLog.i("TTFB forge " + host + " " + String.format(java.util.Locale.US, "%.1f", (System.nanoTime() - t0) / 1e6) + "ms") }
    }
}

/** Leaf key pair: EC P-256 (generation and signing take a few ms where RSA-2048 key generation takes hundreds). */
internal fun newLeafKeyPair(): java.security.KeyPair =
    KeyPairGenerator.getInstance("EC").apply { initialize(java.security.spec.ECGenParameterSpec("secp256r1")) }.genKeyPair()

/** True when this install's CA is already in the user-installed CA store. */
internal fun caDaysLeftOr(read: () -> Int): Int = runCatching(read).onFailure { SwallowLog.w("caDaysLeft", it) }.getOrDefault(CA_DAYS_UNKNOWN)

/** Whole days left, rounded down: 0 = less than a day left, negative only once notAfter has passed (a plain division rounds toward zero and shows "0 days" for up to a day after the end). */
internal fun caDaysLeftFrom(notAfterMs: Long, nowMs: Long): Int = Math.floorDiv(notAfterMs - nowMs, 86_400_000L).toInt()

fun caDaysLeft(ctx: Context): Int = caDaysLeftOr { caDaysLeftFrom(caMaterial(ctx).cert.notAfter.time, System.currentTimeMillis()) }

fun isCaInstalled(ctx: Context): Boolean = isCaInstalledOrNull(ctx) == true

/** null when the store could not be read: callers keep what they knew instead of showing "missing". */
fun isCaInstalledOrNull(ctx: Context): Boolean? = try {
    val ours = caMaterial(ctx).cert.encoded
    val ks = KeyStore.getInstance("AndroidCAStore")
    ks.load(null)
    val scan = CaInstall.scanStore(ours, ks.aliases().toList()) { ks.getCertificate(it)?.encoded }
    com.ytfocus.app.Dbg.i("YTF-CA", "isCaInstalled total=${scan.total} user=${scan.userAliases} matched=${scan.matched} errors=${scan.errors}")   /* Dbg: a release build prints nothing (the CA scan used to be the one place that bypassed it) */
    CaInstall.verdict(scan).also { if (it == true) runCatching { com.ytfocus.app.vpn.StopAlert.clearCaReplaced(ctx.applicationContext) } }   /* the "install again" notice is stale once the store has it */
} catch (e: Exception) {
    com.ytfocus.app.Dbg.w("YTF-CA", "isCaInstalled failed: " + e.javaClass.simpleName)
    null
}


internal fun forgeLeaf(caCert: X509Certificate, caKey: PrivateKey, host: String, rnd: SecureRandom, leafKey: java.security.KeyPair? = null, nowMs: Long = System.currentTimeMillis()): Pair<PrivateKey, X509Certificate> {
    val kp = leafKey ?: newLeafKeyPair()
    val now = Date(nowMs)
    check(caCert.notAfter.time > now.time) { "CA expired; cannot forge a leaf" }
    val leaf = JcaX509v3CertificateBuilder(
        caCert, BigInteger(128, rnd),
        Date(certNotBefore(now.time)),
        Date(minOf(now.time + LEAF_VALIDITY_MS, caCert.notAfter.time)),
        X500Name(if (host.length <= 64) "CN=$host" else "CN=YTFocus"), kp.public
    ).apply {
        addExtension(Extension.subjectAlternativeName, false,
            GeneralNames(GeneralName(GeneralName.dNSName, host)))
        /* RFC 5280: an end-entity TLS server leaf says so. CA:false, digitalSignature only (EC key), serverAuth, and an AKI (4.2.1.1 MUST for a non-self-signed cert). */
        addExtension(Extension.basicConstraints, true, BasicConstraints(false))
        addExtension(Extension.keyUsage, true, KeyUsage(KeyUsage.digitalSignature))
        addExtension(Extension.extendedKeyUsage, false, ExtendedKeyUsage(KeyPurposeId.id_kp_serverAuth))
        addExtension(Extension.authorityKeyIdentifier, false, JcaX509ExtensionUtils().createAuthorityKeyIdentifier(caCert.publicKey))
    }.build(JcaContentSignerBuilder("SHA256withRSA").build(caKey))
        .let { JcaX509CertificateConverter().getCertificate(it) }
    return Pair(kp.private, leaf)
}

