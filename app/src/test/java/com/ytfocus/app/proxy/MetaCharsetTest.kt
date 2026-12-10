package com.ytfocus.app.proxy

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Written, NOT run (gradle paused). Pairs with tests/dom-regression/meta-charset-test.mjs. */
class MetaCharsetTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun page(meta: String) = "<!doctype html><html><head>$meta</head><body>nh\u1EA1c</body></html>".toByteArray(Charsets.UTF_8)

    @Test fun utf8MetaIsRewritable() {
        assertTrue(Http1.utf8Rewritable("text/html", page("<meta charset=\"utf-8\">")))
        assertTrue(Http1.utf8Rewritable("text/html", page("<meta charset=UTF8>")))
        assertTrue(Http1.utf8Rewritable("text/html", page("")))
    }

    @Test fun otherMetaCharsetIsNot() {
        for (m in listOf("<meta charset=\"gbk\">", "<meta charset=shift_jis>", "<meta charset='big5'>", "<meta http-equiv=\"Content-Type\" content=\"text/html; charset=iso-8859-1\">"))
            assertFalse(m, Http1.utf8Rewritable("text/html", page(m)))
    }

    @Test fun headerCharsetWinsOverMeta() {
        assertTrue(Http1.utf8Rewritable("text/html; charset=utf-8", page("<meta charset=\"gbk\">")))
    }
}
