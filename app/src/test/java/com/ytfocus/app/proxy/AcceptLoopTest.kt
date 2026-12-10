package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException

/** One failed accept() (for example EMFILE under a burst of connections) must not end the proxy for good while the VPN keeps routing into it. */
class AcceptLoopTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private class Scripted(val steps: List<() -> Socket>) : ServerSocket() {
        var calls = 0
        @Volatile var closedFlag = false
        override fun isClosed() = closedFlag
        override fun accept(): Socket {
            val s = steps[calls++]
            return s()
        }
    }

    @Test fun transientAcceptErrorDoesNotStopTheLoop() {
        val handled = ArrayList<Socket>()
        lateinit var server: Scripted
        server = Scripted(listOf(
            { throw SocketException("Too many open files") },
            { Socket() },
            { server.closedFlag = true; throw SocketException("Socket closed") }
        ))
        acceptLoop(server, { handled.add(it) }, retryDelayMs = 1)
        assertEquals("connection after the transient error must still be served", 1, handled.size)
        assertEquals(3, server.calls)
    }

    @Test fun closedServerEndsTheLoop() {
        lateinit var server: Scripted
        server = Scripted(listOf({ server.closedFlag = true; throw SocketException("Socket closed") }))
        acceptLoop(server, { fail("no client expected") }, retryDelayMs = 1)
        assertEquals(1, server.calls)
    }

    @Test fun handlerFailureClosesThatClientOnlyAndLoopContinues() {
        var n = 0
        lateinit var server: Scripted
        server = Scripted(listOf({ Socket() }, { Socket() }, { server.closedFlag = true; throw IOException("closed") }))
        acceptLoop(server, { n++; if (n == 1) throw IllegalStateException("boom") }, retryDelayMs = 1)
        assertEquals(2, n)
    }

    @Test fun handlerExceptionIsLoggedAndTheLoopContinues() {
        val msgs = ArrayList<String>(); ProxyLog.sink = { msgs.add(it) }
        try {
            var n = 0
            lateinit var server: Scripted
            server = Scripted(listOf(
                { Socket() }, { Socket() },
                { server.closedFlag = true; throw SocketException("Socket closed") }
            ))
            acceptLoop(server, { n++; if (n == 1) throw IllegalStateException("boom") }, retryDelayMs = 1)
            assertEquals("the loop keeps serving after a handler error", 2, n)
            assertTrue("a swallowed handler error must leave a log line with the exception class: ${msgs}",
                msgs.any { it.contains("IllegalStateException") })
        } finally { ProxyLog.sink = null }
    }

    @Test fun rejectedExecutionEndsTheLoopWithALogLine() {
        val msgs = ArrayList<String>(); ProxyLog.sink = { msgs.add(it) }
        try {
            val server = Scripted(listOf({ Socket() }, { Socket() }))
            acceptLoop(server, { throw java.util.concurrent.RejectedExecutionException() }, retryDelayMs = 1)
            assertEquals(1, server.calls)
            assertTrue("ending the accept loop must be logged: ${msgs}", msgs.any { it.contains("rejected") })
        } finally { ProxyLog.sink = null }
    }
}
