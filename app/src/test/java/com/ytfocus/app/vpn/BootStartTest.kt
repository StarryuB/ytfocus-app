package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/* BOOT_COMPLETED / MY_PACKAGE_REPLACED are exempt from background FGS start limits
   (developer.android.com .../fgs/restrictions-bg-start); on Android 15 the receiver may not start dataSync, camera,
   mediaPlayback, phoneCall, mediaProjection, microphone (about/versions/15/behavior-changes-15). The VPN service is
   systemExempted/specialUse, not in that list: start it at once, and keep the 20 s alarm only as the fallback when the start throws. */
class BootStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun filterOffDoesNothing() {
        var started = 0; var fb = 0
        BootStart.run(armed = false, start = { started++ }, fallback = { fb++ })
        assertEquals(0, started); assertEquals(0, fb)
    }
    @Test fun armedStartsNowAndSkipsTheAlarm() {
        var started = 0; var fb = 0
        BootStart.run(armed = true, start = { started++ }, fallback = { fb++ })
        assertEquals(1, started); assertEquals(0, fb)
    }
    @Test fun refusedStartFallsBackToTheAlarm() {
        var fb = 0
        BootStart.run(armed = true, start = { throw IllegalStateException("not allowed") }, fallback = { fb++ })
        assertEquals(1, fb)
    }
    @Test fun receiverNeverThrows() {
        BootStart.run(armed = true, start = { throw SecurityException("x") }, fallback = { throw RuntimeException("y") })
    }
}
