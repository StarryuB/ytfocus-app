package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** coverage-next-5 (ui part, pins): ImeCommit.pendingAfterFlush is tested directly; SetupScreen.startVpn is a
    local fun inside the composable (ContextCompat.startForegroundService) and Theme.inInter needs the bundled
    font resources, so both are pinned in source. */
class ImeThemeSetupPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    @Test fun pendingAfterFlush_isAlwaysCleared() {
        assertNull(ImeCommit.pendingAfterFlush<String>())
        assertNull(ImeCommit.pendingAfterFlush<Int>())
        assertNull(ImeCommit.pendingAfterFlush<List<String>>())
    }

    @Test fun startVpn_failureSetsTheFlagSuccessClearsIt() {
        val flat = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SetupScreen.kt")
        assertTrue(flat.contains("funstartVpn(){try{ContextCompat.startForegroundService(ctx,Intent(ctx,YtVpnService::class.java).setAction(YtVpnService.ACTION_START));vpnFailed=false}"))
        assertTrue(flat.contains("catch(_:Exception){vpnFailed=true}"))
    }

    @Test fun inInter_everyStyleGetsTheFontAndTnum() {
        val flat = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/Theme.kt")
        assertTrue(flat.contains("privatefunTextStyle.inInter()=copy(fontFamily=inter,fontFeatureSettings=\"tnum\")"))
        assertEquals(16, SrcPin.count(flat, ".inInter()")) // the declaration + every Typography style, none left on the default font
    }
}
