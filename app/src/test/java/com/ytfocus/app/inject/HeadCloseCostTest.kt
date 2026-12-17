package com.ytfocus.app.inject

import com.ytfocus.app.Slow
import org.junit.Assert.*
import org.junit.Test

/**
 * The payload is spliced in on every page the proxy sees, so the search for the real `</head>` has to stay proportional to the page.
 * It was not: the scan looked for `--!>` again for every HTML comment, and a page that has no `--!>` (almost every page) paid a
 * whole-document scan per comment, which is quadratic in the comment count. A comment-heavy head is normal YouTube markup
 * (`<!--css-build:shady-->`), so the shape is reachable without anyone crafting it.
 *
 * The bound is 5x what the shape measured on the dev box; Slow.factor widens it on a loaded runner. What is asserted is that the
 * cost does not grow with the number of comments, not that a particular machine is fast.
 */
class HeadCloseCostTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private fun page(comments: Int) = "<!doctype html><html><head>" + "<!-- x -->".repeat(comments) + "</head><body></body></html>"

    private fun spliceMs(comments: Int): Pair<Long, String> {
        val html = page(comments)
        val payload = "<!--PAYLOAD-->"
        val t0 = System.nanoTime()
        val out = PageInjector.splice(html, payload)
        val ms = (System.nanoTime() - t0) / 1_000_000
        assertEquals("$comments comments: the payload did not land at the real </head>", PageInjector.headClose(html), out.indexOf(payload))
        return ms to out
    }

    @Test fun fiftyThousandCommentsDoNotCostSeconds() {
        /* warm up first: the first call in a JVM pays class loading and the JIT, and this case is about the shape, not the start-up */
        spliceMs(100)
        val before = PageInjector.bangSearches()
        val (ms, _) = spliceMs(50_000)
        val searches = PageInjector.bangSearches() - before
        /* the counter is the deterministic half of this case: one scan per page, whatever the comment count */
        assertTrue("50 000 comments cost $searches \"--!>\" lookups: the scan is per comment, not per page", searches <= 2)
        assertTrue(
            "splicing a page with 50 000 comments took ${ms}ms, over the bound of ${Slow.ms(1_000)}ms: the cost grows with the comment count",
            ms <= Slow.ms(1_000)
        )
    }

    @Test fun theCostDoesNotGrowWithTheCommentCount() {
        spliceMs(100)
        val small = spliceMs(1_000).first
        val big = spliceMs(20_000).first
        /* 20x the comments must not cost 20x the time: with one scan per page the two are within a few milliseconds of each other */
        assertTrue(
            "1 000 comments took ${small}ms and 20 000 took ${big}ms: 20x the comments, ${if (small > 0) big / small else big}x the time",
            big <= Slow.ms(1_000) && big <= small + Slow.ms(200)
        )
    }
}
