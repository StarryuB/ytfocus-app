package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * A degenerate body must be classified as "did not pass" at every place the app parses JSON, and it must not take the filter
 * down with it: no throwable, no false "filtered" claim (which would tell the app the answer was cleaned when nothing was
 * read), and the next good body must still be filtered.
 *
 * Bodies tried at every entry point (the same five the filter-list lane uses): empty, `null`, whitespace only, cut off in the
 * middle of an object, and valid JSON that lacks the keys the reader needs.
 *
 * Entry points: the youtubei answer (/next, /browse, /search all arrive here), ytInitialData, ytInitialPlayerResponse, the
 * search-box suggest answer, the embedded assignment in an HTML page (which is where the end screen is stripped), the raw
 * rewriter, and the filter list itself.
 */
class DegenerateBodyTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun cfg() = FilterConfig.update(Config(keywords = listOf("nhac")))
    private fun card(id: String, t: String) = """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$t"}]}}}"""
    private val good = "{\"contents\":[" + card("BLOCKME0", "nhac lofi") + "," + card("KEEPOK0", "python") + "]}"

    private val degenerate = linkedMapOf(
        "empty" to "",
        "null" to "null",
        "whitespace" to "   \n\t  ",
        "cut-off" to "{\"contents\":[{\"videoRenderer\":{\"title\":{\"runs\":",
        "missing-keys" to "{\"a\":1}"
    )

    /** Bodies that are not JSON the reader can use: every one of them must come back untouched and reported as not filtered. */
    private val unreadable = listOf("empty", "null", "whitespace", "cut-off")

    private fun assertUntouched(what: String, inText: String, out: String) =
        assertEquals("$what must come back byte-identical", inText, out)

    @Test fun theYoutubeiAnswerIsNotClaimedAsFiltered() {
        cfg()
        for ((n, b) in degenerate) {
            val o = try { JsonFilter.processChecked(b) } catch (e: Throwable) { fail("$n threw $e"); return }
            assertUntouched("processChecked($n)", b, o.text)
            if (n in unreadable) assertFalse("processChecked($n) claimed the answer was read", o.filtered)
            assertEquals("process($n)", b, JsonFilter.process(b))
        }
        /* and the filter still works right after */
        assertFalse(JsonFilter.process(good).contains("BLOCKME0"))
    }

    @Test fun ytInitialDataIsNotClaimedAsFiltered() {
        cfg()
        for ((n, b) in degenerate) {
            val o = try { JsonFilter.processInitialDataChecked(b) } catch (e: Throwable) { fail("$n threw $e"); return }
            assertUntouched("processInitialDataChecked($n)", b, o.text)
            if (n in unreadable) assertFalse("processInitialDataChecked($n) claimed the data was read", o.filtered)
            assertEquals("processInitialData($n)", b, JsonFilter.processInitialData(b))
        }
        assertFalse(JsonFilter.processInitialData(good).contains("BLOCKME0"))
    }

    @Test fun thePlayerResponseIsNotClaimedAsFiltered() {
        FilterConfig.update(Config(hideEndscreen = true))
        for ((n, b) in degenerate) {
            val out = try { JsonFilter.processPlayer(b) } catch (e: Throwable) { fail("$n threw $e"); return }
            assertUntouched("processPlayer($n)", b, out)
        }
        assertFalse(JsonFilter.processPlayer("{\"endscreen\":{\"x\":1},\"v\":\"KEEPOK0\"}").contains("endscreen"))
    }

    @Test fun theSuggestAnswerIsLeftAlone() {
        cfg()
        for ((n, b) in degenerate) assertEquals("processSuggest($n)", b, JsonFilter.processSuggest(b))
        assertEquals("a bare array that is not the shape is left alone", "[1,2]", JsonFilter.processSuggest("[1,2]"))
        assertFalse("and the real shape still filters",
            JsonFilter.processSuggest("[\"q\",[[\"nhac lofi\",0],[\"python\",0]],{}]").contains("nhac lofi"))
    }

    @Test fun anEmbeddedAssignmentThatIsDegenerateIsLeftAlone() {
        cfg()
        for ((n, b) in degenerate) {
            val h = "<!doctype html><html><head></head><body><script>var ytInitialData = $b;</script></body></html>"
            val out = try { PageInjector.filterEmbeddedCounted(h, false) {} } catch (e: Throwable) { fail("$n threw $e"); return }
            assertUntouched("filterEmbeddedCounted($n)", h, out)
        }
        /* a page with a degenerate assignment first and a good one after it: the good one is still filtered (MentionBeforeDataTest) */
        val two = "<!doctype html><html><head></head><body><script>var ytInitialData = null;</script>" +
            "<script>var ytInitialData = $good;</script></body></html>"
        assertFalse(PageInjector.filterEmbeddedCounted(two, false) {} .contains("BLOCKME0"))
    }

    @Test fun theRawRewriterLeavesADegenerateBodyAlone() {
        cfg()
        for ((n, b) in degenerate) {
            val h = "var ytInitialData = $b;"
            assertUntouched("rewriteVar($n)", h, EmbeddedJson.rewriteVar(h, "ytInitialData") { JsonFilter.processInitialData(it) })
        }
    }

    @Test fun aDegenerateFilterListIsNotParsed() {
        for ((n, b) in degenerate) assertNull("FilterList.parse($n) returned a list", FilterList.parse(b))
        assertNull("null text", FilterList.parse(null))
        assertNull("a bare array", FilterList.parse("[]"))
        assertNotNull("the real list still parses", FilterList.parse(java.io.File("../filters/filters.json").readText()))
    }

}
