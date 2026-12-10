package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class PlainRelayTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    /* A plain-HTTP origin that accepts and never answers must not hold the relay thread forever. */
    @Test fun silentOriginEndsTheRelayAfterTheReadTimeout() {
        val origin = ServerSocket(0); val held = mutableListOf<Socket>()
        thread(isDaemon = true) { try { while (true) held.add(origin.accept()) } catch (_: Exception) {} }
        val front = ServerSocket(0)
        val browser = Socket("127.0.0.1", front.localPort); val client = front.accept()
        val done = CountDownLatch(1)
        thread(isDaemon = true) {
            try { relayPlainOnce(client, "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\n\r\n", { h, p -> Socket(h, p) }, 300) } catch (_: Exception) {}
            done.countDown()
        }
        assertTrue("relay must give up on a silent origin", done.await(3, TimeUnit.SECONDS))
        browser.close(); client.close(); front.close(); origin.close(); held.forEach { it.close() }
    }

    @Test fun answeringOriginIsRelayed() {
        val origin = ServerSocket(0)
        thread(isDaemon = true) { val c = origin.accept(); c.getInputStream().read(ByteArray(512)); c.getOutputStream().write("HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nhi".toByteArray()); c.close() }
        val front = ServerSocket(0)
        val browser = Socket("127.0.0.1", front.localPort); val client = front.accept()
        relayPlainOnce(client, "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\n\r\n", { h, p -> Socket(h, p) }, 2000)
        client.close()
        assertTrue(String(browser.getInputStream().readBytes()).endsWith("hi"))
    }

    /* Critique R11: a read timeout in the middle of an answer must not look like a complete close-delimited body. */
    @Test fun timeoutAfterPartialAnswerResetsTheClient() {
        val origin = ServerSocket(0); val held = mutableListOf<Socket>()
        thread(isDaemon = true) { try { val c = origin.accept(); held.add(c); c.getInputStream().read(ByteArray(512)); c.getOutputStream().write("HTTP/1.1 200 OK\r\nConnection: close\r\n\r\npartial".toByteArray()); c.getOutputStream().flush() } catch (_: Exception) {} }
        val front = ServerSocket(0)
        val browser = Socket("127.0.0.1", front.localPort); val client = front.accept()
        relayPlainOnce(client, "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\n\r\n", { h, p -> Socket(h, p) }, 300)
        browser.soTimeout = 3000
        var failure: Exception? = null
        try { browser.getInputStream().readBytes() } catch (e: Exception) { failure = e }
        assertNotNull("the browser must see an error, not a clean end", failure)
        assertFalse("relay left the client open", failure is java.net.SocketTimeoutException)
        browser.close(); client.close(); front.close(); origin.close(); held.forEach { it.close() }
    }

    @Test fun timeoutBeforeAnyByteAnswersWith504() {
        val origin = ServerSocket(0); val held = mutableListOf<Socket>()
        thread(isDaemon = true) { try { while (true) held.add(origin.accept()) } catch (_: Exception) {} }
        val front = ServerSocket(0)
        val browser = Socket("127.0.0.1", front.localPort); val client = front.accept()
        relayPlainOnce(client, "GET / HTTP/1.1\r\nHost: 127.0.0.1:${origin.localPort}\r\n\r\n", { h, p -> Socket(h, p) }, 300)
        client.close()
        browser.soTimeout = 3000
        assertTrue(String(browser.getInputStream().readBytes()).startsWith("HTTP/1.1 504"))
        browser.close(); front.close(); origin.close(); held.forEach { it.close() }
    }
}
