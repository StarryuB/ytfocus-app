package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Source pins for docs/FGS_PATHS.md. Every startForegroundService call must be answered by startForeground in time:
   the system gives the service a few seconds (the code comments say about 10 s). Guards, not RED: they pass on the
   base and fail when a new call site or a new early return appears in onStartCommand without a review. */
class FgsPathsPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun root(): File = listOf(File("src/main/java/com/ytfocus/app"), File("app/src/main/java/com/ytfocus/app")).first { it.isDirectory }
    private fun flat(rel: String) = File(root(), rel).readText().filterNot { it.isWhitespace() }
    private val svc: String by lazy { flat("vpn/YtVpnService.kt") }

    private fun count(text: String, needle: String) = Regex(Regex.escape(needle)).findAll(text).count()

    @Test fun startForegroundServiceHasExactlyTheKnownCallSites() {
        val per = root().walkTopDown().filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(root()).path.replace('\\', '/') to count(it.readText().filterNot { c -> c.isWhitespace() }, "startForegroundService(") }
            .filter { it.second > 0 }.toMap()
        assertEquals("one per start path: Setup 1, Home 3 (consent result, start button, stop guarded), Watchdog 3 (tick, boot, update), MainActivity 1 (the filter the user left on, brought back when the app opens)",
            mapOf("ui/SetupScreen.kt" to 1, "ui/HomeScreen.kt" to 3, "vpn/Watchdog.kt" to 3, "MainActivity.kt" to 1), per)
    }

    @Test fun stopAndRefreshAreNeverSentWithStartForegroundService() {
        val home = flat("ui/HomeScreen.kt")
        assertTrue(home.contains("if(StopPolicy.needsForegroundStart(isStop=true))ContextCompat.startForegroundService(ctx,i)elsectx.startService(i)"))
        assertFalse(StopPolicy.needsForegroundStart(isStop = true))
        assertTrue(flat("MainActivity.kt").contains("startService(Intent(this,YtVpnService::class.java).setAction(YtVpnService.ACTION_REFRESH_NOTIF))"))
        root().walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { f ->
            f.readLines().filter { it.contains("startForegroundService(") }.forEach {
                assertFalse("${f.name}: a refresh start must not use startForegroundService", it.contains("ACTION_REFRESH_NOTIF"))
                assertFalse("${f.name}: a stop must not use startForegroundService", it.contains("ACTION_STOP"))
            }
        }
        /* the notification action is a PendingIntent.getService, not getForegroundService */
        assertFalse(svc.contains("getForegroundService("))
    }

    @Test fun onStartCommandHasExactlyTheKnownExitsBeforeStartForeground() {
        val a = svc.indexOf("overridefunonStartCommand(")
        val fg = svc.indexOf("startForegroundCompat(buildRunningNotification(nm))", a)
        assertTrue(a >= 0 && fg > a)
        val before = svc.substring(a, fg)
        /* stop, refresh with a tun, refresh without a tun, ignored watchdog start, second start intent */
        assertEquals("a new early return before startForeground needs a review (docs/FGS_PATHS.md)", 5, count(before, "returnSTART_"))
        /* the second start intent returns only when a tun is open, that is a service that already called startForeground */
        assertTrue(before.contains("if(StartGate.step(vpnInterface!=null)==StartGate.Step.NOTHING)"))
        /* the ignored watchdog start answers the system first */
        val ign = before.substringAfter("watchdogstartafterStopignored")
        assertTrue(ign.indexOf("startForegroundCompat(") in 0 until ign.indexOf("returnSTART_NOT_STICKY"))
    }

    @Test fun nothingThatCanBlockRunsBetweenTheStartAndTheForegroundCall() {
        val a = svc.indexOf("overridefunonStartCommand(")
        val fg = svc.indexOf("startForegroundCompat(buildRunningNotification(nm))", a)
        val before = svc.substring(a, fg)
        for (heavy in listOf("ensureProxy()", "establish(", "Thread.sleep", "runBlocking", "ProxyServer("))
            assertFalse("$heavy before startForeground", before.contains(heavy))
    }
}
