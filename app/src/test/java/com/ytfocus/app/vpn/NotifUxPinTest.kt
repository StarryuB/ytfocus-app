package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* Notification review. (1) The browser-missing alert must run the start path when tapped: the Home error line lives in the process that failed, so a plain open of the app in a new process shows nothing about the browser. (2) A disarm (the user's Stop, a consent or browser give-up) ends the reason for the browser-missing and IPv6-only notices: it must clear both and reset the IPv6 episode flag. (3) The IPv6-only notice is posted once per episode, not at every start of a filter on that network. Source pins. */
class NotifUxPinTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val alerts: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt") }
    private val wd: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/Watchdog.kt") }

    @Test fun browserMissingAlertStartsTheFilterOnTap() {
        assertTrue(alerts.contains("funshowBrowserMissing(ctx:Context)=post(ctx,BROWSER_MISSING_ID,R.string.alert_browser_title,R.string.alert_browser_text,start=true)"))
    }

    @Test fun disarmClearsBothNoticesAndResetsTheIpv6Episode() {
        val d = SrcPin.between(wd, "fundisarm(ctx:Context,keepWantsOn:Boolean=false){", "@android.annotation.SuppressLint")
        assertTrue(d.contains("StopAlert.clearBrowserMissing(ctx)"))
        assertTrue(d.contains("StopAlert.clearIpv6Only(ctx)"))
        assertTrue(d.contains("putBoolean(IPV6_ALERTED,false)"))
    }

    @Test fun ipv6NoticeIsOncePerEpisode() {
        assertTrue(alerts.contains("funipv6Notice(dualStack:Boolean,flag:EpisodeFlag,show:()->Unit,clear:()->Unit)"))
        assertTrue(wd.contains("funipv6Flag(ctx:Context):EpisodeFlag"))
        val b = SrcPin.between(svc, "valtunEpoch=epoch.current()", "tunThread=thread(")
        assertTrue(b.contains("WatchdogRestart.ipv6Notice(establishedDualStack,Watchdog.ipv6Flag(this),{StopAlert.showIpv6Only(this)},{StopAlert.clearIpv6Only(this)})"))
        assertTrue(b.contains("StopAlert.clearBrowserMissing(this)"))
    }
}
