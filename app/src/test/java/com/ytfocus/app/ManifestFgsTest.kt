package com.ytfocus.app

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Android 15 stops a dataSync foreground service after 6 h per 24 h (onTimeout, then a crash if the
   service does not stop). A VPN that must run for days cannot use that type; systemExempted is the
   documented type for VPN apps, specialUse is the fallback. Keep the manifest in step. */
class ManifestFgsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val xml: String by lazy {
        listOf("src/main/AndroidManifest.xml", "app/src/main/AndroidManifest.xml").map(::File).first { it.exists() }.readText()
    }
    private fun serviceBlock(): String {
        val i = xml.indexOf(".vpn.YtVpnService"); assertTrue(i > 0)
        return xml.substring(xml.lastIndexOf("<service", i), xml.indexOf("</service>", i))
    }
    @Test fun vpnServiceIsNotDataSync() {
        val t = Regex("foregroundServiceType=\"([^\"]*)\"").find(serviceBlock())!!.groupValues[1].split("|")
        assertFalse("dataSync has a 6h cap on Android 15", "dataSync" in t)
        assertTrue("systemExempted" in t)
        assertTrue("specialUse" in t)
    }
    @Test fun permissionsMatchTypes() {
        assertFalse(xml.contains("FOREGROUND_SERVICE_DATA_SYNC"))
        assertTrue(xml.contains("android.permission.FOREGROUND_SERVICE_SYSTEM_EXEMPTED"))
        assertTrue(xml.contains("android.permission.FOREGROUND_SERVICE_SPECIAL_USE"))
    }
    @Test fun specialUseSubtypeDeclared() {
        assertTrue(serviceBlock().contains("android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
    }
}
