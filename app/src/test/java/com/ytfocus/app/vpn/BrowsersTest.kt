package com.ytfocus.app.vpn

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lane/rc-browsers. The filter covers the browsers the user turns on in the picker (Chrome family, Cromite, Brave, Edge,
 * Vivaldi, Samsung Internet, Opera, Firefox), not only Chrome and Cromite any more. The catalog, the manifest <queries>
 * (package visibility on targetSdk 36) and the service's use of the one selection rule must agree.
 */
class BrowsersTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun manifest() = File("src/main/AndroidManifest.xml").readText()
    private fun service() = File("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").readText().replace(Regex("\\s+"), "")
    private fun selection() = File("src/main/java/com/ytfocus/app/vpn/BrowserSelection.kt").readText().replace(Regex("\\s+"), "")

    @Test fun everyCatalogBrowserIsInManifestQueries() {
        val m = manifest().replace(Regex("\\s+"), "")
        for (b in Browsers.CATALOG) assertTrue("no <queries> entry for ${b.pkg}", m.contains("<packageandroid:name=\"${b.pkg}\"/>"))
    }

    @Test fun theCatalogHasTheBrowsersTheWorkstreamAskedFor() {
        for (p in listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.cromite.cromite",
                         "com.brave.browser", "com.microsoft.emmx", "com.vivaldi.browser", "com.sec.android.app.sbrowser",
                         "com.opera.browser", "org.mozilla.firefox"))
            assertTrue("missing $p", p in Browsers.ALLOWED)
    }

    @Test fun everyEntryIsUniqueAndLabelled() {
        assertEquals("no duplicate packages", Browsers.CATALOG.size, Browsers.ALLOWED.toSet().size)
        assertEquals("no duplicate labels (the picker would show two identical rows)", Browsers.CATALOG.size, Browsers.CATALOG.map { it.label }.toSet().size)
        for (b in Browsers.CATALOG) assertTrue(b.label, b.label.isNotBlank())
        for (b in Browsers.CATALOG) assertEquals(b, Browsers.byPkg(b.pkg))
    }

    @Test fun firefoxIsTheOnlyGeckoBrowser() {
        for (b in Browsers.CATALOG) {
            val gecko = b.pkg.startsWith("org.mozilla.")
            assertEquals(b.pkg, gecko, b.family == BrowserFamily.GECKO)
        }
    }

    @Test fun theServiceCoversTheSelectionAndNotTheWholeCatalog() {
        val s = service()
        assertTrue("the tun's allowed list comes from the picker", s.contains("valcovered=usableBrowsers()"))
        assertTrue("a browser that vanished between the check and establish is skipped, not fatal", s.contains("browservanishedbeforeestablish"))
        assertTrue(s.contains("BrowserSelection.effective(BrowserPrefs.get(this),Browsers.installed(packageManager))"))
        assertTrue("the established set is what the tun was really built for", s.contains("establishedBrowsers=covered"))
        assertTrue("no bare loop over the whole catalog any more", !s.contains("for(pkginBrowsers.ALLOWED)"))
        assertTrue(!s.contains("ALLOWED_BROWSERS"))
    }

    @Test fun thePickerAsksTheRunningFilterToRebuild() {
        val ui = File("src/main/java/com/ytfocus/app/ui/BrowsersUi.kt").readText().replace(Regex("\\s+"), "")
        assertTrue(ui.contains("BrowserPrefs.set(ctx,next)"))
        assertTrue(ui.contains("ACTION_BROWSERS_CHANGED"))
        assertTrue("the picker takes the row rule from one place", ui.contains("BrowserSelection.rowEnabled(chosen,installed,pkg)"))
        assertTrue("the last switch stays on", selection().contains("canTurnOff(chosen,installed,pkg)"))
        assertTrue("the service handles that action", service().contains("intent?.action==ACTION_BROWSERS_CHANGED"))
    }
}
