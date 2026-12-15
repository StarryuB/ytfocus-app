package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* The persistent "user left the filter on" flag is Watchdog's SharedPreferences "armed" (commit(), so it is on disk before Stop returns).
   ACTION_STOP (Home button and notification action) disarms it; only a successful start arms it. Every automatic restart path must read that same flag. */
class StopFlagTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun code(f: String) = File("src/main/java/com/ytfocus/app/vpn/$f").readLines()
        .filterNot { it.trim().startsWith("/*") || it.trim().startsWith("*") || it.trim().startsWith("//") }.map { it.replace(Regex("/\\*.*?\\*/"), "").replace(Regex("\\s//.*$"), "") }.joinToString("\n")
    private val wd = code("Watchdog.kt")
    private val svc = code("YtVpnService.kt")

    @Test fun watchdogReceiverReadsTheFlag() {
        assertTrue(wd.substringAfter("class WatchdogReceiver").substringBefore("class ReplaceReceiver").contains("Watchdog.isArmed(ctx)"))
    }
    @Test fun bootAndReplaceReadTheFlag() {
        /* both ask the one shared decision (bootStartAllowed: armed, or the user's own last choice), so they cannot drift apart */
        assertTrue(wd.substringAfter("class ReplaceReceiver").substringBefore("class BootReceiver").contains("bootLikeStart("))
        val bootRegion = wd.substringAfter("class BootReceiver").substringBefore("enum class AlarmKind")
        assertTrue(bootRegion.contains("bootLikeStart("))
        assertTrue(bootRegion.contains("bootStartAllowed(armed = Watchdog.isArmed(ctx), userLeftItOn = Watchdog.userLeftItOn(ctx))"))
    }
    @Test fun taskRemovedAndLinkChangeReadTheFlag() {
        assertTrue(svc.substringAfter("override fun onTaskRemoved").substringBefore("override fun onRevoke").contains("Watchdog.isArmed(this)"))
        assertTrue(svc.contains("shouldTearDownOnLinkChange(Watchdog.isArmed(this)"))
    }
    @Test fun stopActionDisarmsBeforeTearDown() {
        val stop = svc.substringAfter("Kind.STOP) {").substringBefore("return START_NOT_STICKY")
        assertTrue(stop.indexOf("Watchdog.disarm(this)") in 0 until stop.indexOf("tearDown("))
    }
    @Test fun onlyTheSuccessfulStartArms() {
        assertEquals(1, Regex("Watchdog\\.arm\\(").findAll(svc).count())
        assertEquals(0, Regex("Watchdog\\.arm\\(").findAll(wd.replace("fun arm(ctx: Context)", "")).count())
    }
    @Test fun flagIsWrittenSynchronously() {
        assertTrue(wd.substringAfter("fun disarm").substringBefore("fun schedule").contains(".commit()"))
    }
}
