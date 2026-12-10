package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Constants named in the docs (relay 30 s, tunnel cap 128, offline backoff 1 h, 3 failures in 5 min, A6 90 s) match the code. */
class DocConstantsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(p: String) = listOf(File("../$p"), File(p)).first { it.isFile }.readText()
    private fun src(p: String) = listOf(File("src/main/java/com/ytfocus/app/$p"), File("app/src/main/java/com/ytfocus/app/$p")).first { it.isFile }.readText()
    private val notes = file("docs/RELEASE_NOTES_1.0.md")
    private val notesVi = file("docs/RELEASE_NOTES_1.0.vi.md")
    private val fault = file("docs/fault-paths-expected.md")

    @Test fun tunnelCap() {
        assertTrue(src("proxy/SlowGuards.kt").contains("MAX_TUNNELS = 128"))
        assertTrue(notes.contains("Tunnel cap 128") && fault.contains("Tunnel cap 128"))   /* the docs write it with a capital: a sentence start */
    }

    @Test fun offlineBackoffIsOneHour() {
        assertTrue(src("inject/FilterList.kt").contains("OFFLINE_RETRY_MS = 60L * 60 * 1000"))
        assertTrue(notes.contains("backs off 1 h") && fault.contains("backs off 1 h"))
    }

    @Test fun relayReadTimeoutIsThirtySeconds() {
        assertTrue(src("proxy/PlainRelay.kt").contains("PLAIN_READ_TIMEOUT_MS = 30_000"))
        assertTrue(notes.contains("30 s read timeout") && fault.contains("read timeout 30 s"))
    }

    @Test fun handshakeFailurePolicy() {
        val s = src("proxy/MitmFailPolicy.kt")
        assertTrue(s.contains("threshold: Int = 3") && s.contains("windowMs: Long = 5 * 60_000") && s.contains("tunnelMs: Long = 5 * 60_000"))
        assertTrue(fault.contains("3 handshake failures in 5 min tunnel the host for 5 min"))
    }

    @Test fun a6NinetySecondsIsAnAllowanceOverTheRestartTimer() {
        assertTrue(src("vpn/Watchdog.kt").contains("INTERVAL_MS = 60_000L"))
        for ((n, t) in listOf("TESTING.md" to file("TESTING.md"), "checklist" to file("docs/RC_CHECKLIST.md"), "notes" to notes))
            assertTrue("$n: 90 s must say it sits on the 60 s restart timer", t.contains("90 s") && t.contains("60 s restart timer") && t.contains("the tick while \"Block connections without VPN\" is on"))
        for ((n, t) in listOf("checklist vi" to file("docs/RC_CHECKLIST.vi.md"), "notes vi" to notesVi))
            assertTrue("$n", t.contains("90 s") && t.contains("bộ hẹn giờ 60 s") && t.contains("nhịp kiểm tra khi bật"))
    }
}
