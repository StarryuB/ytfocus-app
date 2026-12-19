package com.ytfocus.app.ui

import com.ytfocus.app.NavBack
import com.ytfocus.app.SrcPin
import com.ytfocus.app.vpn.NotifTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Back navigation audit (docs/SETUP_BACK_NAV.md). The runnable check is
 * tools/setup-back-nav.js; this test pins the same facts in source form.
 * NOT COMPILED, NOT RUN (gradle is paused). NavBack behavior pins also live in NavBackTest.
 */
class SetupBackNavTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val main = SrcPin.flatOf("src/main/java/com/ytfocus/app/MainActivity.kt")
    private val navBack = SrcPin.flatOf("src/main/java/com/ytfocus/app/NavBack.kt")
    private val setup = SrcPin.flatOf("src/main/java/com/ytfocus/app/ui/SetupScreen.kt")

    @Test fun systemBackExitsOnHomeAndSetup() {
        assertTrue(main.contains("BackHandler(enabled=screen!=\"home\"&&screen!=\"setup\"){screen=NavBack.target(screen,certFrom,topicsFrom)}"))
    }

    @Test fun setupIsNeverABackTarget() {
        assertFalse(navBack.contains("->\"setup\""))
        assertEquals("home", NavBack.target("home", certFrom = "status"))
        assertEquals("home", NavBack.target("setup", certFrom = "status"))
        assertEquals("topics", NavBack.target("topic", certFrom = "home"))
        assertEquals("status", NavBack.target("cert", certFrom = "status"))
    }

    @Test fun aFinishedSetupCannotComeBack() {
        /* the finish callback now also tells the session that setup is done (FirstOpenSessionTest pins that half); the
           literal follows the new shape, the rule is unchanged: finishing the wizard lands on home. */
        assertTrue(main.contains("\"setup\"->SetupScreen(finish={setupState.value=true;screen=\"home\"})"))
        assertEquals("home", NotifTargets.screenFor(null, setupDone = true))
        assertEquals("setup", NotifTargets.screenFor(null, setupDone = false))
    }

    @Test fun theWizardHasNoBackAffordance() {
        assertTrue(setup.contains("PageScaffold(stringResource(titleRes),trailingText=progressLabel,trailing={"))
        assertFalse(setup.contains("BackHandler"))
    }

    @Test fun backTargetsSurviveARotation() {
        assertTrue(main.contains("varscreenbyrememberSaveable{mutableStateOf(NotifTargets.screenFor("))
        assertTrue(main.contains("varcertFrombyrememberSaveable{mutableStateOf(\"home\")}"))
    }
}
