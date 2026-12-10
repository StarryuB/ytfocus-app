package com.ytfocus.app.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UX round 3: Status row first in the second card, tappable notification note, Cert expiry line, plural expiry text, one redirect note on Blocks. */
class UxRound3Test {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val ui = File("src/main/java/com/ytfocus/app/ui")
    private fun src(n: String) = File(ui, n).readText()
    private fun res(d: String) = File("src/main/res/$d/strings.xml").readText()

    @Test fun statusRowCountsWhatDidNotFitInTheAttentionCard() {
        val t = src("HomeScreen.kt")
        assertTrue(t.contains("R.plurals.status_n_more, pick.more, pick.more"))
        assertTrue("no Status row in the second card any more", !t.contains("R.plurals.status_n_notes"))
    }

    @Test fun notificationNoteOpensAppNotificationSettings() {
        val t = src("HomeScreen.kt")
        assertTrue(t.contains("ACTION_APP_NOTIFICATION_SETTINGS"))
        assertTrue(t.contains("EXTRA_APP_PACKAGE"))
    }

    @Test fun expiryUnknownCoversBothSentinels() {
        assertTrue(caExpiryUnknown(Int.MAX_VALUE)); assertTrue(caExpiryUnknown(Int.MIN_VALUE))
        assertFalse(caExpiryUnknown(0)); assertFalse(caExpiryUnknown(365))
    }

    @Test fun certPageShowsExpiryAndStringsExistInBoth() {
        assertTrue(src("CertScreen.kt").contains("R.string.cert_expires"))
        for (d in listOf("values", "values-vi")) for (k in listOf("cert_expires", "cert_expiry_unknown", "t_redirectNote"))
            assertTrue("$d $k", res(d).contains("name=\"$k\""))
    }

    @Test fun expiryTextIsAPluralInBoth() {
        for (d in listOf("values", "values-vi")) {
            assertTrue(d, res(d).contains("<plurals name=\"home_cert_expiring\">"))
            assertFalse(d, res(d).contains("<string name=\"home_cert_expiring\">"))
        }
        assertTrue(res("values").contains("quantity=\"one\">The certificate expires in %1\$d day."))
    }

    @Test fun redirectNoteIsOneLineOnTheRedirectRowOnly() {
        val t = src("HomeScreen.kt")
        assertFalse(t.contains("t_ignoredWhileRedirect"))
        assertTrue(t.contains("if (field == \"redirectHomeToSubs\" && config.redirectHomeToSubs) stringResource(R.string.t_redirectNote)"))
        for (d in listOf("values", "values-vi")) assertFalse(d, res(d).contains("t_ignoredWhileRedirect"))
    }

    @Test fun noParenthesesInNewLabels() {
        for (d in listOf("values", "values-vi")) for (k in listOf("t_hideMoreFromYouTube", "t_hideInaptShelves")) {
            val v = Regex("name=\"$k\">(.*?)</string>").find(res(d))!!.groupValues[1]
            assertFalse("$d $k: $v", v.contains("("))
        }
    }
}
