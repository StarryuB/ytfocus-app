package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Labels that appear or change while the screen is open must be polite live regions, or TalkBack says nothing.
 * Text scan of the ui sources (like StatusA11yTest): the line that draws each label, or one of the two lines
 * above it (a wrapping Box), must mention liveRegion.
 */
class LiveRegionCoverageTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }

    private val dynamic = listOf(
        "R.string.vpn_denied",            // Home and Setup step 3: the VPN dialog was refused
        "stringResource(it)",             // Home: the VPN service error (vpnError?.let)
        "R.string.cert_install_failed",   // Certificate screen
        "R.string.kw_truncated",          // keyword box over its limit (Keywords page and topic editor)
    )

    @Test fun dynamicLabelsAreLiveRegions() {
        val bad = mutableListOf<String>(); val hit = mutableSetOf<String>()
        for (f in ui.listFiles { it.extension == "kt" }!!) {
            val lines = f.readLines()
            lines.forEachIndexed { i, l ->
                if (l.trimStart().startsWith("internal fun") || l.trimStart().startsWith("/**")) return@forEachIndexed
                for (key in dynamic) if (l.contains(key) && (l.contains("Label(") || l.contains("BasicText(") || l.contains("note =") || l.contains("Entry("))) {
                    if (key == "stringResource(it)" && !l.contains("Label(")) continue
                    hit += key
                    val around = (maxOf(0, i - 2)..minOf(lines.size - 1, i + 2)).joinToString("\n") { lines[it] }
                    if (!around.let { it.contains("liveRegion") || it.contains("AttentionLive") }) bad += "${f.name}:${i + 1} $key"
                }
            }
        }
        assertTrue("dynamic keys never matched a label line: ${dynamic - hit} (scan broken)", hit.containsAll(dynamic))
        assertTrue("dynamic labels without a polite live region:\n" + bad.joinToString("\n"), bad.isEmpty())
    }

    /**
     * The lockdown note ("the internet is blocked while the filter is off") is an AttentionRow in the Home and Status cards.
     * So every AttentionRow call must sit in a Card whose modifier sets liveRegion, within the 5 lines above the call.
     */
    @Test fun attentionRowsAreInsideLiveRegionCards() {
        val bad = mutableListOf<String>(); var seen = 0
        /* AttentionLive wraps a row in its own polite live region (except quiet rows), so a call on the same line as AttentionLive is covered when that wrapper sets liveRegion */
        val liveWrapper = ui.listFiles { it.extension == "kt" }!!.map { it.readText() }.any { s -> s.indexOf("fun AttentionLive(").let { i -> i >= 0 && s.substring(i, minOf(s.length, i + 500)).contains("liveRegion = LiveRegionMode.Polite") } }
        for (f in ui.listFiles { it.extension == "kt" }!!) {
            val lines = f.readLines()
            lines.forEachIndexed { i, l ->
                if (!l.contains("AttentionRow(") || l.contains("fun AttentionRow(")) return@forEachIndexed
                seen++
                if (!((maxOf(0, i - 5)..i).joinToString("\n") { lines[it] }.contains("liveRegion") || (liveWrapper && l.contains("AttentionLive")))) bad += "${f.name}:${i + 1}"
            }
        }
        assertTrue("fewer than 2 AttentionRow calls found: Home card and Status card (scan broken)", seen >= 2)
        assertTrue("AttentionRow outside a polite live region card:\n" + bad.joinToString("\n"), bad.isEmpty())
    }
}
