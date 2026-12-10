package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pins: the Home status line, the start-error lines and the wizard notes are unbounded (lines = Int.MAX_VALUE).
 * A finite cap would ellipsize them at font scale 2.0 in EN and VI. Source scan that knows Label( calls
 * (balanced parentheses, never "fun Label"). Plain JUnit, no Robolectric. NOT COMPILED, NOT RUN (gradle paused).
 */
class UnboundedStatusLinesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val watch = Regex("vpn_running|vpn_cert_needed|vpn_on_idle|vpn_stopped|vpn_denied|vpn_failed|status_none|home_cert_missing|home_cert_paused|home_cert_expired|statusError|serviceError|cert_install_failed|cert_expiry_unknown")
    private val ctxWatch = Regex("statusError|serviceError")
    private val uiDir get() = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.exists() }

    internal class Call(val text: String, val ctx: String)

    internal fun calls(src: String): List<Call> {
        val out = mutableListOf<Call>()
        var at = src.indexOf("Label(")
        while (at >= 0) {
            val prev = if (at == 0) ' ' else src[at - 1]
            if (!(prev.isLetterOrDigit() || prev == '_' || src.substring(maxOf(0, at - 4), at) == "fun ")) {
                var d = 0; var end = -1
                for (j in at + 5 until src.length) { val c = src[j]; if (c == '(') d++ else if (c == ')') { d--; if (d == 0) { end = j; break } } }
                if (end > 0) out += Call(src.substring(at, end + 1), src.substring(maxOf(0, at - 80), at))
            }
            at = src.indexOf("Label(", at + 5)
        }
        return out
    }

    internal fun badOf(src: String): Pair<Int, Int> {
        val watched = calls(src).filter { watch.containsMatchIn(it.text) || ctxWatch.containsMatchIn(it.ctx) }
        val bad = watched.count { !it.text.contains("lines = Int.MAX_VALUE") || Regex("lines = \\d").containsMatchIn(it.text) }
        return watched.size to bad
    }

    @Test fun statusStartErrorAndWizardLinesAreUnbounded() {
        var total = 0
        for (name in listOf("HomeScreen.kt", "SetupScreen.kt", "CertScreen.kt")) {
            val (n, bad) = badOf(File(uiDir, name).readText())
            total += n
            assertEquals("$name: watched Label calls with a finite lines cap", 0, bad)
        }
        assertTrue("scan walked too few watched Label calls ($total): scan broken", total >= 8)
    }

    @Test fun scanFlagsAFiniteCapAndIgnoresTheDeclaration() {
        assertEquals(1, badOf("Label(stringResource(R.string.vpn_running), size = 14, lines = 2)").second)
        assertEquals(1, badOf("statusError?.let { Label(stringResource(it), size = 13, lines = 3) }").second)
        assertEquals(0, badOf("Label(stringResource(R.string.vpn_denied), lines = Int.MAX_VALUE, mod = Modifier.semantics { x })").second)
        assertTrue(calls("fun Label(text: String, lines: Int = 1)").isEmpty())
    }
}
