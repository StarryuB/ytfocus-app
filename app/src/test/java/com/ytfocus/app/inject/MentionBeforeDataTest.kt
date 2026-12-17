package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/**
 * A page that mentions `ytInitialData = {` (or `ytInitialPlayerResponse = {`) BEFORE the real assignment must still have the
 * real one filtered.
 *
 * The scan in EmbeddedJson.rewriteVar takes the first whole-identifier occurrence that is followed by `=` and then `{`, and
 * skips past the brace-matched value. A mention in a `<title>`, an HTML comment or an attribute opens a brace that no `}` in
 * the page closes at its own level - unless a `}` that the scan sees at level 0 turns up later (a `}` inside a single-quoted
 * JS string, a regex literal or an HTML comment: the scan tracks only double quotes). Then the mention's "value" runs over
 * the real assignment, does not parse, and the scan steps past the real ytInitialData: the page is served unfiltered while the
 * payload is still injected, and the skip counter never fires because the mention itself was taken as the assignment.
 *
 * RED before the fix (EmbeddedJson.NotJson + PageInjector.filterEmbeddedCounted):
 *  - anUnreadableMentionInTheTitleKeepsTheRealDataFiltered   -> "nhac lofi" survives (the card is served)
 *  - anUnreadableMentionInAnAttributeKeepsTheRealDataFiltered -> same
 *  - thePlayerBlobIsStillStrippedAfterAMention                -> "endscreen" survives
 * GREEN after: the mention's text does not parse, the filter says so (NotJson), and the scan reads the next occurrence.
 *
 * The mention shapes are the ones a real page can carry without any attacker: the <title> of a search or watch page holds the
 * query / the video title, and YouTube's inline JS is full of single-quoted strings.
 */
class MentionBeforeDataTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun cfg() = FilterConfig.update(Config(keywords = listOf("nhac")))
    private fun card(id: String, t: String) = """{"videoRenderer":{"videoId":"$id","title":{"runs":[{"text":"$t"}]}}}"""
    private val data = "{\"contents\":[" + card("BLOCKME0", "nhac lofi") + "," + card("KEEPOK0", "python tutorial") + "]}"

    /** The `}` that closes the mention's brace: seen by the scan (it tracks double quotes only), not by a JS parser. */
    private val strayBrace = "<script>var re = '}';</script>"

    private fun page(head: String, after: String, body: String) =
        "<!doctype html><html><head>$head</head><body>$body$after</body></html>"

    private fun run(html: String): Pair<String, Int> { var n = 0; val o = PageInjector.filterEmbeddedCounted(html, false) { n++ }; return o to n }

    @Test fun theBaselinePageIsFiltered() {
        cfg()
        val (out, n) = run(page("", "", "<script>var ytInitialData = $data;</script>"))
        assertEquals(0, n)
        assertFalse("the blocked card must go", out.contains("BLOCKME0"))
        assertTrue("the other card must stay", out.contains("KEEPOK0"))
    }

    @Test fun anUnreadableMentionInTheTitleKeepsTheRealDataFiltered() {
        cfg()
        val h = page("<title>ytInitialData = { - YouTube</title>", strayBrace, "<script>var ytInitialData = $data;</script>")
        val (out, n) = run(h)
        assertEquals("the real assignment was filtered: not a skip", 0, n)
        assertFalse("blocked card still served: the mention swallowed the real ytInitialData", out.contains("BLOCKME0"))
        assertTrue("the other card must stay", out.contains("KEEPOK0"))
        assertTrue("the mention itself is left alone", out.contains("<title>ytInitialData = { - YouTube</title>"))
    }

    @Test fun anUnreadableMentionInAnAttributeKeepsTheRealDataFiltered() {
        cfg()
        val h = page("<meta content=\"ytInitialData = {\">", strayBrace, "<script>var ytInitialData = $data;</script>")
        val (out, n) = run(h)
        assertEquals(0, n)
        assertFalse(out.contains("BLOCKME0"))
        assertTrue(out.contains("KEEPOK0"))
    }

    @Test fun anUnreadableMentionInACommentKeepsTheRealDataFiltered() {
        cfg()
        val h = page("<script>/* ytInitialData = { */</script>", "<script>var re = /}/;</script>", "<script>var ytInitialData = $data;</script>")
        val (out, n) = run(h)
        assertEquals(0, n)
        assertFalse(out.contains("BLOCKME0"))
        assertTrue(out.contains("KEEPOK0"))
    }

    @Test fun thePlayerBlobIsStillStrippedAfterAMention() {
        FilterConfig.update(Config(hideEndscreen = true))
        val player = "{\"endscreen\":{\"x\":1},\"videoDetails\":{\"videoId\":\"KEEPOK0\"}}"
        val h = page("<title>ytInitialPlayerResponse = { - YouTube</title>", strayBrace,
            "<script>var ytInitialPlayerResponse = $player;</script>")
        val out = PageInjector.filterEmbeddedCounted(h, false) {}
        assertFalse("the end screen survived the mention", out.contains("endscreen"))
        assertTrue("the rest of the player blob stays", out.contains("KEEPOK0"))
    }

    /** processPlayerChecked is what tells the scan "this was the player blob" (filtered=true) from "this was not JSON I can use"
        (false): PageInjector only enters the player branch when one of its three switches is on, and only steps past the value
        when the text was understood. */
    @Test fun thePlayerBlobReportsWhetherItWasUnderstood() {
        FilterConfig.update(Config(hideEndscreen = false, hideEndcards = false, disableAutoplay = false))
        assertFalse("all three player switches off: nothing was asked of it",
            JsonFilter.processPlayerChecked("""{"endscreen":{}}""").filtered)
        FilterConfig.update(Config(hideEndscreen = true))
        val ok = JsonFilter.processPlayerChecked("""{"endscreen":{"x":1},"videoDetails":{"videoId":"KEEPOK0"}}""")
        assertTrue("parsed and stripped", ok.filtered)
        assertFalse("the end screen is gone", ok.text.contains("endscreen"))
        assertTrue("the rest stays", ok.text.contains("KEEPOK0"))
        assertFalse("cut off: not JSON, so the scan keeps looking", JsonFilter.processPlayerChecked("""{"endscreen":""").filtered)
    }

    /** Nothing is rewritten when the only assignment is unreadable, and it is still exactly one skip (the counter is what the app
        shows the user when pages go through unfiltered). */
    @Test fun aPageWhoseOnlyAssignmentIsUnreadableIsUntouchedAndCountedOnce() {
        cfg()
        val h = page("<title>ytInitialData = { - YouTube</title>", strayBrace, "<script>var ytInitialData = $data;</script>")
        val cut = h.substring(0, h.indexOf("KEEPOK0"))
        val (out, n) = run(cut)
        assertEquals("cut-off body: exactly one skip", 1, n)
        assertEquals("nothing to rewrite: the page comes back as it was", cut, out)
    }

    /** The contract itself: a rewrite function that rejects the first candidate makes the scan read the next occurrence, and a
        plain function (the one every existing caller passes) keeps the old "step past the value" behaviour. */
    @Test fun theScanKeepsLookingWhenTheFirstCandidateIsRejected() {
        val html = "ytInitialData = {\"a\":1}; ytInitialData = {\"b\":2}"
        val plain = EmbeddedJson.rewriteVar(html, "ytInitialData") { it.replace("1", "9").replace("2", "8") }
        assertEquals("a plain function rewrites every candidate", "ytInitialData = {\"a\":9}; ytInitialData = {\"b\":8}", plain)
        val seen = ArrayList<String>()
        val picky = EmbeddedJson.rewriteVar(html, "ytInitialData") {
            seen.add(it)
            if (it.contains("\"a\"")) throw EmbeddedJson.NotJson()
            it.replace("2", "8")
        }
        assertEquals("both candidates were read", listOf("{\"a\":1}", "{\"b\":2}"), seen)
        assertEquals("the rejected one is left byte-identical", "ytInitialData = {\"a\":1}; ytInitialData = {\"b\":8}", picky)
    }
}
