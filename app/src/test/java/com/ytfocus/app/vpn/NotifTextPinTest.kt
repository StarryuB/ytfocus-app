package com.ytfocus.app.vpn

import com.ytfocus.app.SrcPin
import com.ytfocus.app.SrcRoot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/* Notification text review. A notification title shows about 40 characters on one line and the collapsed text one line; the text must carry the meaning on its own (the title can be cut, and a private notice on the lock screen shows neither). The no-browser alert said "filter stopped" with a body that put "The filter did not start" at the end, after a long list of browsers that the collapsed line cuts off: it has its own short title and body. The service's id 2 alert re-pops at every crash cycle unless it is posted with setOnlyAlertOnce, like the helper's alerts. Source and resource pins. */
class NotifTextPinTest {
    @get:Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val svc: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt") }
    private val alerts: String by lazy { SrcPin.flatOf("src/main/java/com/ytfocus/app/vpn/WatchdogRestart.kt") }
    private fun strings(p: String): Map<String, String> =
        Regex("<string name=\"([^\"]+)\"[^>]*>(.*?)</string>", RegexOption.DOT_MATCHES_ALL).findAll(SrcRoot.file("src/main/res/$p/strings.xml").readText()).associate { it.groupValues[1] to it.groupValues[2] }

    @Test fun noBrowserAlertHasItsOwnShortTitleAndBody() {
        assertTrue(alerts.contains("funshowBrowserMissing(ctx:Context)=post(ctx,BROWSER_MISSING_ID,R.string.alert_browser_title,R.string.alert_browser_text,start=true)"))
        for (d in listOf("values", "values-vi")) {
            val s = strings(d)
            assertTrue("$d title", s.getValue("alert_browser_title").length in 5..32)
            assertTrue("$d text", s.getValue("alert_browser_text").length in 20..100)
        }
    }

    @Test fun serviceStoppedAlertDoesNotRePopEveryCycle() {
        val b = SrcPin.between(svc, "nm.notify(2,Notification.Builder(this,ALERT_CHANNEL_ID)", ".build())")
        assertTrue(b.contains(".setOnlyAlertOnce(true)"))
    }

    @Test fun everyNotificationTitleFitsOneLine() {
        for (d in listOf("values", "values-vi")) for ((k, v) in strings(d))
            if ((k.startsWith("alert_") && k.endsWith("_title")) || k == "notif_title") assertTrue("$d $k is ${v.length} chars", v.length <= 40)
    }

    @Test fun everyAlertTextUsesTheExpandedStyle() {
        assertTrue(alerts.contains("if(alertNeedsBig(t))b.setStyle(Notification.BigTextStyle().bigText(t))"))
        assertTrue("service id 2 and id 3 use BigTextStyle", SrcPin.count(svc, "Notification.BigTextStyle()") >= 2)
    }
}
