package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.*
import org.junit.Test

/** Every call that starts or stops the service from the Home screen goes through UiStart.call: a refused call (app just went to the background) must not end the process. Source pin, NOT COMPILED, NOT RUN. tools/boot-update-model-test.js has the model. */
class HomeStartGuardPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat: String by lazy { listOf(File("src/main/java/com/ytfocus/app/ui/HomeScreen.kt"), File("app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt")).first { it.isFile }.readText().filterNot { it.isWhitespace() } }

    @Test fun noBareServiceCallIsLeftInTheHomeScreen() {
        assertEquals("start button and consent result", 2, Regex(Regex.escape("UiStart.call({ContextCompat.startForegroundService(ctx,serviceIntent)}")).findAll(flat).count())
        assertEquals("stop button", 1, Regex(Regex.escape("UiStart.call({if(StopPolicy.needsForegroundStart(isStop=true))ContextCompat.startForegroundService(ctx,i)elsectx.startService(i)}")).findAll(flat).count())
        assertEquals("no other call", 3, Regex(Regex.escape("ContextCompat.startForegroundService(ctx,")).findAll(flat).count())
        assertEquals(1, Regex(Regex.escape("ctx.startService(")).findAll(flat).count())
    }
    @Test fun theThreeCallSitesAndTheConsentLaunchUseIt() { assertEquals(4, Regex(Regex.escape("UiStart.call(")).findAll(flat).count()) }
    @Test fun aRefusedStartShowsTheExistingStartErrorLine() { assertTrue(flat.contains("YtVpnService.lastError.value=R.string.vpn_failed")) }
}
