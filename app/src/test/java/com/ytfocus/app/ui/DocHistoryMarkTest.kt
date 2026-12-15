package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** History docs say they are history, and the constants they still quote are the code's. */
class DocHistoryMarkTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File(p), File("../$p"), File("app/$p")).first { it.isFile }.readText()

    @Test fun historyDocsAreMarked() {
        for (p in listOf("docs/MEMORY.md", "docs/TESTED-LOG.md", "docs/SELECTOR-AUDIT.md")) assertTrue("$p lacks the history mark", file(p).lines().take(4).any { it.startsWith("> ") && (it.contains("History") || it.contains("history")) })
        assertTrue(file("docs/BUGS_FIXED.md").contains("History, may be out of date"))
    }

    @Test fun memoryDocConstantsMatchTheCode() {
        val h = file("src/main/java/com/ytfocus/app/proxy/Http1.kt")
        assertTrue(h.contains("LIMIT = 40L * 1024 * 1024") && h.contains("LIMIT = 16L * 1024 * 1024") && h.contains("SMALL_BODY = 32L * 1024"))
        assertTrue(h.contains("MAX_REWRITE = 6 * 1024 * 1024") && h.contains("MAX_REWRITE_JSON = 4 * 1024 * 1024") && h.contains("HTML_MEM_FACTOR = 8L") && h.contains("JSON_MEM_FACTOR = 12L"))
        assertTrue(h.contains("object RewriteGate") && h.contains("MIN_BYTES = 256L * 1024"))
        val sg = file("src/main/java/com/ytfocus/app/proxy/SlowGuards.kt")
        assertTrue(sg.contains("MAX_MITM_SESSIONS = 64") && sg.contains("MAX_TUNNELS = 128") && sg.contains("MAX_HANDLER_THREADS = MAX_TUNNELS + MAX_MITM_SESSIONS + 64"))
        assertTrue(file("src/main/java/com/ytfocus/app/vpn/TcpBridge.kt").contains("MAX_FLOWS = 256"))
        val v = file("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")
        assertTrue(v.contains("MAX_UDP_FLOWS = 64") && v.contains("DNS_THREADS = 8") && v.contains("DNS_QUEUE = 32"))
        assertTrue(file("docs/BUGS_FIXED.md").contains("is now 6 MiB") && file("docs/BUGS_FIXED.md").contains("is now 256"))
    }
}
