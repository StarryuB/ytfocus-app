package com.ytfocus.app.proxy

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * A browser that drops the socket during the handshake without a certificate alert is NOT counted as a rejection (pinned by ytf-FaultReviewTest.socketClosedMidHandshakeIsNotARejection,
 * docs/fault-paths-expected.md). No primary source in the repo says what Chrome or Cromite do with an untrusted CA, so the code stays and the limit is written down, EN and VI.
 * RED: neither KNOWN_LIMITS file has the line. NOT compiled, NOT run.
 */
class SilentCloseKnownLimitTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun doc(n: String) = listOf(File("docs/$n"), File("../docs/$n")).first { it.isFile }.readText()
    private fun line(t: String, key: String) = t.lines().filter { it.startsWith("- **") && it.contains(key) }

    @Test fun enAndViEachHaveOneSilentCloseLine() {
        assertEquals(1, line(doc("KNOWN_LIMITS.md"), "**Untrusted certificate, silent close.**").size)
        assertEquals(1, line(doc("KNOWN_LIMITS.vi.md"), "**Chứng chỉ chưa tin, đóng im lặng.**").size)
    }
    @Test fun lineMentionsTheRealCodePathAndTheNotChecked() {
        val en = line(doc("KNOWN_LIMITS.md"), "silent close").joinToString()
        assertTrue(en.contains("certificate alert") && en.lowercase().contains("not checked"))
        val vi = line(doc("KNOWN_LIMITS.vi.md"), "đóng im lặng").joinToString()
        assertTrue(vi.lowercase().contains("chưa kiểm"))
    }
}
