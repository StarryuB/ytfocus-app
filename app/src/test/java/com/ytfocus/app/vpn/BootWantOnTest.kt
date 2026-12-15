package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * The filter must come back after a reboot, and after an app update, with no app opened (the owner: the filter has to run
 * by itself). A reboot and an update make the same decision, in one place (bootLikeStart), so they cannot drift apart.
 *
 * The decision has two facts, both read synchronously from SharedPreferences (receivers in this app do no async work):
 *  - armed: the flag the last successful start wrote, cleared by any disarm;
 *  - userLeftItOn: the user's own last choice, written only by a Start they pressed and by a Stop.
 *
 * Armed alone is not enough. The disarms that are not the user's Stop (no usable browser for a moment, CA unreadable,
 * another VPN took the tunnel) clear armed while the user's choice stays on, and in that state a reboot or an update
 * used to leave the filter down until the user opened the app.
 */
class BootWantOnTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    /* the common case: a start that worked armed the watchdog */
    @Test fun armedStartsWhateverTheChoiceWas() {
        for (leftOn in listOf(false, true)) assertTrue("leftOn=$leftOn", bootStartAllowed(armed = true, userLeftItOn = leftOn))
    }

    /* the user left it on and something that was not their Stop disarmed the watchdog: the reboot still brings it back */
    @Test fun theUsersChoiceAloneBringsItBackAfterADisarmThatWasNotAStop() {
        assertTrue(bootStartAllowed(armed = false, userLeftItOn = true))
    }

    /* Stop is final: a reboot must not bring the filter back behind the user's back */
    @Test fun stopIsFinal() {
        assertFalse(bootStartAllowed(armed = false, userLeftItOn = false))
    }

    /* the case that would annoy the user most: they pressed Stop, then the phone installed a new build over the old one.
       The update must not turn the filter back on. */
    @Test fun stopThenAnUpdateDoesNotTurnItBackOn() {
        assertFalse(bootStartAllowed(armed = false, userLeftItOn = false))
        assertTrue("the update receiver asks the same decision", code("Watchdog.kt").contains("bootLikeStart(ctx, \"package replaced\")"))
    }

    /* a fresh install never chose: no CA, no consent, nothing to start (the pref is absent, which reads as false) */
    @Test fun neverChosenDoesNotStart() {
        assertFalse(bootStartAllowed(armed = false, userLeftItOn = false))
    }

    /* the CA removed from the device, armed=false, userLeftItOn=true: the start must not run blind and must not crash.
       It goes into the service's failure path: no tun, ca_failed on Home, and no crash out of the receiver. Without the
       armed flag there is no retry from the receiver (the least change: today that state did nothing at all). */
    @Test fun aMissingCaIsTheServicesFailurePathNotASilentStart() {
        assertFalse("a CA that cannot be read is not usable", StartGate.caUsable { throw IllegalStateException("CA file removed") })
        assertTrue(StartGate.caUsable { })
        assertNull("no retry without the armed flag", StartFailPolicy.retryDelayMs(armed = false, fromWatchdog = false, fromBoot = true, noBrowser = false, stopRequested = false))
        var fellBack = 0
        BootStart.run(true, { throw IllegalStateException("start refused") }, { fellBack++ })
        assertEquals("a refused start falls back to the alarm, it never throws out of the receiver", 1, fellBack)
        val svc = code("YtVpnService.kt")
        assertTrue("the service loads the CA through the guard", svc.contains("StartGate.caUsable { created = ProxyServer(this, PROXY_PORT) }"))
        assertTrue("no tun without a CA", svc.indexOf("R.string.ca_failed") in 0 until svc.indexOf("builder.establish()"))
    }

    /* receivers in this app are synchronous (tools/scope-cancel-sweep-test.js): the boot decision reads prefs, it does
       not open a coroutine or hold the receiver open */
    @Test fun theBootDecisionDoesNoAsyncWork() {
        val wd = code("Watchdog.kt")
        for (bad in listOf(".launch", "goAsync", "runBlocking", "CoroutineScope(")) assertFalse("Watchdog.kt has $bad", wd.contains(bad))
    }

    /* The choice is on while the filter runs and off after a Stop. A successful start sets it (arm) and only the Stop
       branch clears it; a disarm that is not the user's (CA, browser, consent, revoke) must never touch it, or the reboot
       would forget the user's choice. */
    @Test fun aStartSetsTheChoiceAndOnlyAStopClearsIt() {
        val wd = code("Watchdog.kt")
        val arm = wd.substringAfter("fun arm(ctx").substringBefore("fun disarm(")
        assertTrue("a start that worked means the user wants it on", arm.contains("putBoolean(USER_ON, true)"))
        val dis = wd.substringAfter("fun disarm(ctx").substringBefore("@android.annotation.SuppressLint")
        assertFalse("a disarm that is not the user's Stop leaves the choice alone", dis.contains("USER_ON"))
        val svc = code("YtVpnService.kt")
        assertEquals("only the Stop branch writes it in the service", 1, Regex("Watchdog\\.setUserOn\\(").findAll(svc).count())
        assertTrue(svc.contains("Watchdog.setUserOn(this, false)"))
        val stop = svc.substringAfter("Kind.STOP) {").substringBefore("tearDown(")
        assertTrue("the Stop records the choice before the teardown", stop.contains("Watchdog.setUserOn(this, false)"))
    }

    private fun code(f: String) = listOf("src/main/java/com/ytfocus/app/vpn/$f", "app/src/main/java/com/ytfocus/app/vpn/$f")
        .map { File(it) }.first { it.isFile }.readText()

    /* one decision, two receivers, read from prefs without async */
    @Test fun bothReceiversUseTheSameSynchronousDecision() {
        val wd = code("Watchdog.kt")
        assertTrue(wd.contains("bootStartAllowed(armed = Watchdog.isArmed(ctx), userLeftItOn = Watchdog.userLeftItOn(ctx))"))
        assertTrue(wd.contains("bootLikeStart(ctx, \"boot\") { bootStart(ctx) }"))
        assertTrue(wd.contains("bootLikeStart(ctx, \"package replaced\") { replaceStart(ctx) }"))
        assertEquals("one shared decision", 1, Regex("private fun bootLikeStart\\(").findAll(wd).count())
    }

    /* each receiver still starts through BootStart (a refused start falls back to the alarm) and marks the start as boot */
    @Test fun eachReceiverStartsThroughBootStart() {
        val wd = code("Watchdog.kt")
        for (n in listOf("BootReceiver", "ReplaceReceiver")) {
            val body = wd.substringAfter("class $n").substringBefore("class ")
            assertTrue(n, body.contains("BootStart.run(true,"))
            assertTrue(n, body.contains("EXTRA_FROM_BOOT"))
        }
    }
}
