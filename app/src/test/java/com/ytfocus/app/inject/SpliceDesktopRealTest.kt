package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * NOT COMPILED, NOT RUN (gradle gate). Real desktop www.youtube.com captures keep <custom-style> and <iron-iconset-svg> inside <head>, so the HTML parser closes
 * the head implicitly there and the literal </head> is 76-81 KB later. The payload must go right before the element that closed the head, i.e. stay in <head>.
 * Offsets are what tests/dom-regression/splice-diff-test.mjs (parse5 oracle) reports as head.endOffset for the same files. New: SpliceBomTest and
 * SpliceVectorsTest use small synthetic pages; this pins the three real ones.
 */
class SpliceDesktopRealTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun load(n: String) = GZIPInputStream(File("../tools/fixtures/$n").inputStream()).readBytes().toString(Charsets.UTF_8)
    private val p = "<style id=\"ytf-css\"></style>"

    private fun check(name: String, at: Int, before: String) {
        val html = load(name)
        assertEquals(name, at, PageInjector.headClose(html))
        assertTrue(name, html.startsWith(before, at))
        val out = PageInjector.splice(html, p)
        assertEquals(name, html.substring(0, at) + p + html.substring(at), out)
    }

    @Test fun liveDesktop() = check("watch-live-desktop.html.gz", 6491, "<custom-style")
    @Test fun mixDesktop() = check("watch-mix-desktop.html.gz", 1342, "<custom-style")
    @Test fun playerDesktop() = check("watch-player-desktop.html.gz", 1141, "<custom-style")
}
