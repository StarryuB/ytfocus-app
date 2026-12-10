package com.ytfocus.app.inject

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/** Validation of a downloaded list must not be bypassable by CSS comments or by compound selectors that still match every element. */
class FilterCssEverythingTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val base: String by lazy { File("../filters/filters.json").readText() }
    private fun withCss(css: String) = org.json.JSONObject(base).let { it.put("css", it.getString("css") + "\n" + css).toString() }

    @Test fun commentBeforeHtmlIsStillMatchEverything() {
        assertNull("comment glued to the selector hid the page", FilterList.parse(withCss("/*x*/html{display:none!important}")))
        assertNull(FilterList.parse(withCss("/*a*/ body /*b*/ {display:none!important}")))
        assertNull(FilterList.parse(withCss("a{}/*c*/:root{display:none!important}")))
    }

    @Test fun matchEverythingWithPseudoOrDescendantStar() {
        assertNull(FilterList.parse(withCss("html:not(.zz){display:none!important}")))
        assertNull(FilterList.parse(withCss("body *{display:none!important}")))
        assertNull(FilterList.parse(withCss("body>*{display:none!important}")))
        assertNull(FilterList.parse(withCss("html[lang]{display:none!important}")))
        assertNull(FilterList.parse(withCss("*:not(.zz){display:none!important}")))
    }

    @Test fun legitRulesStillAccepted() {
        assertNotNull(FilterList.parse(withCss("html.ytf-hide-x ytm-foo-renderer{display:none!important}")))
        assertNotNull(FilterList.parse(withCss("/* note */ ytd-comments:not(.keep){display:none!important}")))
        assertNotNull(FilterList.parse(withCss("html.ytf-hide-y[data-ytf-page=\"home\"] ytm-browse{display:none!important}")))
        assertNotNull(FilterList.parse(base))
    }
}
