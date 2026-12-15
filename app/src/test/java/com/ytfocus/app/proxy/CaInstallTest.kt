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

    @Test fun certPageGoesOneLevelDeeperOnlyWhenAnActivityAnswers() {
        val answersAll = { _: String -> true }
        val answersNone = { _: String -> false }
        // AOSP 13-16: the nested activity is there, so the user lands on the page that holds Encryption & credentials
        for (sdk in 33..36) assertEquals(CaInstall.ADVANCED_SECURITY_ACTION, CaInstall.certSettingsAction(sdk, answersAll))
        // Android 12: Encryption & credentials is on the Security page itself, so nothing deeper is offered
        for (sdk in 30..32) assertEquals(CaInstall.SECURITY_SETTINGS_ACTION, CaInstall.certSettingsAction(sdk, answersAll))
        // an OEM build that ships neither activity still gets a working page
        assertEquals(CaInstall.SECURITY_SETTINGS_ACTION, CaInstall.certSettingsAction(34, answersNone))
        assertEquals(CaInstall.SECURITY_SETTINGS_ACTION, CaInstall.certSettingsAction(36, answersNone))
        // only the second nested action answers (a build with the 14 hub but not the 13 advanced page)
        assertEquals(CaInstall.MORE_SECURITY_PRIVACY_ACTION,
            CaInstall.certSettingsAction(35) { it == CaInstall.MORE_SECURITY_PRIVACY_ACTION })
        assertEquals(emptyList<String>(), CaInstall.nestedSecurityActions(32))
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
