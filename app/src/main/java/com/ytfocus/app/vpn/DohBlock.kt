package com.ytfocus.app.vpn

/**
 * Well-known DNS-over-HTTPS providers. While the filter runs, the DNS relay answers NXDOMAIN for their host names and the
 * TCP bridge refuses TCP 443 to their addresses, so a browser in "automatic" Secure DNS mode falls back to the system
 * DNS (the relay), which sees every name and blanks HTTPS/SVCB records (ECH keys). Subdomains of the listed names are blocked too. A user-configured DoH server with
 * another name or address is not covered. Not verified on a device.
 */
object DohBlock {
    val NAMES: Set<String> = setOf(
        "dns.google", "chrome.cloudflare-dns.com", "cloudflare-dns.com", "mozilla.cloudflare-dns.com",
        "dns.quad9.net", "doh.opendns.com", "dns.nextdns.io", "dns.adguard-dns.com",
        "dns.google.com", "dns64.dns.google", "one.one.one.one", "1dot1dot1dot1.cloudflare-dns.com",
        "dns10.quad9.net", "dns11.quad9.net", "doh.cleanbrowsing.org", "dns.sb", "dns.mullvad.net", "dns0.eu",
        /* Added from the public lists https://github.com/curl/curl/wiki/DNS-over-HTTPS (raw: https://raw.githubusercontent.com/wiki/curl/curl/DNS-over-HTTPS.md), read 2026-12-08; each is a DoH-only host name. */
        /* Google alias of dns.google: https://developers.google.com/speed/public-dns/docs/doh */
        "8888.google",
        /* Cloudflare filtered resolvers: https://developers.cloudflare.com/1.1.1.1/ */
        "security.cloudflare-dns.com", "family.cloudflare-dns.com",
        /* Quad9 aliases: https://quad9.net/news/blog/doh-with-quad9-dns-servers */
        "dns9.quad9.net", "dns12.quad9.net",
        /* Control D: https://controld.com/free-dns */
        "freedns.controld.com", "dns.controld.com",
        /* LibreDNS: https://libredns.gr/ */
        "doh.libredns.gr",
        /* Applied Privacy: https://applied-privacy.net/services/dns/ */
        "doh.applied-privacy.net",
        /* AdGuard: https://adguard-dns.io/en/public-dns.html */
        "unfiltered.adguard-dns.com", "family.adguard-dns.com",
        /* DNS.SB and OpenDNS FamilyShield, DNS0.EU (joindns4.eu), AliDNS: listed in the curl wiki above */
        "doh.dns.sb", "doh.familyshield.opendns.com", "unfiltered.joindns4.eu", "protective.joindns4.eu", "dns.alidns.com")

    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private val IPS: Set<Int> = setOf(
        ip(8, 8, 8, 8), ip(8, 8, 4, 4), ip(1, 1, 1, 1), ip(1, 0, 0, 1), ip(9, 9, 9, 9), ip(149, 112, 112, 112),
        ip(208, 67, 222, 222), ip(208, 67, 220, 220),
        /* Quad9 resolver addresses 9.9.9.10, 9.9.9.11, 9.9.9.12 (same service as 9.9.9.9, which was already listed): https://quad9.net/news/blog/doh-with-quad9-dns-servers and the curl wiki above. A DNS service only, no web site. Not checked from a device. */
        ip(9, 9, 9, 10), ip(9, 9, 9, 11), ip(9, 9, 9, 12))

    /** The listed name or any subdomain of it (dot boundary: "notdns.google" and "dns.google.evil.com" are not). */
    fun isDohName(name: String): Boolean { val n = name.trim().trimEnd('.').lowercase(); return NAMES.any { n == it || n.endsWith(".$it") } }

    /** TCP 443 to a well-known DoH address. Port 853 (DoT) is handled by the Private DNS rules, not here. */
    fun refuseTcp(dstIp: Int, dstPort: Int): Boolean = dstPort == 443 && dstIp in IPS

    private val refused = java.util.concurrent.atomic.AtomicInteger(0)
    /** SYNs refused since the VPN started (shown on the Status page). Observe only. */
    val refusedCount: Int get() = refused.get()

    /** The bridge calls this for each first SYN: true = refuse it (RST); counts the refusal. */
    fun observeSyn(dstIp: Int, dstPort: Int): Boolean {
        if (!refuseTcp(dstIp, dstPort)) return false
        refused.incrementAndGet()
        return true
    }

    internal fun reset() { refused.set(0) }
}
