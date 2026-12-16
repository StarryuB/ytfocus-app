package com.ytfocus.app.vpn

import android.app.AppOpsManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** activateVpnAllowed used to be a private one-liner on the service that no test named (coverage-map reported
 *  vpn/YtVpnService.kt:activateVpnAllowed). The decision it makes is what tells Home whether the user still has
 *  to grant the VPN consent, so each of the four outcomes is asserted here on the value, not on "it did not throw".
 *  The appop read itself needs a device; what is tested is the mapping from what it answers to the boolean. */
class VpnConsentGrantedTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun allowedIsTrue() {
        assertTrue(StartGate.vpnConsentGranted { AppOpsManager.MODE_ALLOWED })
    }

    @Test fun ignoredIsFalse() {
        assertFalse("MODE_IGNORED is the user (or the system) refusing the appop", StartGate.vpnConsentGranted { AppOpsManager.MODE_IGNORED })
    }

    @Test fun erroredIsFalse() {
        assertFalse(StartGate.vpnConsentGranted { AppOpsManager.MODE_ERRORED })
    }

    @Test fun defaultIsFalse() {
        assertFalse("MODE_DEFAULT is not a grant", StartGate.vpnConsentGranted { AppOpsManager.MODE_DEFAULT })
    }

    @Test fun aThrowingCheckIsFalse() {
        assertFalse("a missing AppOps service or a security exception must read as not allowed, not crash the start",
            StartGate.vpnConsentGranted { throw SecurityException("no appops") })
    }
}
