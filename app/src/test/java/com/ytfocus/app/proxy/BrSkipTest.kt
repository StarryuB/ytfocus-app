package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* The proxy asks origins for "gzip, identity" only, but if an origin still answers br (or zstd)
   the body cannot be rewritten and the page would go through unfiltered. That must be logged
   loud (br-skip), never silent. */
class BrSkipTest {
    @get:org.junit.Rule val proxyStateRule = com.ytfocus.app.proxy.ProxyStateRule()
    @Test fun brotliIsNotDecoded() {
        assertNull(Http1.decodeForRewrite("br", "not-brotli".toByteArray()))
        assertNull(Http1.decodeForRewrite("zstd", "x".toByteArray()))
    }

    @Test fun relayLogsBrSkip() {
        val src = listOf("src/main/java/com/ytfocus/app/proxy/Http1.kt",
                         "app/src/main/java/com/ytfocus/app/proxy/Http1.kt").map(::File).first { it.exists() }.readText()
        assertTrue("unrewritten target pages must log br-skip", src.contains("br-skip"))
    }
}
