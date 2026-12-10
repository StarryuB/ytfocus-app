package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* A CA that is replaced while nobody has the app open (a boot, update or watchdog start after the old one expired or was rejected) leaves the new one
   out of the user's store: the browser then refuses it and YouTube goes through unfiltered while the running notice still says "filtering".
   The replacement must post a notice that opens the Certificate page, as well as reopen the wizard. */
class CaReplacedAlertPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(rel: String) = listOf("src/main/java/com/ytfocus/app/$rel", "app/src/main/java/com/ytfocus/app/$rel").map { File(it) }.first { it.isFile }.readText()
    private fun flat(s: String) = s.lines().filterNot { val t = it.trim(); t.startsWith("/*") || t.startsWith("*") || t.startsWith("//") }.joinToString("\n").filterNot { it.isWhitespace() }
    private val certs by lazy { flat(read("proxy/Certs.kt")) }
    private val alerts by lazy { flat(read("vpn/WatchdogRestart.kt")) }

    @Test fun replacementPostsTheNoticeNextToReopeningTheWizard() {
        val reopen = "if(load.replacedExisting)reopenSetup(ctx.applicationContext)"
        val i = certs.indexOf(reopen)
        assertTrue("replacedExisting branch", i >= 0)
        val next = certs.substring(i + reopen.length, minOf(certs.length, i + reopen.length + 140))
        assertTrue(next, next.startsWith("if(load.replacedExisting)runCatching{com.ytfocus.app.vpn.StopAlert.showCaReplaced(ctx.applicationContext)}"))
    }
    @Test fun theNoticeHasItsOwnIdAndOpensTheCertificatePage() {
        assertTrue(alerts.contains("constvalCA_REPLACED_ID=8"))
        val i = alerts.indexOf("funshowCaReplaced(ctx:Context)=post(")
        assertTrue("showCaReplaced", i >= 0)
        val call = alerts.substring(i, minOf(alerts.length, i + 200))
        assertTrue(call, call.contains("CA_REPLACED_ID,R.string.vpn_cert_needed,R.string.home_cert_paused,NotifTargets.CERT"))
    }
}
