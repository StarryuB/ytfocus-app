package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * Heap OOM at a thread boundary. A heap OutOfMemoryError that leaves a pool thread is an uncaught Error: on Android it ends the app process
 * (no default handler is set in this app), and the VPN goes down until the watchdog restarts it. The proxy handler and the bridge worker catch it,
 * drop that one connection and keep running. Source pin (whitespace stripped) because the handlers are private. NOT COMPILED, NOT RUN; no red run happened.
 */
class HeapOomBoundaryTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(p: String) = listOf(File("src/main/java/com/ytfocus/app/$p"), File("app/src/main/java/com/ytfocus/app/$p")).first { it.isFile }.readText().filterNot { it.isWhitespace() }

    @Test fun proxyHandlerCatchesHeapOomAfterException() {
        val s = src("proxy/ProxyServer.kt")
        val h = s.indexOf("privatefunhandle(client:Socket)")
        assertTrue(h >= 0)
        val body = s.substring(h, minOf(s.length, h + 6000))
        val ex = body.indexOf("catch(e:Exception){ProxyLog.d(\"connectionended")
        val oom = body.indexOf("catch(e:OutOfMemoryError){")
        assertTrue("handler must catch OutOfMemoryError", oom > ex && ex >= 0)
        assertTrue("and still close the client", body.indexOf("finally{live.remove(client)", oom) > oom)
    }

    @Test fun bridgeWorkerCatchesHeapOomAndResetsTheFlow() {
        val s = src("vpn/TcpBridge.kt")
        val w = s.indexOf("privatefunworker(f:Flow)")
        assertTrue(w >= 0)
        val body = s.substring(w, minOf(s.length, w + 9000))
        /* the worker has several catch(e:OutOfMemoryError) (the upload thread start rethrow too): the one that resets the flow is the one followed by sendFinAndRst */
        val oomAt = Regex(Regex.escape("catch(e:OutOfMemoryError){")).findAll(body).map { it.range.first }.toList()
        assertTrue("worker must catch OutOfMemoryError", oomAt.isNotEmpty())
        val oom = oomAt.firstOrNull { body.indexOf("sendFinAndRst(f,\"out-of-memory\")", it) in it..(it + 400) } ?: -1
        assertTrue("one of the worker's OutOfMemoryError catches resets the flow", oom > 0)
        assertTrue(body.indexOf("finally{", oom) > oom)
    }
}
