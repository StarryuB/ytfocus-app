package com.ytfocus.app.vpn

import android.content.Context

/** Android Private DNS (DNS-over-TLS, port 853) setting as the system reports it. */
enum class PrivateDnsMode { OFF, OPPORTUNISTIC, STRICT }

object PrivateDns {
    /** Settings.Global private_dns_mode: "off", "opportunistic" or "hostname". Unset means automatic (opportunistic) on Android 9+. */
    fun parse(raw: String?): PrivateDnsMode = when (raw?.trim()?.lowercase()) {
        "off" -> PrivateDnsMode.OFF
        "hostname" -> PrivateDnsMode.STRICT
        else -> PrivateDnsMode.OPPORTUNISTIC
    }

    /** Readable by any app without a permission. */
    fun read(ctx: Context): PrivateDnsMode = runCatching {
        parse(android.provider.Settings.Global.getString(ctx.contentResolver, "private_dns_mode"))
    }.getOrDefault(PrivateDnsMode.OPPORTUNISTIC)

    fun isStrict(ctx: Context): Boolean = read(ctx) == PrivateDnsMode.STRICT

    /** Provider host name of strict Private DNS (Settings.Global private_dns_specifier), or null. */
    fun specifier(ctx: Context): String? = runCatching {
        if (read(ctx) != PrivateDnsMode.STRICT) null
        else android.provider.Settings.Global.getString(ctx.contentResolver, "private_dns_specifier")
    }.getOrNull()
}
