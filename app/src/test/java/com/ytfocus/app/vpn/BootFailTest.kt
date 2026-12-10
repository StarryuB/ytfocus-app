package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Start failures after boot or an app update, and the notices around them (critique 14, items 2a 2b 3 5).
   Before: the receivers started the service with no mark and scheduled the retry alarm only when startForegroundService threw; a start the system accepted and the service then refused (no browser,
   CA unreadable, consent missing, establish failed) left no retry. Home and Setup started the service with a null action, which the service reads as a system start (Always-on). */
class BootFailTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun read(vararg p: String) = p.map { File(it) }.first { it.isFile }.readText()
    private val svcRaw by lazy { read("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val flat by lazy { com.ytfocus.app.SrcPin.flat(svcRaw) }   /* test-reliability6: comments are dropped before the pins read it */
    private val wdRaw by lazy { read("src/main/java/com/ytfocus/app/vpn/Watchdog.kt", "app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }
    private fun cls(name: String): String { val i = wdRaw.indexOf("class $name : BroadcastReceiver()"); assertTrue("$name exists", i >= 0); return com.ytfocus.app.SrcPin.flat(wdRaw.substring(i, wdRaw.indexOf("\n}\n", i))) }

    /* 2a: which failed starts get a retry alarm */
    @Test fun aFailedBootStartWhileArmedRetriesSoon() {
        assertEquals(BOOT_RESTART_MS, StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = true))
    }
    @Test fun noRetryWhenDisarmedOrWhenTheWatchdogAlreadyScheduledIt() {
        assertNull(StartFailPolicy.retryDelayMs(armed = false, fromWatchdog = false, fromBoot = true))
        assertNull("the alarm receiver scheduled the next tick before it started", StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = true, fromBoot = false))
        assertNull("a user start is not retried", StartFailPolicy.retryDelayMs(armed = true, fromWatchdog = false, fromBoot = false))
    }
    @Test fun bootAndReplaceMarkTheirStart() {
        for (n in listOf("BootReceiver", "ReplaceReceiver")) assertTrue("$n marks the start", cls(n).contains("putExtra(YtVpnService.EXTRA_FROM_BOOT,true)"))
    }
    @Test fun theServiceReadsTheMark() {
        assertTrue(flat.contains("valfromBoot=intent?.getBooleanExtra(EXTRA_FROM_BOOT,false)==true"))
    }

    /* 2b: the first missing browser after boot or update is not final (Chrome may be mid-update) */
    @Test fun firstMissingBrowserAfterBootDoesNotDisarm() {
        assertFalse(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = 1, fromBoot = true))
        assertTrue(StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = StartGate.BROWSER_MISSING_MAX, fromBoot = true))
        assertTrue("a user start still disarms at once", StartGate.disarmsOnMissingBrowser(fromWatchdog = false, missingInARow = 0, fromBoot = false))
    }
    @Test fun bootStartsCountTowardsTheMissingBrowserRun() {
        assertTrue(flat.contains("valnoBrowserN=if(fromWatchdog||fromBoot||startedBySystem)Watchdog.bumpNoBrowser(this)else0"))
        assertTrue(flat.contains("StartGate.disarmsOnMissingBrowser(fromWatchdog,noBrowserN,fromBoot,startedBySystem)"))
    }

    /* 3: lockdown alert on every failed start that will not be retried at once */
    @Test fun lockdownAlertWaitsWhenARetryIsComing() {
        assertFalse(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = true, fromBoot = true))
        assertTrue(StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = false, fromBoot = true))
        assertTrue("a user start is never retried", StartFailPolicy.lockdownAlert(lockdown = true, fromWatchdog = false, armed = true, fromBoot = false))
        assertFalse(StartFailPolicy.lockdownAlert(lockdown = false, fromWatchdog = false, armed = false, fromBoot = true))
    }
    @Test fun everyFailedStartLeavesThroughFailStart() {
        val start = flat.indexOf("tearDownGate.rearm()"); assertTrue(start > 0)
        val end = flat.indexOf("lastError.value=null", start + "tearDownGate.rearm()".length + 20); assertTrue(end > start)   /* the first reset sits right after rearm(); the one that ends the failed-start section is the next */
        val seg = flat.substring(start, end)
        var from = 0; var n = 0
        while (true) {
            val i = seg.indexOf("returnSTART_NOT_STICKY", from); if (i < 0) break
            assertTrue("return #$n has no failStart before it: ..." + seg.substring(maxOf(0, i - 120), i), seg.substring(maxOf(0, i - 160), i).contains("failStart("))
            n++; from = i + 1
        }
        assertTrue("expected the 7 failed-start returns, found $n", n >= 7)
        assertFalse(flat.contains("abortStaleStart();returnSTART_NOT_STICKY"))
    }
    @Test fun failStartRetriesAlertsAndTearsDown() {
        val i = flat.indexOf("privatefunfailStart("); assertTrue(i >= 0)
        val b = flat.substring(i, flat.indexOf("privatefun", i + 10))
        for (k in listOf("StartFailPolicy.retryDelayMs(", "Watchdog.schedule(this,", "lockdownStartAlert(fromWatchdog,fromBoot)", "tearDown()", "abortStaleStart()"))
            assertTrue("failStart lacks $k", b.contains(k))
        assertTrue("a stop the user asked for is not a lockdown failure", b.contains("!stopRequested"))
    }

    /* 5: a system start's CA failure notice is once per episode; Home's own start is not a system start */
    @Test fun homeAndSetupStartWithAnExplicitAction() {
        for (p in listOf("ui/HomeScreen.kt", "ui/SetupScreen.kt")) {
            val s = read("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").filterNot { it.isWhitespace() }
            assertTrue("$p", s.contains("Intent(ctx,YtVpnService::class.java).setAction(YtVpnService.ACTION_START)"))
        }
    }
    @Test fun anExplicitStartIsNotASystemStart() {
        assertEquals(StartPolicy.Kind.START, StartPolicy.kind(YtVpnService.ACTION_START))
        assertFalse(StartPolicy.isSystemStart(YtVpnService.ACTION_START))
        assertTrue(StartPolicy.isSystemStart(null)); assertTrue(StartPolicy.isSystemStart("android.net.VpnService"))
    }
    @Test fun aRetryableStartDoesNotAlertOnCaFailureItself() {
        assertFalse(StartPolicy.alertOnCaFailure(systemStart = true, retryable = true))
        assertTrue(StartPolicy.alertOnCaFailure(systemStart = true, retryable = false))
        assertFalse(StartPolicy.alertOnCaFailure(systemStart = false, retryable = false))
    }
    @Test fun systemStartCaFailureNoticeUsesTheEpisodeFlag() {
        val i = flat.indexOf("privatefunnotifyCaFailed()"); assertTrue(i >= 0)
        val b = flat.substring(i, flat.indexOf("overridefunonDestroy", i))
        assertTrue(b, b.contains("WatchdogRestart.caFailedAlert(") && b.contains("Watchdog.caAlertFlag(this)"))
        assertTrue(flat.contains("if(StartPolicy.alertOnCaFailure(StartPolicy.isSystemStart(intent?.action),fromWatchdog||fromBoot))notifyCaFailed()"))
    }
}
