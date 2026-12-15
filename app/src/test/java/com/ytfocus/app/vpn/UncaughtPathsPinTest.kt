package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Pins for docs/UNCAUGHT_PATHS.md. An uncaught throwable on any thread of the app ends the process, and the VPN service lives in it. Each site below ran with no catch of Throwable. */
class UncaughtPathsPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(rel: String): String =
        listOf(File("src/main/java/com/ytfocus/app/$rel"), File("app/src/main/java/com/ytfocus/app/$rel")).first { it.isFile }.readText()
    private fun flat(rel: String) = src(rel).filterNot { it.isWhitespace() }
    private val svc: String by lazy { flat("vpn/YtVpnService.kt") }

    @Test fun netChangeThreadCatchesThrowableAndStillResetsTheGate() {
        val b = svc.substringAfter("thread(name=\"ytfocus-netchange\")").substringBefore("privatefuncheckBrowserChange(")
        assertTrue("netchange: catch Throwable", b.contains("catch(e:Throwable)"))
        assertTrue("netchange: finally keeps resetting rebuildPending", b.contains("}finally{rebuildPending.set(false)}"))
    }

    @Test fun browserChangeThreadCatchesThrowableAndStillResetsTheGate() {
        val b = svc.substringAfter("thread(name=\"ytfocus-browserchange\")").substringBefore("privatefunusableBrowsers(")
        assertTrue("browserchange: catch Throwable", b.contains("catch(e:Throwable)"))
        assertTrue(b.contains("}finally{rebuildPending.set(false)}"))
    }

    @Test fun recoverThreadCatchesThrowable() {
        val b = svc.substringAfter("thread(name=\"ytfocus-recover\")").substringBefore("overridefunonStartCommand(")
        assertTrue("recover: catch Throwable", b.contains("catch(e:Throwable)"))
    }

    @Test fun applyNetIsolatesEachStep() {
        val b = svc.substringAfter("privatefunapplyNet(").substringBefore("privateval epoch".filterNot { it.isWhitespace() })
        assertEquals("five steps, five guards: one failing reset must not skip the others", 5, Regex("Uncaught\\.guard\\(").findAll(b).count())
    }

    /* The three NetworkCallback overrides (onAvailable/onLinkPropertiesChanged/onLost) are intentionally not
       unit-tested: they are glue on a live service (curNet + applyNet), their logic lives in NetChange.plan /
       NetChange.isStaleLost / linkHasV4 which have direct tests, and the guarded body is pinned below.
       (coverage campaign close, decided 2026-12-08) */
    @Test fun linkPropertiesCallbackIsGuarded() {
        val b = svc.substringAfter("overridefunonLinkPropertiesChanged(").substringBefore("curNet=null")
        assertTrue(b.contains("catch(e:Throwable)"))
    }

    @Test fun packageWatchReceiverIsGuarded() {
        val b = SrcPin.between(svc, "overridefunonReceive(c:Context,i:Intent){", "checkBrowserChange()")
        assertTrue(b.contains("Uncaught.guard("))
    }

    @Test fun taskRemovedIsGuarded() {
        val b = svc.substringAfter("overridefunonTaskRemoved(").substringBefore("overridefunonRevoke(")
        assertTrue(b.contains("Uncaught.guard("))
    }

    @Test fun everyManifestReceiverIsGuarded() {
        val w = src("vpn/Watchdog.kt")
        for (c in listOf("WatchdogReceiver", "ReplaceReceiver", "BootReceiver", "ExactAlarmReceiver")) {
            val b = w.substringAfter("class $c").substringBefore("\n}\n")
            assertTrue("$c.onReceive: Uncaught.guard", b.contains("Uncaught.guard("))
        }
    }

    @Test fun watchdogReceiverKeepsTheArmedGateFirstAndReschedulesAfterAFailure() {
        val b = src("vpn/Watchdog.kt").substringAfter("class WatchdogReceiver").substringBefore("\n}\n")
        assertTrue(b.contains("Uncaught.guard(\"watchdog receiver\""))
        assertTrue("a throw after bumpDown must not lose the next alarm", b.contains("runCatching { Watchdog.schedule(ctx, Watchdog.INTERVAL_MS) }"))
        assertTrue(b.substringAfter("override fun onReceive(").substringAfter("{").trimStart().startsWith("if (!Watchdog.isArmed(ctx) && !Watchdog.wantsOn(ctx)) return"))
    }

    @Test fun prewarmThreadCatchesThrowable() {
        val b = flat("proxy/ProxyServer.kt").substringAfter("name=\"ytf-prewarm\"").substringBefore("idleSweep=")
        assertTrue("prewarm: Throwable, not only OutOfMemoryError", b.contains("catch(e:Throwable)"))
    }

    @Test fun settingsWritesDoNotCrashOnAThrowingTransform() {
        val b = SrcPin.between(flat("data/Settings.kt"), "privatesuspendfunguarded(", "privatefunFlow<Preferences>.safe()")
        assertTrue(b.contains("catch(e:Exception)"))
        assertTrue("cancellation still propagates", b.contains("CancellationException"))
    }
}
