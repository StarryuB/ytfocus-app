package com.ytfocus.app.proxy

import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A /__ytf_canary POST whose chunked body found no room in BodyBudget was answered 204 keep-alive while the rest of
 * the body was still unread in the stream: the next keep-alive request was then parsed out of leftover chunk bytes
 * (400, or worse). The same "body not read to its end" rule as a streamed upload applies: close after the answer.
 * NOT COMPILED, NOT RUN by the author; on the old code relay() returns true and the 204 says keep-alive.
 */
class Http1CanarySpillTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val injector = com.ytfocus.app.inject.HtmlProcessor { h, _, _ -> h }

    @Test fun aCanaryPostWithASpilledBodyIsAnsweredThenClosed() {
        BodyBudget.force(BodyBudget.limit())   /* no room: the first block over SMALL_BODY spills */
        try {
            val req = ("POST /__ytf_canary?note=x HTTP/1.1\r\nHost: www.youtube.com\r\nTransfer-Encoding: chunked\r\n\r\n9c40\r\n")
                .toByteArray(Charsets.ISO_8859_1)   /* the 40000 body bytes are never read: the spill ends the buffering at the size line */
            val out = ByteArrayOutputStream()
            val keep = Http1.relay(BufferedInputStream(ByteArrayInputStream(req)), out, "www.youtube.com",
                OriginPool(protect = {}), injector)
            assertFalse("the connection cannot carry another request: the rest of the body is unread", keep)
            assertTrue("the 204 announces the close", out.toString(Charsets.ISO_8859_1).contains("204 No Content\r\nConnection: close"))
        } finally { BodyBudget.resetForTest() }
    }
}
