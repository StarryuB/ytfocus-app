package com.ytfocus.app.vpn

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** PrivateDns.isStrict reads Settings.Global private_dns_mode: only "hostname" is strict. SYNTHETIC. NOT COMPILED, NOT RUN. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivateDnsStrictTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()

    private fun set(v: String?): Context {
        val c: Context = RuntimeEnvironment.getApplication()
        android.provider.Settings.Global.putString(c.contentResolver, "private_dns_mode", v)
        return c
    }

    @Test fun isStrict_trueOnlyForAHostnameMode() {
        assertTrue(PrivateDns.isStrict(set("hostname")))
        assertTrue("the raw value is trimmed and case-folded", PrivateDns.isStrict(set(" Hostname ")))
    }

    @Test fun isStrict_falseForOffOpportunisticUnsetAndUnknownModes() {
        for (v in listOf("off", "opportunistic", "", "strict", null)) assertFalse("mode $v", PrivateDns.isStrict(set(v)))
    }
}
