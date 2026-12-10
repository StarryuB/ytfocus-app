package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* The "certificate replaced" notice (id 8) says the browser does not trust the certificate and to install it again. Once the store holds the
   current CA that sentence is false, so the scan that finds the CA installed must take the notice down. Every screen (Home, Setup, Certificate)
   reads the store through isCaInstalledOrNull, so the cancel lives there. */
class CaReplacedClearPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(rel: String) = listOf("src/main/java/com/ytfocus/app/$rel", "app/src/main/java/com/ytfocus/app/$rel").map { File(it) }.first { it.isFile }.readText()
    private fun flat(s: String) = s.lines().filterNot { val t = it.trim(); t.startsWith("/*") || t.startsWith("*") || t.startsWith("//") }.joinToString("\n").filterNot { it.isWhitespace() }
    private val certs by lazy { flat(read("proxy/Certs.kt")) }
    private val alerts by lazy { flat(read("vpn/WatchdogRestart.kt")) }

    @Test fun theNoticeCanBeCancelledByItsId() {
        assertTrue(alerts.contains("funclearCaReplaced(ctx:Context){runCatching{(ctx.getSystemService(Context.NOTIFICATION_SERVICE)asNotificationManager).cancel(CA_REPLACED_ID)}}"))
    }
    @Test fun aScanThatFindsTheCaInstalledCancelsIt() {
        val i = certs.indexOf("CaInstall.verdict(scan)")
        assertTrue("verdict call", i >= 0)
        val tail = certs.substring(i, minOf(certs.length, i + 200))
        assertTrue(tail, tail.startsWith("CaInstall.verdict(scan).also{if(it==true)runCatching{com.ytfocus.app.vpn.StopAlert.clearCaReplaced(ctx.applicationContext)}}"))
    }
    @Test fun aNotInstalledOrUnknownScanLeavesItAlone() {
        assertFalse(certs.contains("if(it==false)runCatching{com.ytfocus.app.vpn.StopAlert.clearCaReplaced"))
        assertFalse(certs.contains("if(it!=true)runCatching{com.ytfocus.app.vpn.StopAlert.clearCaReplaced"))
    }
}
