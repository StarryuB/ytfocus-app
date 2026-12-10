package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class FgsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText().filterNot { it.isWhitespace() }
    }
    private val manifest: String by lazy {
        listOf(File("src/main/AndroidManifest.xml"), File("app/src/main/AndroidManifest.xml")).first { it.isFile }.readText()
    }

    /* startForegroundService gives the service about 10 s to call startForeground: CA load and proxy bind must not come first */
    @Test fun startForegroundComesBeforeTheProxyIsBuilt() {
        val fg = flat.indexOf("startForegroundCompat(buildRunningNotification(nm))")
        val px = flat.indexOf("valproxyOk=ensureProxy()")
        assertTrue(fg >= 0 && px >= 0)
        assertTrue("startForeground must come first", fg < px)
    }

    /* ytf-perf-startup: onCreate runs before onStartCommand, so a CA load / proxy bind in onCreate IS before startForeground (the test above only looks at onStartCommand).
       RED by reading on rc-1.39-r11 (onCreate called ensureProxy()); no run happened. */
    @Test fun onCreateDoesNotBuildTheProxyBeforeStartForeground() {
        val a = flat.indexOf("overridefunonCreate(){"); assertTrue(a >= 0)
        val b = Regex("(override|private|internal)fun").find(flat, a + 10)!!.range.first; assertTrue(b > a)   /* the next member of any kind: ensureProxy() is declared between onCreate and onStartCommand and is not onCreate's body */
        val body = flat.substring(a, b)
        assertFalse("onCreate must not call ensureProxy(): $body", body.contains("ensureProxy()"))
        assertFalse("onCreate must not construct a ProxyServer", body.contains("ProxyServer("))
    }
    @Test fun everyPathThatNeedsAProxyBuildsItInOnStartCommandAfterTheForegroundCall() {
        val calls = Regex("ensureProxy\\(\\)").findAll(flat).map { it.range.first }.toList()
        val decl = flat.indexOf("privatefunensureProxy():Boolean")
        assertTrue(decl >= 0)
        val uses = calls.filter { it != decl + "privatefun".length }   /* the declaration itself matches the regex too */
        assertEquals("one use: onStartCommand after startForeground", 1, uses.size)
        assertTrue(uses[0] > flat.indexOf("startForegroundCompat(buildRunningNotification(nm))"))
    }

    /* a restart the system refuses at startForeground: service stops itself, the user must still be told, once */
    @Test fun refusedForegroundAlertsOncePerEpisode() {
        val f = MemoryFlag(); var shown = 0
        WatchdogRestart.fgsRefused({ shown++ }, f)
        WatchdogRestart.fgsRefused({ shown++ }, f)
        assertEquals(1, shown); assertTrue(f.shown)
    }
    @Test fun aFailingAlertIsTriedAgain() {
        val f = MemoryFlag(); var tries = 0
        WatchdogRestart.fgsRefused({ tries++; throw IllegalStateException() }, f)
        assertFalse(f.shown)
        WatchdogRestart.fgsRefused({ tries++ }, f)
        assertEquals(2, tries); assertTrue(f.shown)
    }
    @Test fun serviceReportsARefusedForegroundWhenArmed() {
        assertTrue(flat.contains("if(StartFailPolicy.fgsRefusedAlert(Watchdog.isArmed(this),startedBySystem))WatchdogRestart.fgsRefused("))
    }

    /* pins: both types declared, both permissions, notifications permission, exact alarm */
    @Test fun manifestDeclaresTheForegroundTypesAndPermissions() {
        assertTrue(manifest.contains("android:foregroundServiceType=\"systemExempted|specialUse\""))
        for (p in listOf("FOREGROUND_SERVICE_SYSTEM_EXEMPTED", "FOREGROUND_SERVICE_SPECIAL_USE", "POST_NOTIFICATIONS", "USE_EXACT_ALARM", "RECEIVE_BOOT_COMPLETED"))
            assertTrue(p, manifest.contains("android.permission.$p"))
        assertTrue(manifest.contains("PROPERTY_SPECIAL_USE_FGS_SUBTYPE"))
    }
}
