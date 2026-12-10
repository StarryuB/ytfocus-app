package com.ytfocus.app.proxy

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class ProxyTestPoolsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun closeAllForgetsThePoolsAndCanRunTwice() {
        ProxyTestPools.closeAll()
        TrackedPool(protect = {}); TrackedPool(protect = {})
        assertEquals(2, ProxyTestPools.count())
        ProxyTestPools.closeAll(); assertEquals(0, ProxyTestPools.count())
        ProxyTestPools.closeAll(); assertEquals(0, ProxyTestPools.count())
    }
    /** Every test class that builds a real pool through pool() closes it after each test. */
    @Test fun everyRelayTestClassClosesItsPools() {
        val dir = listOf("src/test/java/com/ytfocus/app/proxy", "app/src/test/java/com/ytfocus/app/proxy").map(::File).first { it.isDirectory }
        val bad = dir.listFiles { f -> f.name.endsWith("Test.kt") }!!.filter { f ->
            val s = f.readText()
            s.contains("= TrackedPool(") && !s.contains("ProxyTestPools.closeAll()")
        }.map { it.name }
        assertEquals(emptyList<String>(), bad)
        val raw = dir.listFiles { f -> f.name.endsWith("Test.kt") }!!.filter { it.readText().contains(Regex("fun pool\\([^)]*\\)\\s*=\\s*OriginPool\\(")) }.map { it.name }
        assertEquals("pool() helpers must build a TrackedPool", emptyList<String>(), raw)
    }
}
