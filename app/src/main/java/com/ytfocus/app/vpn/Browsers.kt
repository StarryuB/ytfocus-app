package com.ytfocus.app.vpn

/** Browsers the filter applies to. Every one that passes isUsableBrowser() joins the VPN's allowed list; other apps bypass the VPN.
 *  Must match the <queries> block of AndroidManifest.xml (package visibility) and the browser_missing text. */
object Browsers {
    val ALLOWED: List<String> = listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.cromite.cromite")

    /** A package is only a real browser if its APK exists on disk (some ROMs keep stub entries for Chrome). One definition for the service and for Home. */
    fun isUsable(pm: android.content.pm.PackageManager, pkg: String): Boolean = try {
        val ai = pm.getApplicationInfo(pkg, 0)
        ai.enabled && ai.sourceDir != null && java.io.File(ai.sourceDir).exists()
    } catch (_: Exception) { false }

    fun anyUsable(pm: android.content.pm.PackageManager): Boolean = ALLOWED.any { isUsable(pm, it) }
}
