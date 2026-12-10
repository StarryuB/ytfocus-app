package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test
import java.io.File

/**
 * lane/startup-time. isSetupDone() is called from MainActivity.onCreate on the main thread. It evaluated isCaInstalled(ctx) (CA file load, first run
 * RSA-2048 key generation, scan of every system CA) as an ARGUMENT of shouldMigrate, before hasRun was looked at, so every cold start of a not-yet-set-up
 * install paid for it, although the answer only matters when the filter ran before. The cheap flag must be read first and short-circuit.
 * RED: the CA check is an eager argument. NOT RUN (no gradle by instruction).
 */
class SetupDoneColdStartTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val s = listOf("src/main/java/com/ytfocus/app/ui/SetupScreen.kt", "app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt").map(::File).first { it.exists() }
        .readText().filterNot { it.isWhitespace() }

    @Test fun caScanOnlyRunsWhenTheFilterRanBefore() {
        assertFalse("eager CA check", s.contains("shouldMigrate(false,isCaInstalled(ctx),SetupFlow.hasRun(ctx))"))
        assertTrue(s.contains("valran=SetupFlow.hasRun(ctx)"))
        assertTrue(s.contains("if(ran&&SetupFlow.shouldMigrate(false,isCaInstalled(ctx),ran))"))
    }
    @Test fun migrationRuleItselfIsUnchanged() {
        assertTrue(SetupFlow.shouldMigrate(false, true, true))
        assertFalse(SetupFlow.shouldMigrate(false, true, false))
        assertFalse(SetupFlow.shouldMigrate(false, false, true))
    }
}
