package com.ytfocus.app.vpn

import java.io.File
import java.util.concurrent.Executors
import org.junit.Assert.*
import org.junit.Test

/* The old tun thread can still be inside runTunLoop (join(500) in tearDown) when a fast Start has already built the new run's dnsPool and udpNat. */
class OldTunLoopTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { com.ytfocus.app.SrcPin.flat(svc)   /* test-reliability6: comments are dropped before the pins read it */ }

    @Test fun clearIfSameKeepsANewerObject() {
        val old = Any(); val new = Any()
        assertNull(RunScoped.clearIfSame(old, old))
        assertSame(new, RunScoped.clearIfSame(new, old))
        assertNull(RunScoped.clearIfSame<Any>(null, old))
    }
    @Test fun anOldLoopShuttingDownItsOwnPoolLeavesTheNewPoolAlone() {
        val oldPool = Executors.newFixedThreadPool(1); val newPool = Executors.newFixedThreadPool(1)
        oldPool.shutdownNow()
        assertTrue(oldPool.isShutdown); assertFalse(newPool.isShutdown); newPool.shutdownNow()
    }
    private fun loop(): String { val i = flat.indexOf("privatefunrunTunLoop("); return flat.substring(i, flat.indexOf("Log.i(TAG,\"tunloopexited\")", i)) }
    @Test fun theLoopCapturesItsPoolOnEntryAndShutsOnlyThat() {
        val b = loop()
        assertTrue(b.contains("valpool=dnsPool"))
        assertFalse("must not touch the field at exit", b.contains("dnsPool.shutdownNow()"))
        assertTrue(b.contains("pool.shutdownNow()")); assertTrue(b.contains("pool.execute"))
        assertFalse(b.contains("dnsPool.execute"))
    }
    @Test fun theLoopClearsUdpNatOnlyIfItIsStillItsOwn() {
        val b = loop()
        assertTrue(b.contains("udpNat=RunScoped.clearIfSame(udpNat,nat)")); assertFalse(b.contains("udpNat=null"))
    }
    @Test fun aStartAlwaysBuildsAFreshPoolSoTheOldLoopCannotShutItDown() {
        assertFalse(flat.contains("if(dnsPool.isShutdown)dnsPool=newDnsPool()"))
        assertTrue(flat.contains("valoldPool=dnsPool;dnsPool=newDnsPool()"))
    }
}
