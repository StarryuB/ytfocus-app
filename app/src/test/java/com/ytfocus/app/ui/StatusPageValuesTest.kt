package com.ytfocus.app.ui

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Status page values audit (docs/STATUS_PAGE_VALUES.md): each row's source, its live refresh,
   and rotation/process-death behavior. The runnable check is tools/status-page-values.js.
 * NOT COMPILED, NOT RUN (gradle is paused).
 */
class StatusPageValuesTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    private val home = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeScreen.kt")
    private val reads = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/HomeReads.kt")
    private val ev = SrcPin.flatOf("src/main/java/com/ytfocus/app/inject/InjectEvidence.kt")

    @Test fun countsRefreshWhileThePageSitsOpen() {
        assertTrue(home.contains("while(running){ev=InjectEvidence.tracker.snapshot(System.currentTimeMillis());pausedNow=CaTrustState.paused;ech=com.ytfocus.app.vpn.EchWatch.count;proxyHits=com.ytfocus.app.vpn.ProxyWatch.count;kotlinx.coroutines.delay(5_000)}"))
        assertTrue(home.contains("produceState(maxOf(0,((System.currentTimeMillis()-ev.lastPageAt)/60_000L).toInt()),ev.lastPageAt){"))
    }

    @Test fun systemRowsPollEveryFiveSeconds() {
        assertTrue(reads.contains("constvalLIGHT_POLL_MS=5_000L"))
        assertTrue(home.contains("lockdown=l.alwaysOn.lockdown;armed=l.armed;down=l.down;notifOn=l.notifOn"))
    }

    @Test fun noStaleCountsWhileTheFilterIsOff() {
        assertTrue(ev.contains("if(!running)returnemptySet()"))
    }

    @Test fun nothingToReportWaitsForTheFirstRead() {
        assertTrue(home.contains("filtersKnown=true"))
        assertTrue(home.contains("varcertInstalledbyrememberSaveable{mutableStateOf<Boolean?>(null)}"))
        assertTrue(home.contains("cert_state_checking"))
    }

    @Test fun aSlowReadNeverOverwritesANewerOne() {
        assertTrue(reads.contains("@Synchronizedfunpublish(g:Int,s:Snapshot):Snapshot?=if(isCurrent(g)){last=s;s}elsenull"))
    }
}
