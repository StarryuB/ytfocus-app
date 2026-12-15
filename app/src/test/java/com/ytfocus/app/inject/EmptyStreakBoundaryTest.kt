package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** the owner 2026-12-12: the app never ends a page it filtered. All nodes are REAL: lockupViewModel + continuationItemViewModel
 *  from the playlist-mobile capture batch-001, continuationItemRenderer from the watch-related capture batch-001, trimmed
 *  verbatim into src/test/resources/continuation-tokens.json. A hide keyword on the lockup title ("Specificity") empties
 *  every batch, and the continuation token must survive an unlimited number of fully emptied batches, in both token forms
 *  and in every position, so YouTube keeps asking and the next batch is pulled. */
class EmptyStreakBoundaryTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* also puts the deadline; FilterConfig and the empty streak are process-wide */
    private val tokens = JSONObject(javaClass.getResourceAsStream("/continuation-tokens.json")!!.readBytes().toString(Charsets.UTF_8))
    private val lockup get() = tokens.getJSONObject("lockup")
    private val vmToken get() = tokens.getJSONObject("viewModelToken")
    private val rToken get() = tokens.getJSONObject("rendererToken")
    @Before fun up() { FilterConfig.update(Config(keywords = listOf("Specificity"))); JsonFilter.resetEmptyStreak() }
    @After fun down() { JsonFilter.resetEmptyStreak() }

    private fun action(vararg elements: Any): JSONObject {
        val items = JSONArray(); for (e in elements) items.put(e)
        return JSONObject().put("appendContinuationItemsAction", JSONObject().put("continuationItems", items))
    }
    private fun wrap(vararg actions: JSONObject): String {
        val a = JSONArray(); for (x in actions) a.put(x)
        return JSONObject().put("onResponseReceivedActions", a).toString()
    }
    private fun batch(vararg elements: Any) = wrap(action(*elements))
    private fun hasVm(out: String) = out.contains("continuationItemViewModel")
    private fun hasR(out: String) = out.contains("continuationItemRenderer")

    @Test fun rendererTokenSurvivesManyEmptiedBatches() {
        repeat(40) { JsonFilter.process(batch(lockup, rToken)) }
        assertTrue("the renderer token must survive 40 fully emptied batches", hasR(JsonFilter.process(batch(lockup, rToken))))
    }

    @Test fun viewModelTokenSurvivesManyEmptiedBatches() {
        repeat(40) { JsonFilter.process(batch(lockup, vmToken)) }
        assertTrue("the view-model token must survive 40 fully emptied batches", hasVm(JsonFilter.process(batch(lockup, vmToken))))
    }

    @Test fun bothTokenFormsInOneResponseSurvive() {
        repeat(40) { JsonFilter.process(batch(lockup, vmToken)) }
        val out = JsonFilter.process(wrap(action(lockup, rToken), action(lockup, vmToken)))
        assertTrue("the renderer token must be kept", hasR(out))
        assertTrue("the view-model token in the second action must be kept", hasVm(out))
    }

    @Test fun nestedAndFirstPositionTokensSurvive() {
        repeat(40) { JsonFilter.process(batch(lockup, vmToken)) }
        assertTrue("a token nested in onResponseReceivedActions[1] must be kept", hasVm(JsonFilter.process(wrap(action(lockup), action(vmToken)))))
        assertTrue("a token at index 0 of continuationItems must be kept", hasVm(JsonFilter.process(batch(vmToken, lockup))))
    }

    @Test fun theStreakNeverEndsThePageEvenAfterAReset() {
        repeat(40) { JsonFilter.process(batch(lockup, vmToken)) }
        JsonFilter.resetEmptyStreak()
        assertTrue("after a reset the next emptied batch keeps its token", hasVm(JsonFilter.process(batch(lockup, vmToken))))
        repeat(40) { JsonFilter.process(batch(lockup, vmToken)) }
        assertTrue("and 40 more emptied batches still keep it", hasVm(JsonFilter.process(batch(lockup, vmToken))))
    }
}

