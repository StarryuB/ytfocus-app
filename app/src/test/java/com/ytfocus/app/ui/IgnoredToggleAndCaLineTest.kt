package com.ytfocus.app.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import com.ytfocus.app.data.Settings
import com.ytfocus.app.inject.Config
import com.ytfocus.app.proxy.CaNote
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as RoboConfig
import org.robolectric.annotation.GraphicsMode

/**
 * Critique 5, B4 + M2. Written without a gradle run; expected RED on b9a4b23.
 * B4: while "open Subscriptions instead of Home" is on, hideSubscriptions is ignored: it must not be counted on Home, and its
 *     switch on the Blocks page must be disabled (a tap cannot change what the page script ignores).
 * M2: a CA problem is shown in the certificate card, so it must not hide the evidence line under the button.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@RoboConfig(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class IgnoredToggleAndCaLineTest {
    @get:org.junit.Rule val processState = com.ytfocus.app.ProcessStateRule()
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val harness = ScreenHarness(rule) { c -> if (c.name == "blocks") BlocksPage(back = {}) }

    @Test fun ignoredToggleIsNotCounted() {
        val base = Config.with(Config(), "hideSubscriptions", true)
        val off = Config.with(base, "redirectHomeToSubs", false)
        val on = Config.with(base, "redirectHomeToSubs", true)
        assertEquals("redirect on adds itself and removes the ignored hideSubscriptions", enabledToggleCount(off), enabledToggleCount(on))
    }

    @Test fun ignoredToggleIsDisabledOnTheBlocksPage() {
        runBlocking {
            Settings.setToggle(rule.activity.applicationContext, "hideSubscriptions", true)
            Settings.setToggle(rule.activity.applicationContext, "redirectHomeToSubs", true)
        }
        harness.start()
        harness.show(Case("blocks", "en", 1.0f, false))
        rule.waitForIdle()
        val all = mutableListOf<SemanticsNode>()
        fun walk(n: SemanticsNode) { all += n; n.children.forEach(::walk) }
        walk(rule.onRoot().fetchSemanticsNode())
        val switches = all.filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Switch }
        assertTrue("switches found", switches.size >= 20)
        val disabled = switches.filter { it.config.getOrNull(SemanticsProperties.Disabled) != null }
        assertEquals("exactly one switch (hideSubscriptions) is disabled", 1, disabled.size)
    }

    @Test fun caProblemDoesNotHideTheEvidenceLine() {
        assertEquals(HomeNotice.NO_PAGES, homeLineNotice(listOf(HomeNotice.CA, HomeNotice.NO_PAGES, HomeNotice.CANARY)))
        assertNull(homeLineNotice(listOf(HomeNotice.CA)))
        assertEquals(HomeNotice.CANARY, homeLineNotice(listOf(HomeNotice.CANARY)))
        assertNull(homeLineNotice(emptyList()))
        val all = homeNotices(true, true, 0, false, com.ytfocus.app.vpn.PrivateDnsMode.OFF, CaNote.MISSING)
        assertEquals(HomeNotice.NO_PAGES, homeLineNotice(all))
    }
}
