package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* The Home line says "Notifications are off: no alert if the filter stops." It is true only when the ALERTS channel is blocked or the system
   switch is off (Android 13 without POST_NOTIFICATIONS counts). A blocked running channel does not hide the alert, so it must not raise the line. */
class NotifNoteScopeTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(rel: String) = listOf("src/main/$rel", "app/src/main/$rel").map(::File).first { it.exists() }.readText().filterNot { it.isWhitespace() }

    @Test fun blockedRunningChannelAloneKeepsTheLineOff() {
        assertTrue(NotifNote.enabled(true, 3, 0))
        assertTrue(NotifNote.enabled(true, null, 0))
    }
    @Test fun theLineDoesNotReadTheRunningChannel() {
        assertFalse(flat("java/com/ytfocus/app/vpn/NotifNote.kt").contains("ytfocus_vpn"))
    }
    /** Pins. */
    @Test fun blockedAlertsChannelRaisesTheLine() {
        assertFalse(NotifNote.enabled(true, 0, 3))
        assertFalse(NotifNote.enabled(true, 0, null))
        assertFalse(NotifNote.enabled(true, 0, 0))
    }
    @Test fun systemSwitchOffRaisesTheLineWhateverTheChannelsSay() {
        assertFalse(NotifNote.enabled(false, null, null))
        assertFalse(NotifNote.enabled(false, 4, 2))
        assertFalse(NotifNote.enabled(false, 4, 0))
    }
    @Test fun lineReadsTheSystemSwitchAndTheAlertsChannel() {
        val s = flat("java/com/ytfocus/app/vpn/NotifNote.kt")
        assertTrue(s.contains("areNotificationsEnabled()"))
        assertTrue(s.contains("getNotificationChannel(NotifChannels.ALERTS)"))
        assertTrue(s.contains("getOrDefault(true)"))
    }
    @Test fun lineShowsOnlyWhileRunning() {
        assertTrue(NotifNote.show(enabled = false, running = true))
        assertFalse(NotifNote.show(enabled = false, running = false))
        assertFalse(NotifNote.show(enabled = true, running = true))
    }
}
