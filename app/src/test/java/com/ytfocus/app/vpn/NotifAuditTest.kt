package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifAuditTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(p: String) = File("src/main/java/com/ytfocus/app/$p").readText().replace(Regex("\\s+"), "")

    // channel-level block (the user turned off only one of our channels)
    @Test fun blockedAlertsChannelCountsAsOff() = assertFalse(NotifNote.enabled(true, 0, 3))
    @Test fun blockedRunningChannelAloneIsNotOff() = assertTrue(NotifNote.enabled(true, 3, 0))
    @Test fun appLevelOffStaysOff() = assertFalse(NotifNote.enabled(false, 3, 2))
    @Test fun channelsNotCreatedYetAreFine() = assertTrue(NotifNote.enabled(true, null, null))
    @Test fun homeReadsTheChannelsToo() {
        val h = flat("ui/HomeScreen.kt")
        assertTrue(h.split("NotifNote.enabled(ctx)").size - 1 == 0)
        assertTrue(flat("ui/HomeReads.kt").split("NotifNote.enabled(ctx)").size - 1 == 1)
        assertFalse(h.contains("areNotificationsEnabled"))
        assertTrue(flat("vpn/NotifNote.kt").contains("getNotificationChannel("))
    }

    // swiped ongoing notification comes back
    @Test fun swipingTheRunningNotificationPostsItAgain() {
        val s = flat("vpn/YtVpnService.kt")
        assertTrue(s.contains("setDeleteIntent("))
        assertTrue(s.contains("Intent(this,YtVpnService::class.java).setAction(ACTION_REFRESH_NOTIF)"))
    }

    // lock screen
    @Test fun lockScreenShowsNothingOfTheRunningNoticeAndHidesAlertText() {
        val s = flat("vpn/YtVpnService.kt")
        assertTrue(s.contains("setVisibility(Notification.VISIBILITY_SECRET)"))
        assertTrue(s.split("setVisibility(Notification.VISIBILITY_PRIVATE)").size - 1 == 2)
        assertTrue(flat("vpn/WatchdogRestart.kt").contains("setVisibility(Notification.VISIBILITY_PRIVATE)"))
    }
}
