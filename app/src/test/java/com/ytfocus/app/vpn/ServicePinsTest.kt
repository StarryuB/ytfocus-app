package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Source pins for YtVpnService.onStartCommand (string positions, whitespace removed, like BootAuditTest). */
class ServicePinsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val svc by lazy {
        read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
            .lines().filterNot { val t = it.trim(); t.startsWith("/*") || t.startsWith("*") || t.startsWith("//") }
            .joinToString("\n").filterNot { it.isWhitespace() }
    }
    private fun at(s: String): Int { val i = svc.indexOf(s); assertTrue("missing: $s", i >= 0); return i }

    @Test fun mayEstablishIsCheckedBeforeEstablish() {
        assertTrue(at("StartGate.mayEstablish(browserFound)") < at("builder.establish()"))
        assertTrue(at("builder.addAllowedApplication(pkg)") < at("StartGate.mayEstablish(browserFound)"))
    }
    @Test fun noBrowserBranchEndsCleanly() {
        val head = "if(!StartGate.mayEstablish(browserFound)){"
        val b = svc.substring(at(head), at("builder.establish()"))
        val branch = b.substring(0, b.indexOf("}"))
        val e = branch.indexOf("lastError.value=R.string.browser_missing")
        val t = branch.indexOf("failStart(")   /* failStart ends with tearDown() */
        val r = branch.indexOf("returnSTART_NOT_STICKY")
        assertTrue(branch, e in 0 until t)
        assertTrue(branch, t in 0 until r)
    }
    @Test fun missingConsentLeavesBeforeEstablish() {
        val between = svc.substring(at("VpnService.prepare(this)"), at("builder.establish()"))
        assertTrue(between.contains("notifyConsentMissing()"))
        assertTrue(between, between.contains("returnSTART_NOT_STICKY"))
    }
}
