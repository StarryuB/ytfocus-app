package com.ytfocus.app.ui

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Source pins for the Home and Status page re-reads (NOT COMPILED, NOT RUN; same rules as tools/home-tail-audit.js). */
class HomeTailTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun src(n: String) = listOf(File("src/main/java/com/ytfocus/app/ui/$n"), File("app/src/main/java/com/ytfocus/app/ui/$n")).first { it.exists() }.readText().replace(Regex("\\s+"), " ")

    @Test fun homeClearsAnOldRefusalWhenTheFilterRuns() {
        assertTrue(src("HomeScreen.kt").contains("LaunchedEffect(isRunning) { if (isRunning) { denied = false; noDialog = false; if (!Settings.setWantOn(ctx, true)) wantFailed = true } }"))
    }

    @Test fun homeAndStatusReReadTheChangingState() {
        val s = src("HomeScreen.kt")
        assertTrue(s.contains("HomeReads.light(ctx, isRunning) }"))
        assertTrue(s.contains("HomeReads.light(ctx, running) }"))
        assertTrue(s.contains("delay(HomeReads.LIGHT_POLL_MS)"))
        assertTrue(s.contains("while (true) { val l = kotlinx.coroutines.withContext(Dispatchers.IO) { HomeReads.light(ctx, isRunning) }"))
        assertTrue(s.contains("notifOn = l.notifOn delay(HomeReads.LIGHT_POLL_MS) } } }"))
        val r = src("HomeReads.kt")
        assertTrue(r.contains("armed = com.ytfocus.app.vpn.Watchdog.isArmed(ctx)") && r.contains("down = com.ytfocus.app.vpn.Watchdog.consecutiveDown(ctx)") && r.contains("notifOn = runCatching { com.ytfocus.app.vpn.NotifNote.enabled(ctx) }"))
    }

    @Test fun certificateStateAndRetryFlagSurviveARotation() {
        val s = src("HomeScreen.kt")
        assertTrue(s.contains("var certInstalled by rememberSaveable { mutableStateOf<Boolean?>(caInstalledOverride) }"))
        assertTrue(s.contains("var caDays by rememberSaveable"))
        assertTrue(s.contains("var retryTapped by rememberSaveable"))
        assertTrue(s.contains("var certInstalled by rememberSaveable { mutableStateOf<Boolean?>(null) }"))
        assertTrue("the card reads the remembered value", s.contains("caNote(certInstalled, caDays"))
    }
}
