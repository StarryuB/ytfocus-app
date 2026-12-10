package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LifecycleRacesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { com.ytfocus.app.SrcPin.flat(svc)   /* test-reliability6: comments are dropped before the pins read it */ }

    /* proxy dies after establish() but before the tun loop flag is set: VPN up, proxy dead, traffic swallowed */
    @Test fun proxyCrashBetweenEstablishAndTunFlagStillTearsDown() {
        assertTrue(RecoverGate.tunnelUp(vpnInterfaceSet = true, tunRunning = false))
        assertTrue(RecoverGate.tunnelUp(vpnInterfaceSet = false, tunRunning = true))
        assertFalse(RecoverGate.tunnelUp(vpnInterfaceSet = false, tunRunning = false))
    }
    @Test fun serviceUsesTunnelUpInRecover() { assertTrue(flat.contains("RecoverGate.tunnelUp(vpnInterface!=null,tunRunning)")) }

    /* proxy dead before establish (port in use) */
    @Test fun deadProxyBlocksTheTunnel() {
        assertFalse(StartGate.proxyUsable(threadAlive = false, stopped = false, died = false))
        assertFalse(StartGate.proxyUsable(threadAlive = true, stopped = true, died = false))
        assertFalse(StartGate.proxyUsable(threadAlive = true, stopped = false, died = true))
        assertTrue(StartGate.proxyUsable(threadAlive = true, stopped = false, died = false))
    }
    @Test fun serviceChecksTheProxyAfterEstablish() { assertTrue(flat.contains("StartGate.proxyUsable(")) }

    /* startBlocking returned without an exception and nobody stopped it */
    @Test fun unrequestedNormalExitOfTheProxyIsACrash() {
        assertTrue(RecoverGate.proxyExitIsCrash(threw = false, stoppedByUs = false))
        assertTrue(RecoverGate.proxyExitIsCrash(threw = true, stoppedByUs = false))
        assertFalse(RecoverGate.proxyExitIsCrash(threw = false, stoppedByUs = true))
    }

    /* OutOfMemoryError / StackOverflowError / NoClassDefFoundError are not Exception: the thread died silently */
    @Test fun proxyAndTunThreadsCatchThrowable() {
        assertTrue(flat.contains("catch(e:Throwable){Log.e(TAG,\"proxythreaddied:\"+e.javaClass.simpleName)"))
        assertTrue(flat.contains("catch(e:Throwable){recoverAfterCrash(\"tun\",tunEpoch)"))
    }

    /* the tun loop returns on read -1 or a read error and shuts DNS and the bridge down, but nothing tore the VPN down */
    @Test fun tunLoopReturningWhileRunningTearsDown() {
        assertTrue(flat.contains("valwhy=runTunLoop(pfd!!)"))
        assertTrue(flat.contains("if(TunReader.needsRecovery(why)){Log.e(TAG,\"tunloopendedunexpectedly:\$why\");recoverAfterCrash(\"tun\",tunEpoch)}"))
    }

    /* a language change with no tunnel must not stop a Start that is already queued */
    @Test fun refreshNotifStopsOnlyItsOwnStartId() {
        /* the REFRESH branch ends with stopSelf(startId), never plain stopSelf(), and returns before stopRequested is reset */
        val from = flat.indexOf("Kind.REFRESH"); assertTrue(from >= 0)
        val end = flat.indexOf("valfromWatchdog", from); assertTrue(end > from)
        val branch = flat.substring(from, end)
        assertTrue(branch, branch.contains("stopSelf(startId)returnSTART_NOT_STICKY}"))
        assertTrue(branch, !branch.contains("stopSelf()") && !branch.contains("stopRequested=false"))
        assertTrue(flat.indexOf("stopRequested=false", end) > end)
    }
}
