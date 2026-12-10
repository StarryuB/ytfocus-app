package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home: the four status-line states, the Attention card, focus order, one announcement per change. Source and string scans, no Compose run. */
class A11ySweep11Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = listOf(File("src/main/java/com/ytfocus/app/ui"), File("app/src/main/java/com/ytfocus/app/ui")).first { it.isDirectory }
    private val res = listOf(File("src/main/res"), File("app/src/main/res")).first { it.isDirectory }
    private fun home() = File(ui, "HomeScreen.kt").readText()
    private fun str(d: String, k: String) = Regex("""<string name="$k">(.*?)</string>""").find(File(res, "$d/strings.xml").readText())?.groupValues?.get(1)

    /* the cert store is read off the main thread: until it answers, a running filter would be announced as "on" and then corrected to "needs the certificate" */
    @Test fun statusLineIsNotAnnouncedBeforeTheCertStateIsKnown() {
        val h = home()
        assertTrue(Regex("""if \(!\(isRunning && certInstalled == null\)\) liveRegion = LiveRegionMode\.Polite""").containsMatchIn(h))
    }

    @Test fun fourStatesHaveDistinctPlainStrings() {
        val keys = listOf("vpn_running", "vpn_cert_needed", "vpn_on_idle", "vpn_stopped")
        for (d in listOf("values", "values-vi")) {
            val v = keys.map { str(d, it) }
            assertTrue("$d all present", v.none { it == null })
            assertEquals("$d distinct", 4, v.toSet().size)
            assertTrue("$d no glyphs or slashes", v.none { s -> s!!.any { it in "!✓…/<>" } })
        }
        val h = home()
        for (k in keys) assertTrue("status when covers $k", h.contains("R.string.$k"))
    }

    @Test fun decorativeIconsAreHiddenAndEachAttentionRowIsItsOwnLiveRegion() {
        val h = home()
        assertTrue(h.contains("Image(painterResource(R.drawable.ic_check), null,"))
        assertTrue(h.contains("Label(\"!\"") && Regex("""Label\("!"[^\n]*clearAndSetSemantics""").containsMatchIn(h))
        assertEquals(1, Regex("""AttentionLive\(.*?\) \{ AttentionRow\(a, caDays, evidence""").findAll(h).count())
        assertTrue(!Regex("""Card\(Modifier\.semantics \{ liveRegion""").containsMatchIn(h.substringAfter("val pick = pickAttention")))
    }

    /* reading order = composition order: status line, Start/Stop, Attention card, navigation rows, certificate, Always-on, language */
    @Test fun focusOrderTopToBottom() {
        val h = home().substringAfter("PageScaffold(\"YTFocus\")")
        val marks = listOf("homeStatusLine(", "BigButton(", "val pick = pickAttention", "R.string.section_blocks", "R.string.keywords_title", "R.string.topics_title", "R.string.setup_cert", "Entry(stringResource(R.string.always_on_title)", "R.string.language)")
        val pos = marks.map { h.indexOf(it) }
        assertTrue("all found: $pos", pos.none { it < 0 })
        assertEquals("order: $pos", pos.sorted(), pos)
    }
}
