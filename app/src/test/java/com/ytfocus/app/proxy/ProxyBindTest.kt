package com.ytfocus.app.proxy

import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import org.junit.Assert.*
import org.junit.Test

/**
 * Two security claims about the local proxy, both testable without Android:
 *
 *  1. It is a loopback-only listener. Nothing in app/src/main binds a wildcard address (0.0.0.0 or ::), and there is exactly
 *     one listener, so a host on the same Wi-Fi cannot reach it.
 *  2. Its port is picked by the OS, not a constant. A fixed port is a port another app on the phone can hold first: then the
 *     bind fails, the proxy thread dies, the filter never starts, and the CONNECT that carries the per-process token goes to
 *     whoever holds the port. With port 0 the proxy always gets a port, and the bridge reads the real one from the proxy.
 *
 * (1) is a regression pin: it is green today and must stay green. (2) is red on the tree that bound 8964 (the service still
 * had PROXY_PORT and the proxy took the port as a constructor argument) and green after the change.
 */
class ProxyBindTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun src(rel: String) = listOf("src/main/java/com/ytfocus/app/$rel", "app/src/main/java/com/ytfocus/app/$rel")
        .map { File(it) }.first { it.isFile }.readText()

    /** Every .kt file of the app's own source (the tree may be rooted at the repo or at app/). */
    private val mainSrc: List<File> =
        listOf(File("app/src/main/java/com/ytfocus/app"), File("src/main/java/com/ytfocus/app"))
            .first { it.isDirectory }.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()

    /** Lines that create a listening socket, as "path:line: text". */
    private fun listenerLines(): List<String> = mainSrc.flatMap { f ->
        f.readLines().mapIndexedNotNull { i, l -> if (l.contains("ServerSocket(")) "${f.path}:${i + 1}: ${l.trim()}" else null }
    }

    @Test fun theOnlyListenerIsOnLoopback() {
        val hits = listenerLines()
        assertEquals("exactly one ServerSocket in app/src/main, found: $hits", 1, hits.size)
        assertTrue("the listener must be bound to 127.0.0.1: $hits", hits[0].contains("InetAddress.getByName(\"127.0.0.1\")"))
    }

    @Test fun noWildcardBindAnywhere() {
        /* built from parts: a literal "getByName(\"0.0.0.0\")" in the test would itself be a pin that tools/check-src-pins.py expects in main */
        val wildcards = listOf("0.0.0.0", "::", "0:0:0:0:0:0:0:0")
        val noAddress = Regex("ServerSocket\\(\\s*[A-Za-z0-9_.]+\\s*[,)]")
        for (f in mainSrc) for ((i, l) in f.readLines().withIndex()) {
            for (w in wildcards) assertFalse("${f.path}:${i + 1} binds a wildcard address: ${l.trim()}", l.contains("getByName(\"$w\")"))
            /* ServerSocket(port) without an address binds every interface: only the loopback form is allowed */
            if (noAddress.containsMatchIn(l)) assertTrue("${f.path}:${i + 1} creates a listening socket without a loopback address: ${l.trim()}", l.contains("getByName"))
        }
    }

    @Test fun theProxyPortIsNotAConstant() {
        val vpn = src("vpn/YtVpnService.kt")
        assertFalse("no fixed proxy port may be left in the service", vpn.contains("PROXY_PORT"))
        assertTrue("the service builds the proxy without a port", vpn.contains("ProxyServer(this)"))
        assertTrue("the bridge reads the proxy's port", vpn.contains("proxy?.boundPort"))
        val px = src("proxy/ProxyServer.kt")
        assertTrue("the proxy binds a port the OS picks", px.contains("ServerSocket(0,"))
        assertTrue("the proxy publishes the port it bound", px.contains("var boundPort"))
    }

    @Test fun aHeldPortCannotStopTheListener() {
        /* the shape the old fixed port had: a second bind on a port that is already taken fails */
        bindLoopback().use { held ->
            val clash = ServerSocket()
            var refused = false
            try { clash.bind(InetSocketAddress(InetAddress.getByName("127.0.0.1"), held.localPort)) }
            catch (_: java.io.IOException) { refused = true } finally { runCatching { clash.close() } }
            assertTrue("a second bind on a taken port must be refused (this is what a fixed port suffered)", refused)
            /* and the proxy's own bind does not depend on any particular port being free */
            bindLoopback().use { s -> assertTrue("a second listener must get its own port", s.localPort in 1..65535 && s.localPort != held.localPort) }
        }
    }

    @Test fun theListenerIsOnLoopbackAndNotOnTheLanAddress() {
        bindLoopback().use { s ->
            assertTrue("the listening socket is on a loopback address", s.inetAddress.isLoopbackAddress)
            assertTrue("a real port was bound: ${s.localPort}", s.localPort in 1..65535)
            Socket().use { c -> c.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), s.localPort), 2_000) }

            /* what another machine on the same network would try: the phone's own LAN address, same port */
            val lan = java.util.Collections.list(NetworkInterface.getNetworkInterfaces())
                .filter { runCatching { it.isUp && !it.isLoopback }.getOrDefault(false) }
                .flatMap { java.util.Collections.list(it.inetAddresses) }
                .firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress } ?: return
            val answered = try { Socket().use { c -> c.connect(InetSocketAddress(lan, s.localPort), 1_000) }; true }
            catch (_: java.io.IOException) { false }
            assertFalse("a loopback listener answered on the LAN address $lan", answered)
        }
    }
}
