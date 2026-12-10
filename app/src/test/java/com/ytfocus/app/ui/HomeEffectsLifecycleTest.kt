package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source pins for two holes in how Home and Status run (docs/HOME_EFFECTS_MODEL.md):
 * 1. The 5 s loops (Home, Status) and the 30 s "minutes ago" clock are tied to the composition, which lives while the app is stopped, so they keep
 *    waking the main thread in the background. They must run inside repeatOnLifecycle(STARTED).
 * 2. isRunning and lastError are StateFlows whose value is known at once, but are collected with initial = false / null: the first frame of every new Home
 *    or Status shows the old state before it flips. collectAsState() with no initial reads .value.
 * NOT COMPILED, NOT RUN (gradle is paused). It fails on purpose until HomeScreen.kt is fixed.
 */
class HomeEffectsLifecycleTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun home() = com.ytfocus.app.SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
    private val stopped = "repeatOnLifecycle(Lifecycle.State.STARTED)"

    @Test fun homeFiveSecondLoopRunsOnlyWhileStarted() {
        val body = com.ytfocus.app.SrcPin.between(home(), "LaunchedEffect(isRunning){", "delay(5_000)")
        assertTrue(body.contains(stopped))
    }

    @Test fun statusFiveSecondLoopRunsOnlyWhileStarted() {
        val body = com.ytfocus.app.SrcPin.between(home(), "LaunchedEffect(running){", "delay(5_000)")
        assertTrue(body.contains(stopped))
    }

    @Test fun minutesAgoClockRunsOnlyWhileStarted() {
        val body = com.ytfocus.app.SrcPin.between(home(), "valagobyproduceState(", "delay(30_000)")
        assertTrue(body.contains(stopped))
    }

    @Test fun runningAndErrorStartFromTheirRealValue() {
        val s = home()
        assertTrue(!s.contains("isRunning.collectAsState(initial=false)") && !s.contains("lastError.collectAsState(initial=null)"))
        assertTrue(com.ytfocus.app.SrcPin.count(s, "YtVpnService.isRunning.collectAsState()") == 2)
        assertTrue(com.ytfocus.app.SrcPin.count(s, "YtVpnService.lastError.collectAsState()") == 2)
    }

    /* The 5 s light polls (armed, down count, Always-on, notification switch) are a second pair of loops with the same hole: the two pins above stop at
       delay(5_000), which is the evidence loop, so these never ran inside repeatOnLifecycle(STARTED) and kept reading prefs and binder state every 5 s
       while the app was stopped (the user is in the browser; the composition outlives onStop). Pinned by exact shape: the loop opens inside the started block. */
    @Test fun homeLightPollRunsOnlyWhileStarted() {
        assertTrue(home().contains("LaunchedEffect(isRunning){lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){vall=kotlinx.coroutines.withContext(Dispatchers.IO){HomeReads.light(ctx,isRunning)}"))
    }

    @Test fun statusLightPollRunsOnlyWhileStarted() {
        assertTrue(home().contains("LaunchedEffect(running){owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){while(true){vall=kotlinx.coroutines.withContext(Dispatchers.IO){HomeReads.light(ctx,running)}"))
    }
}
