package com.ytfocus.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class SetupFlowTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun s(n: Boolean, c: Boolean, r: Boolean, b: Boolean, k: Boolean = false) = SetupFlow.stepFor(n, c, r, b, k)

    @Test fun startsAtThePermissionsScreen() = assertEquals(SetupFlow.NOTIF, s(false, false, false, false))
    @Test fun certAfterBothPermissions() = assertEquals(SetupFlow.CERT, s(true, false, false, true))
    /* the battery exemption shares screen 1 with notifications: while it is pending the wizard stays there */
    @Test fun batteryPendingKeepsThePermissionsScreen() = assertEquals(SetupFlow.NOTIF, s(true, false, false, false))
    @Test fun vpnAfterCert() = assertEquals(SetupFlow.VPN, s(true, true, false, true))
    @Test fun skippingBatteryFinishes() = assertEquals(SetupFlow.DONE, s(true, true, true, false, true))
    @Test fun batteryGrantedFinishes() = assertEquals(SetupFlow.DONE, s(true, true, true, true))

    @Test fun revokedNotificationsSendsWizardBackToStepOne() =
        assertEquals(SetupFlow.NOTIF, s(false, true, true, true))

    @Test fun progressBarHasOneBarPerRealStep() = assertEquals(SetupFlow.DONE - 1, SetupFlow.STEPS)
}
