package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/* "The filter stopped and YouTube is unfiltered" is an incident: its channel is HIGH (heads-up). A channel's importance cannot be raised
   once created, so alerts move to a new channel id and the old one is deleted at start. */
class NotifChannelTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun flat(rel: String) = listOf("src/main/$rel", "app/src/main/$rel").map(::File).first { it.exists() }.readText().filterNot { it.isWhitespace() }
    private val HIGH = 4

    @Test fun alertsLiveInANewChannel() {
        assertEquals("ytfocus_alert2", NotifChannels.ALERTS)
        assertEquals("ytfocus_alert", NotifChannels.LEGACY_ALERTS)
        assertNotEquals(NotifChannels.LEGACY_ALERTS, NotifChannels.ALERTS)
    }
    @Test fun alertsAreHighImportance() = assertEquals(HIGH, NotifChannels.ALERTS_IMPORTANCE)
    @Test fun onlyTheLegacyAlertChannelIsDeleted() {
        assertEquals(listOf("ytfocus_alert"), NotifChannels.staleIds(listOf("ytfocus_vpn", "ytfocus_alert", "ytfocus_alert2")))
    }
    @Test fun theNewAndTheRunningChannelsAreNeverDeleted() {
        assertEquals(emptyList<String>(), NotifChannels.staleIds(listOf("ytfocus_vpn", "ytfocus_alert2")))
        assertEquals(emptyList<String>(), NotifChannels.staleIds(emptyList()))
        assertEquals(emptyList<String>(), NotifChannels.staleIds(listOf("other", "ytfocus_alert_x", "YTFOCUS_ALERT")))
    }

    @Test fun serviceAndWatchdogPostToTheNewChannelAtHighImportance() {
        for (f in listOf("YtVpnService.kt", "WatchdogRestart.kt")) {
            val s = flat("java/com/ytfocus/app/vpn/$f")
            assertTrue("$f id", s.contains("ALERT_CHANNEL_ID=NotifChannels.ALERTS"))
            assertTrue("$f importance", s.contains("NotifChannels.ALERTS_IMPORTANCE"))
            assertFalse("$f no default importance for alerts", s.contains("IMPORTANCE_DEFAULT"))
            assertFalse("$f no literal id", s.contains("\"ytfocus_alert\""))
        }
    }
    /** Pin: the running notification stays quiet. */
    @Test fun theRunningChannelStaysLow() {
        assertTrue(flat("java/com/ytfocus/app/vpn/YtVpnService.kt").contains("NotificationChannel(CHANNEL_ID,c.getString(R.string.notif_channel_running),NotificationManager.IMPORTANCE_LOW)"))
    }
    @Test fun homeNoteWatchesTheNewChannelNotTheOldOne() {
        val s = flat("java/com/ytfocus/app/vpn/NotifNote.kt")
        assertTrue(s.contains("getNotificationChannel(NotifChannels.ALERTS)"))
        assertFalse(s.contains("\"ytfocus_alert\""))
    }
    @Test fun theOldChannelIsDeletedWhenTheServiceOrTheAppStarts() {
        assertTrue(flat("java/com/ytfocus/app/vpn/YtVpnService.kt").contains("NotifChannels.migrate("))
        assertTrue(flat("java/com/ytfocus/app/MainActivity.kt").contains("NotifChannels.migrate("))
    }
    /** Pin: the state logic of the Home note is unchanged (an unknown importance counts as enabled; NONE on either channel does not). */
    @Test fun homeNoteLogicKeepsItsMeaning() {
        assertTrue(NotifNote.enabled(true, null, null))
        assertFalse(NotifNote.enabled(true, 0, 2))
        assertTrue(NotifNote.enabled(true, 4, 0))
        assertFalse(NotifNote.enabled(false, 4, 2))
        assertTrue(NotifNote.enabled(true, 4, 2))
    }

    /* Levels: only "the filter stopped" and "CA failed" are HIGH; "Auto-restart is off" and "turn YTFocus back on" go to their own DEFAULT channel. */
    @Test fun noticesHaveTheirOwnDefaultChannel() {
        assertEquals("ytfocus_info", NotifChannels.INFO)
        assertEquals(3, NotifChannels.INFO_IMPORTANCE)
        assertNotEquals(NotifChannels.ALERTS, NotifChannels.INFO)
        assertNotEquals("ytfocus_vpn", NotifChannels.INFO)
    }
    @Test fun noticesChannelIsNeverDeleted() {
        assertEquals(emptyList<String>(), NotifChannels.staleIds(listOf("ytfocus_info", "ytfocus_alert2", "ytfocus_vpn")))
        assertEquals(listOf("ytfocus_alert"), NotifChannels.staleIds(listOf("ytfocus_info", "ytfocus_alert")))
    }
    @Test fun consentNoticeUsesTheInfoChannelAndStoppedStaysHigh() {
        val s = flat("java/com/ytfocus/app/vpn/YtVpnService.kt")
        assertTrue(s.contains("INFO_CHANNEL_ID=NotifChannels.INFO"))
        val consent = s.substringAfter("privatefunnotifyConsentMissing()").substringBefore("setAutoCancel(true)")
        assertTrue(consent.contains("INFO_CHANNEL_ID")); assertTrue(consent.contains("NotifChannels.INFO_IMPORTANCE"))
        assertFalse(consent.contains("ALERT_CHANNEL_ID"))
        val stopped = s.substringAfter("privatefunnotifyStoppedIfUnexpected(revoked:Boolean=false,ep:Int?=null)").substringBefore("setAutoCancel(true)")
        assertTrue(stopped.contains("ALERT_CHANNEL_ID")); assertFalse(stopped.contains("INFO_CHANNEL_ID"))
    }
    @Test fun noAlarmNoticeUsesTheInfoChannelStoppedAndCaFailedStayHigh() {
        val s = flat("java/com/ytfocus/app/vpn/WatchdogRestart.kt")
        assertTrue(s.substringAfter("funshowNoAlarm(").substringBefore("funclearNoAlarm").contains("info=true"))
        assertFalse(s.substringAfter("funshow(").substringBefore("funshowCaFailed").contains("info=true"))
        assertFalse(s.substringAfter("funshowCaFailed(").substringBefore("constvalNOALARM_ID").contains("info=true"))
        assertTrue(s.contains("NotifChannels.INFO_IMPORTANCE"))
        assertTrue(s.contains("NotifChannels.ALERTS_IMPORTANCE"))
    }
    @Test fun noticesChannelHasAnEnglishAndAVietnameseName() {
        for (d in listOf("values", "values-vi")) {
            val f = listOf("src/main/res/$d/strings.xml", "app/src/main/res/$d/strings.xml").map(::File).first { it.exists() }.readText()
            assertTrue(d, f.contains("name=\"notif_channel_info\""))
        }
    }
}
