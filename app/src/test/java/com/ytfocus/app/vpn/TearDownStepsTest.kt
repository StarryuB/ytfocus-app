package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TearDownStepsTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy {
        listOf(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt"), File("app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt")).first { it.isFile }.readText()
    }
    private val flat: String by lazy { svc.filterNot { it.isWhitespace() } }

    @Test fun aThrowingStepDoesNotSkipTheNextOnes() {
        val ran = ArrayList<String>(); val seen = ArrayList<String>()
        val t = TearDownSteps { n, _ -> seen += n }
        t.step("proxy") { throw IllegalStateException("boom") }
        t.step("tun") { ran += "tun" }
        t.step("stop") { ran += "stop" }
        assertEquals(listOf("tun", "stop"), ran)
        assertEquals(listOf("proxy"), t.failed); assertEquals(listOf("proxy"), seen)
    }
    @Test fun everyStepCanFailAndNoneEscapes() {
        val t = TearDownSteps()
        for (i in 1..5) t.step("s$i") { throw RuntimeException("x$i") }
        assertEquals(5, t.failed.size)
    }
    @Test fun noFailureReportsNothing() { val t = TearDownSteps(); t.step("a") {}; assertTrue(t.failed.isEmpty()) }
    @Test fun errorsThatAreNotExceptionsAreCaughtToo() { val t = TearDownSteps(); t.step("a") { throw NoClassDefFoundError("x") }; assertEquals(listOf("a"), t.failed) }

    /* the service: every effect of tearDown is a step, in the order tun fd -> thread -> foreground -> stopSelf -> isRunning=false */
    @Test fun serviceRunsEachTearDownEffectAsAStep() {
        val i = flat.indexOf("privatefuntearDown("); assertTrue(i >= 0)
        val body = flat.substring(i, flat.indexOf("overridefunonRevoke", i))
        for (k in listOf("TearDownSteps", "step(\"proxy\")", "step(\"proxyThread\")", "step(\"tunfd\")", "step(\"foreground\")", "step(\"stopSelf\")", "step(\"isRunning\")"))
            assertTrue("missing $k", body.contains(k))
        assertFalse("proxy?.stop() must be inside a step", Regex("(^|[^{])proxy\\?\\.stop\\(\\)").containsMatchIn(body.replace("step(\"proxy\"){proxy?.stop()}", "")))
        assertTrue(body.indexOf("step(\"tunfd\")") < body.indexOf("step(\"foreground\")"))
        assertTrue(body.indexOf("step(\"stopSelf\")") < body.indexOf("step(\"isRunning\")"))
    }
}
