package com.ytfocus.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Manifest audit pins that ManifestFgsTest, UpgradePathTest, IntentFuzzTest and PersistSafeTest do not cover:
 * 1) exactly one exported component (MainActivity, MAIN/LAUNCHER); every receiver and service says android:exported explicitly and it is "false";
 * 2) YtVpnService is guarded by BIND_VPN_SERVICE;
 * 3) the application element has no debuggable, usesCleartextTraffic, requestLegacyExternalStorage, networkSecurityConfig; allowBackup stays false and dataExtractionRules stays set
 *    (the CA private key is filesDir/ca/key: it must not reach a backup, PersistSafeTest pins the rules file itself);
 * 4) the <queries> packages are exactly Browsers.ALLOWED (the Browsers.kt comment says "must match");
 * 5) the set of uses-permission is exactly the known list, and each has a use in the code (a permission nobody uses is a Play/lint finding and a user-visible grant).
 * Source scan, no Android runtime. Not compiled, not run here.
 */
class ManifestAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(rel: String) = listOf("src/main/$rel", "app/src/main/$rel").map(::File).first { it.exists() }
    private val doc by lazy { DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file("AndroidManifest.xml")).documentElement }
    private val raw by lazy { file("AndroidManifest.xml").readText() }
    private fun attr(e: org.w3c.dom.Element, n: String) = e.getAttribute("android:$n")
    private fun els(tag: String): List<org.w3c.dom.Element> = doc.getElementsByTagName(tag).let { l -> (0 until l.length).map { l.item(it) as org.w3c.dom.Element } }
    private val app get() = els("application").single()
    private val code by lazy { file("java").walkTopDown().filter { it.extension == "kt" }.joinToString("\n") { it.readText() } }

    @Test fun onlyMainActivityIsExported() {
        val comps = els("activity") + els("receiver") + els("service") + els("provider")
        assertTrue("components found", comps.size >= 5)
        for (c in comps) {
            val name = attr(c, "name")
            assertTrue("$name needs an explicit android:exported", c.hasAttribute("android:exported"))
            val exported = attr(c, "exported") == "true"
            assertEquals("$name exported", name == ".MainActivity", exported)
        }
        assertTrue("no content provider, no extra activity", els("provider").isEmpty() && els("activity").size == 1)
    }

    @Test fun vpnServiceNeedsBindVpnService() {
        val s = els("service").single { attr(it, "name") == ".vpn.YtVpnService" }
        assertEquals("android.permission.BIND_VPN_SERVICE", attr(s, "permission"))
        assertEquals("false", attr(s, "exported"))
    }

    @Test fun applicationAttributesStayClosed() {
        for (a in listOf("debuggable", "usesCleartextTraffic", "requestLegacyExternalStorage", "networkSecurityConfig", "hasFragileUserData"))
            assertFalse("application must not set $a", app.hasAttribute("android:$a"))
        assertEquals("false", attr(app, "allowBackup"))
        assertEquals("@xml/data_extraction_rules", attr(app, "dataExtractionRules"))
    }

    @Test fun queriesMatchBrowsersAllowed() {
        val q = Regex("<queries>([\\s\\S]*?)</queries>").find(raw)!!.groupValues[1]
        val pk = Regex("<package android:name=\"([^\"]+)\"").findAll(q).map { it.groupValues[1] }.toList()
        assertEquals(com.ytfocus.app.vpn.Browsers.ALLOWED.sorted(), pk.sorted())
    }

    /** permission -> a token that proves the code uses it. INTERNET is the tunnel and filter-list download. */
    private val usedBy = mapOf(
        "INTERNET" to "java.net.",
        "ACCESS_NETWORK_STATE" to "ConnectivityManager",
        "FOREGROUND_SERVICE" to "startForeground",
        "FOREGROUND_SERVICE_SYSTEM_EXEMPTED" to "FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED",
        "FOREGROUND_SERVICE_SPECIAL_USE" to "FOREGROUND_SERVICE_TYPE_SPECIAL_USE",
        "POST_NOTIFICATIONS" to "Manifest.permission.POST_NOTIFICATIONS",
        "USE_EXACT_ALARM" to "setExactAndAllowWhileIdle",
        "SCHEDULE_EXACT_ALARM" to "canScheduleExactAlarms",
        "RECEIVE_BOOT_COMPLETED" to "ACTION_BOOT_COMPLETED")

    @Test fun everyPermissionIsKnownAndUsed() {
        val declared = els("uses-permission").map { attr(it, "name").removePrefix("android.permission.") }.toSet()
        assertEquals("permission list changed: update this test and the docs on purpose", usedBy.keys, declared)
        for ((p, token) in usedBy) assertTrue("$p is declared but the code has no use of $token", code.contains(token))
    }
}
