package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.security.cert.CertificateFactory

class CaInstallTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun androidElevenThroughFifteenUseSettingsFlow() {
        for (sdk in 30..36) assertTrue("sdk $sdk", CaInstall.needsSettingsFlow(sdk))
    }

    @Test fun legacyIntentOnlyBelowEleven() {
        assertFalse(CaInstall.needsSettingsFlow(29))
        assertFalse(CaInstall.needsSettingsFlow(23))
    }

    @Test fun pemRoundTripsAndIsWellFormed() {
        val d = File.createTempFile("ytfca", "").let { it.delete(); it.mkdirs(); it }
        val cert = generateCa(d, File(d, "k"), File(d, "c")).cert
        val pem = CaInstall.pem(cert)
        assertTrue(pem.startsWith("-----BEGIN CERTIFICATE-----\n"))
        assertTrue(pem.endsWith("-----END CERTIFICATE-----\n"))
        assertFalse(pem.contains("\r"))
        pem.lines().filter { it.isNotEmpty() && !it.startsWith("-----") }.forEach { assertTrue(it.length <= 64) }
        val back = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(pem.toByteArray()))
        assertArrayEquals(cert.encoded, back.encoded)
    }

    @Test fun androidThirteenPlusNestsCaInstallerUnderMoreSecuritySettings() {
        for (sdk in 33..36) assertTrue("sdk $sdk", CaInstall.needsMoreSecuritySettings(sdk))
        for (sdk in 30..32) assertFalse("sdk $sdk", CaInstall.needsMoreSecuritySettings(sdk))
    }

    @Test fun honorDetectedByManufacturerOrBrand() {
        assertTrue(CaInstall.isHonor("HONOR", "honor"))
        assertTrue(CaInstall.isHonor("HONOR", null))
        assertTrue(CaInstall.isHonor("unknown", "Honor"))
        assertFalse(CaInstall.isHonor("samsung", "samsung"))
        assertFalse(CaInstall.isHonor(null, null))
    }

    @Test fun fileNameCarriesCaHashAndStaysStable() {
        val d = File.createTempFile("ytfca2", "").let { it.delete(); it.mkdirs(); it }
        val a = generateCa(d, File(d, "k"), File(d, "c")).cert
        val b = generateCa(d, File(d, "k2"), File(d, "c2")).cert
        val n = CaInstall.fileName(a)
        assertTrue(n, Regex("^YTFocus-CA-[0-9a-f]{8}\\.pem$").matches(n))
        assertEquals(n, CaInstall.fileName(a))
        assertNotEquals(n, CaInstall.fileName(b))
        assertTrue(n.startsWith(CaInstall.FILE_PREFIX))
    }

    @Test fun storeScanCountsUserAliasesAndMatches() {
        val ours = byteArrayOf(1, 2, 3)
        val data = mapOf("system:a" to byteArrayOf(9), "user:b" to byteArrayOf(1, 2, 3), "user:c" to byteArrayOf(7))
        val s = CaInstall.scanStore(ours, data.keys.toList()) { data[it] }
        assertEquals(CaInstall.StoreScan(3, 2, true, 0), s)
        val none = CaInstall.scanStore(ours, listOf("system:a")) { byteArrayOf(9) }
        assertFalse(none.matched); assertEquals(0, none.userAliases)
    }

    @Test fun storeScanSurvivesBrokenAliasAndCountsIt() {
        val s = CaInstall.scanStore(byteArrayOf(1), listOf("user:x", "user:y")) { if (it == "user:x") throw IllegalStateException() else byteArrayOf(1) }
        assertTrue(s.matched); assertEquals(1, s.errors)
    }
}
