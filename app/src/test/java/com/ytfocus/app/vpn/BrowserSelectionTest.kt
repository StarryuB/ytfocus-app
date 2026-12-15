package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test

/**
 * lane/rc-browsers. The filter can cover more than Chrome and Cromite now, so "which browsers does the tun cover" is one
 * rule (BrowserSelection) shared by the picker, the service and these tests:
 *   - never chosen (fresh install, or a file from an older build) = every installed browser
 *   - the user's choice, cut down to the browsers that are installed here
 *   - never nothing: a choice whose browsers are all gone falls back to every installed browser, and the last switch stays on
 */
class BrowserSelectionTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()

    private val chrome = "com.android.chrome"
    private val brave = "com.brave.browser"
    private val firefox = "org.mozilla.firefox"
    private val vivaldi = "com.vivaldi.browser"
    private val installed = listOf(chrome, brave, firefox)

    @Test fun neverChosenMeansEveryInstalledBrowser() {
        assertEquals(installed, BrowserSelection.effective(null, installed))
    }

    @Test fun theChoiceIsCutDownToWhatIsInstalled() {
        assertEquals(listOf(chrome, firefox), BrowserSelection.effective(setOf(chrome, firefox, vivaldi), installed))
    }

    @Test fun theOrderIsTheCatalogOrderNotTheStoredOrder() {
        /* stored as a set: the picker must not reorder itself every time it is read */
        assertEquals(listOf(chrome, brave, firefox), BrowserSelection.effective(setOf(firefox, brave, chrome), installed))
    }

    @Test fun aChoiceWhoseBrowsersAreAllGoneCoversEveryInstalledOne() {
        assertEquals(installed, BrowserSelection.effective(setOf(vivaldi), installed))
    }

    @Test fun nothingInstalledCoversNothing() {
        assertEquals(emptyList<String>(), BrowserSelection.effective(setOf(chrome), emptyList()))
        assertEquals(emptyList<String>(), BrowserSelection.effective(null, emptyList()))
    }

    @Test fun turningOneOnAddsItToTheStoredChoice() {
        assertEquals(setOf(chrome, brave), BrowserSelection.toggle(setOf(chrome), installed, brave, on = true))
    }

    @Test fun turningOneOffRemovesOnlyThatOne() {
        assertEquals(setOf(chrome, firefox), BrowserSelection.toggle(setOf(chrome, brave, firefox), installed, brave, on = false))
    }

    @Test fun theLastBrowserCannotBeTurnedOff() {
        assertEquals(setOf(chrome), BrowserSelection.toggle(setOf(chrome), installed, chrome, on = false))
    }

    @Test fun turningOffABrowserThatIsNotOnChangesNothing() {
        assertEquals(setOf(chrome), BrowserSelection.toggle(setOf(chrome), installed, brave, on = false))
    }

    @Test fun aFirstToggleStartsFromEveryInstalledBrowser() {
        /* the user never chose, so the page shows every installed browser on; flipping one off must keep the others on */
        assertEquals(setOf(brave, firefox), BrowserSelection.toggle(null, installed, chrome, on = false))
    }

    @Test fun canTurnOffOnlyWhileAnotherStaysOn() {
        assertTrue(BrowserSelection.canTurnOff(setOf(chrome, brave), installed, chrome))
        assertFalse(BrowserSelection.canTurnOff(setOf(chrome), installed, chrome))
        assertFalse("not on", BrowserSelection.canTurnOff(setOf(chrome), installed, brave))
    }

    /** Rig 2026-12-15: after switching Vivaldi off, the page greyed its own switch out (one chosen browser), so it could
     *  not be switched back on. A browser that is off must always be flippable; only the last one that is ON is held. */
    @Test fun anOffBrowserCanAlwaysBeTurnedBackOn() {
        assertTrue("off, one other on", BrowserSelection.rowEnabled(setOf(chrome), installed, brave))
        assertTrue("off, nothing else installed", BrowserSelection.rowEnabled(setOf(chrome), listOf(chrome), brave))
        assertTrue("on, another one on too", BrowserSelection.rowEnabled(setOf(chrome, brave), installed, chrome))
        assertFalse("on and the only one", BrowserSelection.rowEnabled(setOf(chrome), installed, chrome))
        assertTrue("never chosen: every installed one is on and there are two", BrowserSelection.rowEnabled(null, installed, chrome))
    }

    @Test fun storedChoiceRoundTripsAndIgnoresBlankLines() {
        val s = BrowserSelection.encode(setOf(chrome, brave))
        assertEquals(setOf(chrome, brave), BrowserSelection.decode(s))
        assertEquals(setOf(chrome, brave), BrowserSelection.decode("\n$chrome\n\n$brave\n"))
        assertEquals("sorted, one per line", "$chrome\n$brave", s)
    }

    @Test fun noStoredChoiceReadsAsNeverChosen() {
        assertNull(BrowserSelection.decode(null))
        assertNull(BrowserSelection.decode(""))
        assertNull(BrowserSelection.decode("\n \n"))
    }

    @Test fun theTunIsRebuiltOnlyWhenTheCoveredSetChanges() {
        val a = setOf(chrome)
        assertFalse(BrowserSelection.needsRebuild(a, setOf(chrome)))
        assertTrue("a browser was installed, removed, or the user flipped a row", BrowserSelection.needsRebuild(a, setOf(chrome, brave)))
        assertTrue(BrowserSelection.needsRebuild(setOf(chrome, brave), a))
    }
}
