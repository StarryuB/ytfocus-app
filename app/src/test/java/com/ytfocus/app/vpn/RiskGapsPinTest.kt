package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import com.ytfocus.app.SrcRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* Two silent gaps the risk register named. (1) The watchdog gives up after the browser has been missing twice in a row; the only sign was an in-memory error line on Home, gone once the process dies. (2) A known network with no IPv4 at all gets the IPv4-only tun with no AAAA answers for YouTube, so YouTube fails closed and nothing said why. Both now post one notification, from the same service paths, and clear it when a filter is up on a usable network. Source pins, in the repo style. */
class RiskGapsPinTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val alerts: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt") }
    private fun res(p: String): String = SrcRoot.file("src/main/res/$p").readText()
    private fun str(p: String, key: String): String =
        Regex("<string name=\"$key\">(.*?)</string>", RegexOption.DOT_MATCHES_ALL).find(res(p))?.groupValues?.get(1) ?: throw AssertionError("$p has no $key")

    @Test fun failedNoBrowserStartAlertsOnceTheWatchdogIsDisarmed() {
        val b = SrcPin.between(svc, "funfailStart(", "StartFailPolicy.retryDelayMs(")
        val st = b.indexOf("abortStaleStart()")
        val a = b.indexOf("if(noBrowser&&!stopRequested&&!Watchdog.isArmed(this))runCatching{StopAlert.showBrowserMissing(this)}")
        assertTrue("failStart posts the browser-missing alert for a no-browser start that is not retried", a >= 0)
        assertTrue("after the stale branch, before the retry is scheduled", st in 0 until a)
        /* the no-browser branch disarms before it calls failStart (Critic15VpnTest pins that), so isArmed is already false then */
    }

    @Test fun browserMissingAlertUsesTheExistingTexts() {
        assertTrue(alerts.contains("funshowBrowserMissing(ctx:Context)=post(ctx,BROWSER_MISSING_ID,R.string.alert_browser_title,R.string.alert_browser_text"))
        assertTrue(alerts.contains("constvalBROWSER_MISSING_ID=6"))
        assertTrue(alerts.contains("funclearBrowserMissing("))
    }

    @Test fun ipv6OnlyAlertHasItsOwnIdAndTexts() {
        assertTrue(alerts.contains("constvalIPV6_ONLY_ID=7"))
        assertTrue(alerts.contains("funshowIpv6Only(ctx:Context)=post(ctx,IPV6_ONLY_ID,R.string.alert_ipv6_title,R.string.alert_ipv6_text,info=true)"))
        assertTrue(alerts.contains("funclearIpv6Only("))
    }

    @Test fun runningTunPostsOrClearsBothAlerts() {
        val b = SrcPin.between(svc, "valtunEpoch=epoch.current()", "tunThread=thread(")
        assertTrue(b.contains("StopAlert.clearBrowserMissing(this)"))
        assertTrue(b.contains("WatchdogRestart.ipv6Notice(establishedDualStack,"))   /* once per episode since the notification review: NotifUxPinTest and Ipv6NoticeTest pin the rest */
    }

    @Test fun ipv6StringsExistEnAndViAndStayShort() {
        for (p in listOf("values/strings.xml", "values-vi/strings.xml")) {
            val t = str(p, "alert_ipv6_title"); val x = str(p, "alert_ipv6_text")
            assertTrue("$p title ${t.length}", t.length in 5..32)
            assertTrue("$p text ${x.length}", x.length in 20..120)
        }
    }
}
