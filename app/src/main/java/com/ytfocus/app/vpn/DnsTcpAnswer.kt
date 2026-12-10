package com.ytfocus.app.vpn

/** Answer for one DNS-over-TCP query in TcpBridge.dnsFlow. Pure, so the order is testable without the bridge. */
object DnsTcpAnswer {
    /** HTTPS/SVCB NODATA, NXDOMAIN for a well-known DoH host name ([allow] = strict Private DNS host, exempt),
     *  the upstream [resolver], then SERVFAIL. Null only when the query is too short to answer. */
    fun answer(query: ByteArray, allow: () -> String?, resolver: ((ByteArray) -> ByteArray?)?): ByteArray? =
        DnsUtil.nodataFor(query)
            ?: DnsUtil.nxdomainFor(query, allow)
            ?: runCatching { resolver?.invoke(query) }.getOrNull()
            ?: DnsUtil.servfail(query)
}
