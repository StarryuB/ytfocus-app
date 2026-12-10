package com.ytfocus.app.ui

import com.ytfocus.app.proxy.setupDoneAfterCaLoad
import java.util.Random
import org.junit.Assert.*
import org.junit.Test

/* Deterministic oracle for the setup wizard: seed x event sequence over the real SetupFlow.stepFor / shouldMigrate and
   setupDoneAfterCaLoad. The model mirrors SetupScreen / MainActivity:
     step     = stepFor(notif, cert, running, battery, skippedBattery, skippedNotif)  (derived, never stored)
     isDone   = done || (ran && shouldMigrate(false, caInstalled, ran))               (SetupScreen.isSetupDone)
     Finish   = only drawn at step DONE; sets done
     replaced = a CA on disk was replaced: done = setupDoneAfterCaLoad(done, true) and the installed copy no longer matches
     ran      = set (commit) when the service starts
   Skips are rememberSaveable: rotation and system process death keep them; a swipe-away (task removed) loses them. */
class WizardFlowOracleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private class W {
        var notif = false; var ca = false; var running = false; var battery = false
        var skipN = false; var skipB = false; var done = false; var ran = false
        var caEverInstalledOfCurrent = false
        fun step() = SetupFlow.stepFor(notif, ca, running, battery, skipB, skipN)
        fun isDone() = done || (ran && SetupFlow.shouldMigrate(false, ca, ran)).also { if (it) done = true }
        /* the wizard closes itself once the filter runs: no Finish screen */
        fun start() { running = true; ran = true; if (step() == SetupFlow.DONE) done = true }
        fun finish() { if (step() == SetupFlow.DONE) done = true }
        /* what a user can do on the current step */
        fun forward() = when (step()) {
            SetupFlow.NOTIF -> if (!notif) notif = true else skipB = true
            SetupFlow.CERT -> ca = true
            SetupFlow.VPN -> start()
            else -> finish()
        }
        fun skipOnly() = when (step()) { SetupFlow.NOTIF -> if (!notif && !skipN) skipN = true else skipB = true; else -> forward() }
    }

    private fun steps(w: W): Int { var n = 0; while (!(w.step() == SetupFlow.DONE && w.done)) { w.forward(); n++; check(n <= 8) { "stuck" } }; return n }

    @Test fun invariantsHoldForEverySeedAndEventSequence() {
        for (seed in 1L..400L) {
            val r = Random(seed); val w = W()
            for (i in 0 until 80) {
                val tag = "seed $seed step $i"
                when (r.nextInt(14)) {
                    0 -> w.notif = true                                   /* permission granted (dialog or Settings) */
                    1 -> w.notif = false                                  /* revoked in Settings */
                    2 -> if (w.step() == SetupFlow.NOTIF) w.skipN = true  /* skip (also what two refusals force) */
                    3 -> w.ca = true                                      /* CA installed */
                    4 -> {}                                               /* CA install cancelled: nothing changes */
                    5 -> w.ca = false                                     /* user removed the CA / screen lock removed (store cleared) */
                    6 -> w.start()                                        /* VPN consent granted and service started */
                    7 -> w.running = false                                /* service stopped / crashed / process death */
                    8 -> { w.running = false; w.skipN = false; w.skipB = false }   /* swipe-away: skips lost */
                    9 -> {}                                               /* rotation / language / dark mode: state derived or saved */
                    10 -> w.battery = r.nextBoolean()                     /* battery exemption changed (browser change: no effect either) */
                    11 -> { w.done = setupDoneAfterCaLoad(w.done, true); w.ca = false }   /* CA replaced on disk (reopenSetup) */
                    12 -> w.finish()
                    else -> w.forward()
                }
                val s = w.step()
                assertTrue("$tag: step in range", s in SetupFlow.NOTIF..SetupFlow.DONE)
                assertEquals("$tag: step is a pure function of the state", s, SetupFlow.stepFor(w.notif, w.ca, w.running, w.battery, w.skipB, w.skipN))
                if (s == SetupFlow.DONE) assertTrue("$tag: DONE needs CA and a running filter", w.ca && w.running && w.ran)
                if (w.isDone() && !w.done) fail("$tag: isDone without the flag must have migrated")
                /* the migration path alone: done only with CA installed and the filter having run */
                val m = SetupFlow.shouldMigrate(false, w.ca, w.ran); if (m) assertTrue("$tag", w.ca && w.ran)
                /* never stuck: from any state, the forward action of each step reaches DONE (and the Finish) in a few taps */
                val c = W().also { x -> x.notif = w.notif; x.ca = w.ca; x.running = w.running; x.battery = w.battery; x.skipN = w.skipN; x.skipB = w.skipB; x.done = false; x.ran = w.ran }
                assertTrue("$tag: reachable end", steps(c) <= 5)
                /* skipping alone is enough on the optional steps */
                val d = W().also { x -> x.notif = w.notif; x.ca = w.ca; x.running = w.running; x.battery = w.battery; x.skipN = w.skipN; x.skipB = w.skipB }
                if (d.step() == SetupFlow.NOTIF) { val d0 = d.step(); val n0 = d.notif; val b0 = d.skipB; val sn0 = d.skipN; d.skipOnly(); assertTrue("$tag: skip leaves the step", d.step() != d0 || d.notif != n0 || d.skipB != b0 || d.skipN != sn0) }
            }
        }
    }

    @Test fun replacedCaReopensAtTheCaStep() {
        val w = W().apply { notif = true; ca = true; start(); battery = true; finish() }
        assertTrue(w.isDone())
        w.done = setupDoneAfterCaLoad(w.done, true); w.ca = false
        assertFalse("the flag is cleared and the new CA is not installed: not done", w.isDone())
        assertEquals(SetupFlow.CERT, w.step())
        w.ca = true
        assertTrue("reinstalled: the migration marks it done again, no wizard", w.isDone())
    }
    @Test fun aFreshInstallIsNeverDone() {
        val w = W()
        assertFalse(w.isDone()); w.ca = true; assertFalse("CA alone, the filter never ran", w.isDone())
        assertEquals(SetupFlow.NOTIF, w.step())
    }
    @Test fun everyStartStateReachesTheEnd() {
        for (bits in 0 until 128) {
            val w = W().apply { notif = bits and 1 != 0; ca = bits and 2 != 0; running = bits and 4 != 0; battery = bits and 8 != 0; skipN = bits and 16 != 0; skipB = bits and 32 != 0; ran = running || bits and 64 != 0 }
            assertTrue("bits $bits", steps(w) <= 5)
        }
    }
}
