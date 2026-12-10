package com.ytfocus.app.inject

import org.json.JSONArray
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

/** Boundary pins for the empty-streak dead-feed cut across both continuation token forms. All nodes are REAL:
 *  lockupViewModel + continuationItemViewModel from the playlist-mobile capture batch-001, continuationItemRenderer from
 *  the watch-related capture batch-001, trimmed verbatim into src/test/resources/continuation-tokens.json. A hide keyword
 *  on the lockup title ("Specificity", from the capture) empties every batch; EMPTY_STREAK_MAX=5, so the 6th emptied batch
 *  is the one that must cut. */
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

    /* (1) mixed token forms: the streak counts emptied responses, never tokens, so it must accumulate across forms,
     *     and the cut at the 6th must remove whichever form that batch carries. */
    @Test fun streakAcrossFormsCutRemovesViewModelAtSixth() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { JsonFilter.process(batch(lockup, rToken)) }
        val out = JsonFilter.process(batch(lockup, vmToken))
        assertFalse("6th emptied batch (view-model token) after 5 renderer-token batches must be cut", hasVm(out))
    }

    @Test fun streakAcrossFormsCutRemovesRendererAtSixth() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { JsonFilter.process(batch(lockup, vmToken)) }
        val out = JsonFilter.process(batch(lockup, rToken))
        assertFalse("6th emptied batch (renderer token) after 5 view-model-token batches must be cut", hasR(out))
    }

    @Test fun oneResponseWithBothTokenFormsLosesBoth() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { JsonFilter.process(batch(lockup, vmToken)) }
        val out = JsonFilter.process(wrap(action(lockup, rToken), action(lockup, vmToken)))
        assertFalse("renderer token must be cut when the streak fires", hasR(out))
        assertFalse("view-model token in the second action must be cut when the streak fires", hasVm(out))
    }

    /* (2) token position: not the last element of appendContinuationItemsAction. */
    @Test fun tokenNestedInSecondActionIsCut() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { JsonFilter.process(batch(lockup, vmToken)) }
        val out = JsonFilter.process(wrap(action(lockup), action(vmToken)))
        assertFalse("token nested in onResponseReceivedActions[1] must be cut", hasVm(out))
    }

    @Test fun tokenFirstInArrayIsCut() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { JsonFilter.process(batch(lockup, vmToken)) }
        assertFalse("token at index 0 of continuationItems must be cut", hasVm(JsonFilter.process(batch(vmToken, lockup))))
    }

    /* (3) resetEmptyStreak between responses: no streak leaks across. */
    @Test fun resetDropsTheStreak() {
        repeat(JsonFilter.EMPTY_STREAK_MAX) { JsonFilter.process(batch(lockup, vmToken)) }
        JsonFilter.resetEmptyStreak()
        val sixth = JsonFilter.process(batch(lockup, vmToken))
        assertTrue("after resetEmptyStreak the next emptied batch must keep its token (streak restarts)", hasVm(sixth))
        repeat(JsonFilter.EMPTY_STREAK_MAX - 1) { JsonFilter.process(batch(lockup, vmToken)) }
        val eleventh = JsonFilter.process(batch(lockup, vmToken))
        assertFalse("the 6th emptied batch AFTER the reset must be cut", hasVm(eleventh))
    }
}
