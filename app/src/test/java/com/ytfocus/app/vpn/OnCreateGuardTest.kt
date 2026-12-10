package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class OnCreateGuardTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* test-reliability4: ProcessStateRulePinTest */
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = listOf("", "app/").map { File(it + "src/main/java/com/ytfocus/app/vpn/" + p) }.first { it.exists() }.readText().replace(Regex("\\s+"), "")
    @Test fun theThreeStartupReadsAreGuardedBeforeStartForeground() {
        val s = flat("YtVpnService.kt")
        val i = s.indexOf("overridefunonCreate(){"); val j = s.indexOf("ensureProxy()", i)
        assertTrue(i > 0 && j > i)
        val b = s.substring(i, j)
        assertTrue(b.contains("runCatching{com.ytfocus.app.inject.Filters.init(applicationContext)}"))
        assertTrue(b.contains("runCatching{com.ytfocus.app.inject.Filters.refresh()}"))
        assertTrue(b.contains("runCatching{runBlocking{kotlinx.coroutines.withTimeoutOrNull(2_000L){Settings.configFlowStrict(this@YtVpnService).first()}?.let{FilterConfig.update(it)}}}"))
    }
}
