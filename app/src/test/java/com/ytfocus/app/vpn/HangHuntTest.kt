package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * NOT COMPILED, NOT RUN. YtVpnService.onCreate runs on the main thread and reads the saved settings with runBlocking { configFlow().first() }, which has no timeout: a DataStore read that never answers
 * (a stalled disk, a store whose scope is gone) holds the main thread until the system's service-start limit. The read must be bounded; the live follower started right after still applies the settings when they arrive.
 */
class HangHuntTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()   /* ProcessStateRulePinTest; it applies the deadline rule too */
    private fun src() = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "")

    @Test fun theMainThreadSettingsReadHasATimeout() {
        val s = src()
        val body = SrcPin.between(s, "runCatching{runBlocking{", "it)}}}")
        assertTrue(body.contains("kotlinx.coroutines.withTimeoutOrNull("))
        assertTrue(body.indexOf("withTimeoutOrNull(") < body.indexOf(".first()"))
        assertTrue(body.contains("FilterConfig.update("))
    }

    @Test fun theLiveFollowerIsStillStartedAfterIt() {
        val s = src()
        assertTrue(s.indexOf("runCatching{runBlocking{") < s.indexOf("SettingsStore.followConfig(sc,"))
    }
}
