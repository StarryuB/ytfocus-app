package com.ytfocus.app.vpn

/** The engine behind a browser, which decides one thing the user must know: a Chromium browser reads the certificate
 *  from the Android store, so the YTFocus CA is trusted as soon as it is installed; Firefox keeps its own store and only
 *  accepts it after a switch in about:config (see browsers_firefox_note). */
enum class BrowserFamily { CHROMIUM, GECKO }

/** One browser the filter can cover. [label] is the brand name, which is the same in every language (never translated). */
data class Browser(val pkg: String, val label: String, val family: BrowserFamily)

/** Browsers the filter applies to. Every one the user turned on in the browser picker that passes isUsable() joins the
 *  VPN's allowed list; other apps bypass the VPN. Must match the <queries> block of AndroidManifest.xml (package
 *  visibility, or getApplicationInfo sees nothing on targetSdk 36) and the browser_missing text. */
object Browsers {
    /** Every package the filter knows, in the order the picker shows them: the one most phones already have first. */
    val CATALOG: List<Browser> = listOf(
        Browser("com.android.chrome", "Chrome", BrowserFamily.CHROMIUM),
        Browser("com.chrome.beta", "Chrome Beta", BrowserFamily.CHROMIUM),
        Browser("com.chrome.dev", "Chrome Dev", BrowserFamily.CHROMIUM),
        Browser("com.chrome.canary", "Chrome Canary", BrowserFamily.CHROMIUM),
        Browser("org.cromite.cromite", "Cromite", BrowserFamily.CHROMIUM),
        Browser("com.brave.browser", "Brave", BrowserFamily.CHROMIUM),
        Browser("com.microsoft.emmx", "Edge", BrowserFamily.CHROMIUM),
        Browser("com.vivaldi.browser", "Vivaldi", BrowserFamily.CHROMIUM),
        Browser("com.sec.android.app.sbrowser", "Samsung Internet", BrowserFamily.CHROMIUM),
        Browser("com.opera.browser", "Opera", BrowserFamily.CHROMIUM),
        Browser("org.mozilla.firefox", "Firefox", BrowserFamily.GECKO),
        Browser("org.mozilla.firefox_beta", "Firefox Beta", BrowserFamily.GECKO),
        Browser("org.mozilla.fenix", "Firefox Nightly", BrowserFamily.GECKO))

    val ALLOWED: List<String> = CATALOG.map { it.pkg }

    fun byPkg(pkg: String): Browser? = CATALOG.firstOrNull { it.pkg == pkg }

    /** A package is only a real browser if its APK exists on disk (some ROMs keep stub entries for Chrome). One definition for the service and for the picker. */
    fun isUsable(pm: android.content.pm.PackageManager, pkg: String): Boolean = try {
        val ai = pm.getApplicationInfo(pkg, 0)
        ai.enabled && ai.sourceDir != null && java.io.File(ai.sourceDir).exists()
    } catch (_: Exception) { false }

    /** The catalog entries whose APK is on this device, in catalog order. */
    fun installed(pm: android.content.pm.PackageManager): List<String> = ALLOWED.filter { isUsable(pm, it) }

    fun anyUsable(pm: android.content.pm.PackageManager): Boolean = ALLOWED.any { isUsable(pm, it) }
}
