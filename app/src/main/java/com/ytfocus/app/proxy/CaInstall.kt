package com.ytfocus.app.proxy

import java.security.MessageDigest
import java.security.cert.X509Certificate
import java.util.Base64

/** How the user gets the CA into the Android trust store, by API level. */
object CaInstall {
    const val FILE_PREFIX = "YTFocus-CA"

    /** Per-CA file name, e.g. YTFocus-CA-1a2b3c4d.pem: a stale copy from an earlier CA can never look current. */
    fun fileName(cert: X509Certificate): String =
        "$FILE_PREFIX-" + MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            .take(4).joinToString("") { "%02x".format(it) } + ".pem"

    /** File name for the on-screen steps, read while composing: a CA that cannot be created (disk refuses the write) must not crash the screen; the click handlers already report that failure. */
    fun fileNameOrGeneric(load: () -> X509Certificate): String =
        try { fileName(load()) }
        catch (e: OutOfMemoryError) { throw e }
        catch (e: Exception) { SwallowLog.w("CaInstall.fileName", e); "$FILE_PREFIX.pem" }

    /** Result of looking for our CA in the platform CA store (kept for diagnostics). */
    data class StoreScan(val total: Int, val userAliases: Int, val matched: Boolean, val errors: Int)

    /** true: our cert is in the store. false: the store was read and it is not there. null: the store could not be read (error on an alias, or no alias at all), so nothing is known. */
    fun verdict(s: StoreScan): Boolean? = when {
        s.matched -> true
        s.errors > 0 || s.total == 0 -> null
        else -> false
    }

    fun scanStore(ours: ByteArray, aliases: List<String>, certBytes: (String) -> ByteArray?): StoreScan {
        var matched = false; var errors = 0
        for (a in aliases) {
            val b = try { certBytes(a) } catch (_: Exception) { errors++; null }
            if (b != null && b.contentEquals(ours)) matched = true
        }
        return StoreScan(aliases.size, aliases.count { it.startsWith("user:") }, matched, errors)
    }

    /**
     * From Android 11 (API 30) KeyChain.createInstallIntent() can no longer install CA
     * certificates; the user must pick the file in Settings. minSdk is 30, so this is every
     * device we run on. (Earlier code switched at 34 and sent Android 11-13 to a dead intent.)
     */
    fun needsSettingsFlow(sdk: Int): Boolean = sdk >= 30

    /**
     * Android 13+ nests the CA installer one level deeper: the page ACTION_SECURITY_SETTINGS opens
     * lists "More security settings", and "Encryption & credentials" is inside it (AOSP 13
     * security_dashboard_settings.xml, and the same in 14, 15 and 16). Android 11 and 12 reach
     * Encryption & credentials directly from Security. The on-screen steps must start from the
     * right entry label.
     */
    fun needsMoreSecuritySettings(sdk: Int): Boolean = sdk >= 33

    /** The public Settings page the app has always opened. */
    const val SECURITY_SETTINGS_ACTION = "android.settings.SECURITY_SETTINGS"

    /** AOSP Settings exports these actions, one level below the Security page. Not public API: resolve before use, else the user lands nowhere. */
    const val ADVANCED_SECURITY_ACTION = "com.android.settings.security.SECURITY_ADVANCED_SETTINGS"
    const val MORE_SECURITY_PRIVACY_ACTION = "com.android.settings.MORE_SECURITY_PRIVACY_SETTINGS"

    /** Lists the user's own certificates (the removal path in cert_remove). */
    const val TRUSTED_CREDENTIALS_USER_ACTION = "com.android.settings.TRUSTED_CREDENTIALS_USER"

    /**
     * The pages that hold "Encryption & credentials", deepest first, for the versions where it is
     * nested (13+). Android 12 and older reach it on the Security page itself, so nothing is offered.
     * AOSP 13-16 manifests export both activities; an OEM build may ship neither.
     */
    fun nestedSecurityActions(sdk: Int): List<String> =
        if (needsMoreSecuritySettings(sdk)) listOf(ADVANCED_SECURITY_ACTION, MORE_SECURITY_PRIVACY_ACTION) else emptyList()

    /** The first nested action this device answers, else the public Security page. [resolves] is the PackageManager check, injected so this stays testable. */
    fun certSettingsAction(sdk: Int, resolves: (String) -> Boolean): String =
        nestedSecurityActions(sdk).firstOrNull(resolves) ?: SECURITY_SETTINGS_ACTION

    /** Stock Cromite ignores user-installed CAs unless its AllowUserCertificates feature is on (Cromite docs/FEATURES.md), so a Cromite user needs a hint. */
    fun cromiteNeedsUserCertFlag(isInstalled: (String) -> Boolean): Boolean = isInstalled("org.cromite.cromite")

    /** PEM text for the certificate, 64-column lines, LF endings. */
    fun pem(cert: X509Certificate): String =
        "-----BEGIN CERTIFICATE-----\n" +
            Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(cert.encoded) +
            "\n-----END CERTIFICATE-----\n"

    /** Honor/MagicOS keeps the CA installer in a different Settings path than stock Android. */
    fun isHonor(manufacturer: String?, brand: String?): Boolean =
        listOf(manufacturer, brand).any { it?.trim().equals("honor", ignoreCase = true) }
}
