package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Who is at fault for a body the app refuses, decided by its shape (FilterList.shapeOf). The distinction is the difference
 * between a row that tells the user "the filter list is broken, tap Retry" and one that says nothing because the network,
 * not the publisher, answered:
 *
 *   not JSON at all  -> OFFLINE : a captive portal page, a proxy error line, an empty body, a cut transfer, a body over the cap.
 *   JSON, not object -> REJECTED: null, [], [1,2], 42, "text", true. Something answered with JSON; a filter list is an object.
 *   JSON object      -> REJECTED when the signature or a required field is wrong (or the object has neither): the list is wrong.
 *
 * A bare word is not JSON even though org.json's tokener would read it as a string, and a value followed by text is not one
 * JSON document: "404 Not Found" must not classify as the number 404.
 */
class FilterBodyShapeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:Rule val tmp = TemporaryFolder()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun ver(v: Int) = base.replaceFirst(Regex("\"version\":\\s*\\d+"), "\"version\": $v")
    private fun sig(t: String) = "sig:" + t.hashCode()
    private val verify = { t: String, sg: String? -> sg == sig(t) }
    private val now = 1_800_000_000_000L

    private class Fixed(val body: String, val sig: String?) : FilterFetcher {
        override fun get(url: String, etag: String?): FilterFetcher.R = FilterFetcher.R.Ok(body, null, sig)
    }

    /** Shape as classified, and the outcome update() reports for it when it is the only answer, with a good signature available. */
    private fun classify(body: String): Pair<FilterList.Shape, FilterUpdater.Outcome> {
        val s = FilterStore(tmp.newFolder(), verify)
        s.save(ver(17), "\"e17\"", sig(ver(17)))
        var got: FilterList? = null
        val out = FilterUpdater.update(FilterList.parse(ver(17))!!, s, Fixed(body, sig(body)), now, true, listOf("u")) { got = it }
        assertNull("no body in this test may be applied", got)
        assertEquals("the cached list is untouched", 17, s.loadList()?.version)
        return FilterList.shapeOf(body) to out
    }

    @Test fun jsonThatIsNotAnObjectIsARejectedList() {
        /* valid JSON, wrong shape: a body that is not a list, so the list (or whatever sent it) is at fault, not the network */
        for (body in listOf("null", "[]", "[1,2]", "42", "\"text\"", "true", "false", "-0.5", "1e3")) {
            val (shape, out) = classify(body)
            assertEquals("shape of $body", FilterList.Shape.NOT_A_LIST, shape)
            assertEquals("outcome for $body", FilterUpdater.Outcome.REJECTED, out)
        }
    }

    @Test fun notJsonAtAllIsOffline() {
        /* the network answered: a portal page, a proxy line, an empty body, a bare word, trailing text after a number */
        for (body in listOf("", "   \n\t", "<html><body>Log in to Wi-Fi</body></html>", "upstream connect error", "404 Not Found",
                "a".repeat(FilterList.MAX_BYTES + 1), "[".repeat(10_000) + "]".repeat(10_000))) {
            val (shape, out) = classify(body)
            assertEquals("shape of ${body.take(16).ifEmpty { "(empty)" }}", FilterList.Shape.NOT_JSON, shape)
            assertEquals("outcome for ${body.take(16).ifEmpty { "(empty)" }}", FilterUpdater.Outcome.OFFLINE, out)
        }
    }

    @Test fun aCutListIsTheNetworkToo() {
        /* a transfer cut in the middle never parses: that is a network event, and the phone keeps the list it has */
        val cut = ver(18).let { it.substring(0, it.length * 6 / 10) }
        val (shape, out) = classify(cut)
        assertEquals(FilterList.Shape.NOT_JSON, shape)
        assertEquals(FilterUpdater.Outcome.OFFLINE, out)
    }

    @Test fun aJsonObjectIsAListAttemptWhateverIsWrongWithIt() {
        /* an object is a list attempt: the field rules and the signature decide, and both are rejections */
        val (shape, out) = classify("{}")
        assertEquals(FilterList.Shape.LIST, shape)
        assertEquals(FilterUpdater.Outcome.REJECTED, out)
        val bad = ver(18)
        val (shape2, out2) = FilterList.shapeOf(bad) to FilterUpdater.update(FilterList.parse(ver(17))!!,
            FilterStore(tmp.newFolder(), verify).also { it.save(ver(17), "\"e17\"", sig(ver(17))) },
            Fixed(bad, "sig:forged"), now, true, listOf("u")) {}
        assertEquals(FilterList.Shape.LIST, shape2)
        assertEquals("an object with a bad signature is a rejected list", FilterUpdater.Outcome.REJECTED, out2)
    }

    @Test fun aSignedObjectThisVersionCannotUseIsStillRejected() {
        /* signed by the maintainer, an object, but no css/selectors: a list this version cannot use, not the network */
        val (shape, out) = classify("{\"schema\":1,\"version\":99}")
        assertEquals(FilterList.Shape.LIST, shape)
        assertEquals(FilterUpdater.Outcome.REJECTED, out)
    }

    @Test fun aBomOrLeadingSpaceDoesNotChangeTheAnswer() {
        assertEquals(FilterList.Shape.LIST, FilterList.shapeOf("\uFEFF\uFEFF" + ver(18)))
        assertEquals(FilterList.Shape.LIST, FilterList.shapeOf(" \n\t" + ver(18)))
        assertEquals(FilterList.Shape.NOT_A_LIST, FilterList.shapeOf("\uFEFF null "))
        assertEquals(FilterList.Shape.NOT_JSON, FilterList.shapeOf("\uFEFF"))
    }
}
