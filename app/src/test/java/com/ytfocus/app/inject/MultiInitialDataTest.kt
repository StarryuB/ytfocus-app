package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test

/** Several / look-alike ytInitialData assignments in one page: every real one is filtered, nothing else is touched. */
class MultiInitialDataTest {
    @get:org.junit.Rule val isolatedFilterState = com.ytfocus.app.proxy.IsolatedFilterState()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private fun card(id: String, t: String) = "{\"videoRenderer\":{\"videoId\":\"$id\",\"title\":{\"runs\":[{\"text\":${org.json.JSONObject.quote(t)}}]}}}"
    private fun data(vararg cards: String) = "{\"contents\":[" + cards.joinToString(",") + "]}"
    private fun run(html: String, name: String = "ytInitialData"): String {
        FilterConfig.update(Config(keywords = listOf("nhac")))
        return EmbeddedJson.rewriteVar(html, name) { JsonFilter.processInitialData(it) }
    }
    private fun gone(s: String, id: String) = !s.contains("\"$id\"")
    private val bad = card("BAD", "nhac bad"); private val good = card("GOOD", "meo")

    @Test fun twoAssignmentsAreBothFiltered() {
        val out = run("<script>var ytInitialData = ${data(bad, good)};</script><script>var ytInitialData = ${data(card("BAD2", "nhac 2"), good)};</script>")
        assertTrue(gone(out, "BAD")); assertTrue("second assignment must be filtered too (the last one wins in the browser)", gone(out, "BAD2")); assertTrue(out.contains("GOOD"))
    }
    @Test fun windowAssignmentAndVarAssignmentAreBothFiltered() {
        val out = run("<script>window[\"ytInitialData\"] = ${data(bad, good)};</script><script>var ytInitialData = ${data(card("BAD2", "nhac 2"))};</script>")
        assertTrue(gone(out, "BAD")); assertTrue(gone(out, "BAD2"))
    }
    @Test fun lookAlikeIdentifierIsNotTreatedAsTheVariable() {
        val legacy = "var ytInitialDataLegacy = ${data(card("LEG", "nhac legacy"))};"
        val out = run("<script>$legacy</script><script>var ytInitialData = ${data(bad, good)};</script>")
        assertTrue("real variable filtered", gone(out, "BAD"))
        assertTrue("look-alike identifier left alone", out.contains("\"LEG\""))
        val out2 = run("<script>var myytInitialData = ${data(card("PRE", "nhac pre"))};var ytInitialData = ${data(bad)};</script>")
        assertTrue(gone(out2, "BAD")); assertTrue(out2.contains("\"PRE\""))
    }
    @Test fun unterminatedMentionInACommentDoesNotHideTheRealOne() {
        val out = run("<script>// ytInitialData = {\"x\": \n var ytInitialData = ${data(bad, good)};</script>")
        assertTrue(gone(out, "BAD")); assertTrue(out.contains("GOOD"))
    }
    @Test fun nameInsideAStringOfTheJsonIsNotRescanned() {
        val tricky = card("TRICKY", "ytInitialData = {\"videoRenderer\": 1")
        val out = run("<script>var ytInitialData = ${data(bad, tricky, good)};</script>")
        assertTrue(gone(out, "BAD"))
        val json = out.substringAfter("var ytInitialData = ").substringBefore(";</script>")
        val root = org.json.JSONObject(json)
        assertEquals(2, root.getJSONArray("contents").length())
    }
    @Test fun literalAndObjectFormsInOnePage() {
        val lit = JsLiteral.encode(data(bad, good))
        val out = run("<script>var ytInitialData = '$lit';</script><script>var ytInitialData = ${data(card("BAD2", "nhac 2"), good)};</script>")
        assertFalse(JsLiteral.decode(out.substringAfter("var ytInitialData = '").substringBefore("';</script>"))!!.contains("\"BAD\""))
        assertTrue(gone(out, "BAD2"))
    }
    @Test fun playerResponseTwiceIsProcessedTwice() {
        FilterConfig.update(Config(hideEndscreen = true))
        val p = "{\"endscreen\":{\"a\":1},\"videoDetails\":{}}"
        val out = EmbeddedJson.rewriteVar("<script>var ytInitialPlayerResponse = $p;</script><script>var ytInitialPlayerResponse = $p;</script>", "ytInitialPlayerResponse") { JsonFilter.processPlayer(it) }
        assertFalse(out.contains("endscreen"))
    }
}
