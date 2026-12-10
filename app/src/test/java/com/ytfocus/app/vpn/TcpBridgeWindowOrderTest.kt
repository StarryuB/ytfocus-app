package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/* Source pin (pure). RED before this lane: advWindow() was read before synchronized(output), so a stale small window could be written after the reopen ack. */
class TcpBridgeWindowOrderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat() = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/TcpBridge.kt") }.first { it.exists() }.readText().replace(Regex("\\s+"), "")

    @Test fun windowIsReadInsideTheOutputLock() {
        val s = flat()
        assertTrue(s.contains("withMss:Boolean=false,)=synchronized(output){sendSegBody(f,seq,ack,flags,data,off,len,withMss)}"))
    }

    @Test fun onlySendSegBodyBuildsThePacketAndItReadsTheWindowOnce() {
        val s = flat()
        assertEquals(1, s.split("put16(p,34,f.advWindow())").size - 1)
        val i = s.indexOf("privatefunsendSegBody(")
        assertTrue(i > 0 && s.indexOf("put16(p,34,f.advWindow())") > i)
    }
}
