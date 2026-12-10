package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* Swiping the app from Recents: the service must stay (manifest stopWithTask defaults to false, set explicitly), and where a
   maker kills the process anyway the 60 s watchdog is too slow: onTaskRemoved pulls the next alarm forward. */
class TaskRemovedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun runningArmedFilterPullsTheAlarmForward() {
        assertEquals(TaskRemovedPolicy.SOON_MS, TaskRemovedPolicy.rescheduleMs(running = true, stopRequested = false, armed = true))
        assertTrue(TaskRemovedPolicy.SOON_MS < Watchdog.INTERVAL_MS)
    }
    @Test fun userStoppedOrDisarmedOrNotRunningDoesNothing() {
        assertNull(TaskRemovedPolicy.rescheduleMs(running = true, stopRequested = true, armed = true))
        assertNull(TaskRemovedPolicy.rescheduleMs(running = true, stopRequested = false, armed = false))
        assertNull(TaskRemovedPolicy.rescheduleMs(running = false, stopRequested = false, armed = true))
    }
    @Test fun manifestKeepsTheServiceOnSwipe() {
        val m = File("src/main/AndroidManifest.xml").readText()
        val svc = m.substringAfter("android:name=\".vpn.YtVpnService\"").substringBefore(">")
        assertTrue(svc, svc.contains("android:stopWithTask=\"false\""))
    }
    @Test fun serviceOverridesOnTaskRemoved() {
        assertTrue(File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().contains("override fun onTaskRemoved"))
    }
}
