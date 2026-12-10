package com.ytfocus.app.proxy

import com.ytfocus.app.SrcPin
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOT COMPILED, NOT RUN. A stalled write to an origin is cut by closing the origin SSLSocket from the watch thread. Closing a TLS socket first tries to send a close alert on the very connection that is stuck.
 * The raw socket under it can be closed without that (a blocked write fails at once), but the pool kept no reference to it. MitmSession (client = raw socket) and Tunnel (plain sockets) already close the raw socket.
 * Pins: the pool remembers the raw socket of each TLS socket it connects, and the upload stall guard closes that one before the TLS socket.
 */
class StallCloseOrderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun strip(path: String) = File(path).readText().replace(Regex("\\s+"), "")

    @Test fun thePoolRemembersTheRawSocketUnderEachTlsSocket() {
        val s = strip("src/main/java/com/ytfocus/app/proxy/OriginPool.kt")
        assertTrue(s.contains("funraw(s:SSLSocket):java.net.Socket?"))
        assertTrue(SrcPin.between(s, "sslFactory().createSocket(plain,host,port,true)asSSLSocket", "startHandshake()").contains("rawOf[s]=plain"))
    }

    @Test fun theUploadStallGuardClosesTheRawSocketBeforeTheTlsOne() {
        val s = strip("src/main/java/com/ytfocus/app/proxy/Http1.kt")
        val cb = SrcPin.between(s, "StallGuardOut(srvOut,limits.uploadIdleMs){", "Watch.add(upGuard)")
        assertTrue(cb.contains("pool.raw("))
        assertTrue(cb.indexOf("pool.raw(") < cb.indexOf("sock?.close()"))
    }

    @Test fun theOtherGuardsStillCloseRawSockets() {
        assertTrue(strip("src/main/java/com/ytfocus/app/proxy/MitmSession.kt").contains("writeStallMs){try{client.close()}"))
        assertTrue(strip("src/main/java/com/ytfocus/app/proxy/Tunnel.kt").contains("closeBoth={try{up.close()}"))
    }
}
