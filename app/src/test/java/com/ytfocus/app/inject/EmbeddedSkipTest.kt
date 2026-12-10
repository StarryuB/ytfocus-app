package com.ytfocus.app.inject

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/**
 * lane/outcome-filtered-r7, critique E7 + E12. SYNTHETIC. NOT COMPILED, NOT RUN (gradle paused).
 * E7: filterEmbeddedCounted fired onSkipped for any page that merely MENTIONS "ytInitialData" (in a string, a comment): only a real
 *     assignment that could not be filtered (cut off, not JSON, too deep) is a skip.
 * E12: an itemSectionRenderer whose contents were all blocked but that carries "continuations" keeps that token.
 */
class EmbeddedSkipTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @Before fun up() { FilterConfig.update(Config(keywords = listOf("badword"))) }
    private fun skips(html: String): Int { var n = 0; PageInjector.filterEmbeddedCounted(html, false) { n++ }; return n }
    private fun v(t: String) = """{"videoRenderer":{"title":{"runs":[{"text":"$t"}]}}}"""

    @Test fun mentionInAScriptStringIsNotASkip() {
        assertEquals(0, skips("<html><script>console.log('ytInitialData is gone')</script></html>"))
        assertEquals(0, skips("<html><!-- ytInitialData --><body>x</body></html>"))
        assertEquals(0, skips("<html><script>var x = \"window.ytInitialData\";</script></html>"))
    }
    @Test fun aRealAssignmentThatIsFilteredIsNotASkip() {
        assertEquals(0, skips("<script>var ytInitialData = {\"contents\":[${v("badword")},${v("fine")}]};</script>"))
    }
    @Test fun anAssignmentThatIsCutOffIsASkip() {
        assertEquals(1, skips("<script>var ytInitialData = {\"contents\":[${v("badword")},"))
    }
    @Test fun anAssignmentThatIsNotJsonIsASkip() {
        assertEquals(1, skips("<script>var ytInitialData = {not json at all};</script>"))
    }
    @Test fun filterOffNeverCounts() {
        /* Config() defaults hideShorts/hideMixes/hidePlaylist to true, which already needs the JSON filter: "off" means none of those and no keywords */
        FilterConfig.update(Config(hideShorts = false, hideMixes = false, hidePlaylist = false, hideInaptShelves = false))
        assertEquals(0, skips("<script>var ytInitialData = {not json at all};</script>"))
    }

    private fun section(contents: String, extra: String = "") = """{"contents":[{"itemSectionRenderer":{"contents":[$contents]$extra}}]}"""
    @Test fun emptiedSectionWithContinuationsKeepsTheToken() {
        val out = JsonFilter.process("""{"sectionListRenderer":${section(v("badword"), ""","continuations":[{"nextContinuationData":{"continuation":"TOK1"}}]""")}}""")
        assertTrue(out, out.contains("TOK1"))
    }
    @Test fun emptiedSectionWithoutContinuationsIsStillRemoved() {
        val out = JsonFilter.process("""{"sectionListRenderer":${section(v("badword"))}}""")
        assertFalse(out, out.contains("itemSectionRenderer"))
    }
    @Test fun sectionWithAnEmptyContinuationsListIsStillRemoved() {
        val out = JsonFilter.process("""{"sectionListRenderer":${section(v("badword"), ""","continuations":[]""")}}""")
        assertFalse(out, out.contains("itemSectionRenderer"))
    }
}
