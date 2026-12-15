package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/**
 * lane/home-a11y-order. Read statically: Home reads in tree order (heading, status line, Start/Stop, denied/start error + action, Attention rows,
 * "Status, N more", blocks/keywords/topics, certificate, always-on, language); buttons are 48 dp+ (Action 48, BigButton 52, Entry/Toggle 48);
 * value glyphs are hidden from TalkBack; Attention rows are merged live regions. Two real holes: (1) the status line was a live region on a
 * Row that did not merge its children, so the announcement depends on the service walking the subtree; (2) the Status page "nothing to report"
 * line appears after the (now off-main) certificate scan answers, but was not a live region. No new text.
 * RED: both scans fail on the old code. NOT RUN (no gradle).
 */
class HomeA11yOrderTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun file(vararg c: String) = c.map(::File).first { it.exists() }
    private fun src(p: String) = file("src/main/java/com/ytfocus/app/$p", "app/src/main/java/com/ytfocus/app/$p").readText()
    private fun flat(s: String) = s.replace(Regex("\\s+"), "")

    @Test fun statusLineRowMergesItsChildrenIntoOneLiveRegion() {
        val h = flat(src("ui/HomeScreen.kt"))
        assertTrue(h.contains("Modifier.heightIn(min=26.dp).semantics(mergeDescendants=true){if(!(isRunning&&certInstalled==null))liveRegion=LiveRegionMode.Polite}"))
    }
    @Test fun statusNoneAppearsAsALiveRegion() {
        val line = src("ui/HomeScreen.kt").lines().first { it.contains("R.string.status_none") }
        assertTrue(line, line.contains("liveRegion = LiveRegionMode.Polite"))
    }
    @Test fun touchTargetsStayAtLeast48dp() {
        val a = flat(src("ui/HexAtoms.kt"))
        assertTrue(a.contains("Modifier.heightIn(min=48.dp).widthIn(min=48.dp).spaceActivates(onClick)"))
        assertTrue(src("ui/HexTokens.kt").contains("ButtonMinDp = 52"))
        assertTrue(a.contains(".heightIn(min=HexTokens.RowMinDp.dp).padding(horizontal=16.dp,vertical=HexTokens.RowPadDp.dp)"))
    }
    @Test fun homeKeepsTheHeadingAndTheReadingOrder() {
        val h = src("ui/HomeScreen.kt")
        /* the status line may be hoisted into a slot above the call (it sits under the title, as in Hex), so the
           window starts at whichever comes first: the slot or the scaffold call. Reading order is what is asserted. */
        val start = listOf(Regex("""val caState = caNote"""), Regex("""val homeStatusSlot"""), Regex("""PageScaffold\(\s*"YTFocus""""))
            .mapNotNull { it.find(h)?.range?.first }.minOrNull() ?: -1
        assertTrue("Home still draws its status line and goes through PageScaffold", start >= 0)
        val home = h.substring(start, h.indexOf("fun BlocksPage"))
        val order = listOf("homeStatusLine(", "BigButton(", "startError?.let", "R.string.vpn_denied", "ErrorAction.RETRY", "val pick = pickAttention", "R.string.status_title", "R.string.section_blocks",
            "R.string.setup_cert", "R.string.always_on_title", "R.string.language")
        /* each marker is searched after the previous one: a string id can also be used earlier (always_on_title is the lockdown error action above the cards) */
        var from = 0; val at = order.map { m -> val i = home.indexOf(m, from); if (i >= 0) from = i; i }
        assertTrue("missing marker (in this order): $at", at.all { it >= 0 })
        assertEquals("reading order changed: $at", at.sorted(), at)
        assertTrue(src("ui/Page.kt").replace(Regex("\\s+"), "").contains("semantics{heading()}"))
    }
}
