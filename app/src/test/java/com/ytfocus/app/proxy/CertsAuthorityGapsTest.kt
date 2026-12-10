package com.ytfocus.app.proxy

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate

/** coverage-next-3: five coverage-map entries. validAuthorityHost and syncCa went from private to internal
    (visibility only) and are tested directly; caDaysLeft is tested through its pure legs caDaysLeftFrom /
    caDaysLeftOr (already internal) with a pin that the Context wrapper composes them; readHead and
    PageInjector.bundledSelectors are one-line delegates bound to a VpnService/Context, pinned at the call site. */
class CertsAuthorityGapsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val proxyFlat: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/ProxyServer.kt") }
    private val certsFlat: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Certs.kt") }
    private val injectorFlat: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/PageInjector.kt") }

    /* ---- validAuthorityHost (proxy/ProxyServer.kt) ---- */

    @Test fun validAuthorityHost_nameMode() {
        assertTrue(validAuthorityHost("", false)) // empty host is the refusal marker, not an error here
        assertTrue(validAuthorityHost("example.com", false))
        assertTrue(validAuthorityHost("a-B_c.d-9", false))
        assertFalse(validAuthorityHost("exa mple.com", false))
        assertFalse(validAuthorityHost("caf\u00E9.com", false))
        assertFalse(validAuthorityHost("2001:db8::1", false)) // a colon is v6-only
        assertTrue(validAuthorityHost("a".repeat(253), false))
        assertFalse(validAuthorityHost("a".repeat(254), false))
    }

    @Test fun validAuthorityHost_v6Mode() {
        assertTrue(validAuthorityHost("2001:db8::1", true))
        assertTrue(validAuthorityHost("::ffff:1.2.3.4", true))
        assertTrue(validAuthorityHost("ABCD:ef::", true))
        assertFalse(validAuthorityHost("::g", true))
        assertFalse(validAuthorityHost("example.com", true)) // letters past f are not hex
    }

    /* ---- readHead (proxy/ProxyServer.kt): one-line delegate, pinned ---- */

    @Test fun readHead_delegatesToTheTestedReader() {
        assertTrue(proxyFlat.contains("funreadHead(inp:InputStream):ByteArray?=readRequestHead(inp)"))
    }

    /* ---- caDaysLeft (proxy/Certs.kt) via its pure legs ---- */

    @Test fun caDaysLeftFrom_wholeDaysRoundedDown() {
        assertEquals(10, caDaysLeftFrom(86_400_000L * 10, 0L))
        assertEquals(9, caDaysLeftFrom(86_400_000L * 10 - 1, 0L))
        assertEquals(0, caDaysLeftFrom(86_399_999L, 0L))
        assertEquals(-1, caDaysLeftFrom(0L, 1L)) // expired a millisecond ago: floorDiv says a full day down
        assertEquals(-2, caDaysLeftFrom(0L, 86_400_001L))
    }

    @Test fun caDaysLeftOr_aReadFailureIsUnknownNotAcrash() {
        assertEquals(7, caDaysLeftOr { 7 })
        assertEquals(CA_DAYS_UNKNOWN, caDaysLeftOr { throw java.io.IOException("x") })
        assertEquals(Int.MIN_VALUE, CA_DAYS_UNKNOWN)
    }

    @Test fun caDaysLeft_wrapperComposesTheTestedLegs() {
        assertTrue(certsFlat.contains("funcaDaysLeft(ctx:Context):Int=caDaysLeftOr{caDaysLeftFrom("))
    }

    /* ---- syncCa (proxy/Certs.kt) ---- */

    private fun freshCa(tag: String): CaMaterial {
        val dir = java.nio.file.Files.createTempDirectory("ytf-ca-" + tag).toFile()
        return generateCa(dir, java.io.File(dir, "ca.key"), java.io.File(dir, "ca.crt"))
    }

    @Test fun syncCa_sameObjectOrEqualBytesKeepTheCache() {
        val mA = freshCa("a")
        var current = mA
        val certs = Certs(mA, source = { current })
        certs.serverContext("a.example")
        assertEquals(1, certs.cachedCount())

        certs.syncCa() // the same object is not a new CA
        assertTrue(certs.caCert === mA.cert)
        assertEquals(1, certs.cachedCount())

        val reparsed = CertificateFactory.getInstance("X.509")
            .generateCertificate(ByteArrayInputStream(mA.cert.encoded)) as X509Certificate
        current = CaMaterial(reparsed, mA.key) // equal bytes in a new object are not a new CA either
        certs.syncCa()
        assertTrue(certs.caCert === mA.cert)
        assertEquals(1, certs.cachedCount())
    }

    @Test fun syncCa_aNewCaReplacesAndDropsEveryCachedContext() {
        val mA = freshCa("a")
        val mB = freshCa("b")
        var current = mA
        val certs = Certs(mA, source = { current })
        certs.serverContext("a.example")
        certs.serverContext("b.example")
        assertEquals(2, certs.cachedCount())
        current = mB
        certs.syncCa()
        assertTrue(certs.caCert === mB.cert)
        assertEquals(0, certs.cachedCount()) // the old CA signed them: every cached context goes
    }

    /* ---- PageInjector.bundledSelectors: Context-bound delegate, pinned ---- */

    @Test fun bundledSelectors_delegateAndUsePinned() {
        assertTrue(injectorFlat.contains("funbundledSelectors():String?=bundledList?.selectorsJson"))
        assertTrue(injectorFlat.contains("Filters.effectiveSelectors(fl,bundledSelectors())"))
    }
}
