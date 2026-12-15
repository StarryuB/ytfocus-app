package com.ytfocus.app.vpn

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * lane/vpn-plan-fixes. Decisions: (1) an unknown network builds the dual-stack tun (IPv6 sink), (2) a supported browser installed, removed, enabled or disabled while the filter runs goes through the debounced rebuild,
 * (3) README says only Chrome and Cromite are filtered, (5) PrivateDns.parse unchanged, (6) DoH provider subdomains are refused too. Pure JVM plus source pins (flattened source). Based on red11 (PrivateDnsBrowsersRedTest).
 */
class PrivateDnsBrowsersTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private fun ip(a: Int, b: Int, c: Int, d: Int) = (a shl 24) or (b shl 16) or (c shl 8) or d
    private fun query(name: String, qtype: Int): ByteArray {
        val o = ByteArrayOutputStream()
        o.write(byteArrayOf(0x12, 0x34, 0x01, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0))
        for (l in name.trimEnd('.').split('.')) { val b = l.toByteArray(Charsets.ISO_8859_1); o.write(b.size); o.write(b) }
        o.write(0); o.write(qtype shr 8); o.write(qtype and 0xFF); o.write(0); o.write(1)
        return o.toByteArray()
    }
    private fun rcode(r: ByteArray) = r[3].toInt() and 0x0F

    // ================================================ PrivateDns.parse
    /** [guard] documented mapping. */
    @Test fun parseKnownValues() {
        assertEquals(PrivateDnsMode.OFF, PrivateDns.parse("off"))
        assertEquals(PrivateDnsMode.STRICT, PrivateDns.parse("hostname"))
        assertEquals(PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse("opportunistic"))
        assertEquals(PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse(null))
        assertEquals(PrivateDnsMode.STRICT, PrivateDns.parse("  HostName \n"))
        assertEquals(PrivateDnsMode.OFF, PrivateDns.parse("OFF"))
    }
    /** [DECISION] A value the code does not know (a ROM that writes "strict", "on", "1") becomes OPPORTUNISTIC, so port 853 is refused. If that ROM meant strict, the phone has no DNS at all (fail-CLOSED on a parse gap, against the fail-open rule). Pins today's mapping; flip it if you want unknown = "do not touch 853". */
    @Test fun unknownValueIsOpportunisticTodayAndThatRefuses853() {
        for (v in listOf("strict", "on", "1", "3", "", " ", "hostname2")) assertEquals(v, PrivateDnsMode.OPPORTUNISTIC, PrivateDns.parse(v))
    }

    // ================================================ strict specifier exemption (nxdomainFor)
    /** [guard] the user's strict provider is never blocked, whatever the case / trailing dot / spaces of the stored specifier. */
    @Test fun specifierIsExemptInAnyWritingExactNameOnly() {
        val q = query("dns.google", 1)
        for (spec in listOf("dns.google", "DNS.GOOGLE", "dns.google.", " dns.google ")) assertNull(spec, DnsUtil.nxdomainFor(q) { spec })
        val r = DnsUtil.nxdomainFor(q) { null }
        assertNotNull(r); assertEquals(3, rcode(r!!))
    }
    /** [guard] a different DoH name stays blocked when the specifier is another provider; read error => not blocked (fail-open). */
    @Test fun otherDohNamesStayBlockedAndReadErrorFailsOpen() {
        assertEquals(3, rcode(DnsUtil.nxdomainFor(query("cloudflare-dns.com", 1)) { "dns.google" }!!))
        assertNull(DnsUtil.nxdomainFor(query("dns.google", 1)) { throw SecurityException("x") })
    }
    /** Decision (6), RED before the fix: DohBlock.NAMES matched the exact name only: a specifier-less DoH host that is a SUBDOMAIN or a sibling the user types in Chrome's "custom" Secure DNS (for example "doh.dns.google", "cloudflare-dns.com" under another label like "family.cloudflare-dns.com", "security.cloudflare-dns.com") is not refused, so a browser DoH to it bypasses the relay. Unverified: whether Chrome automatic mode ever uses those names. RED if you want the suffixes covered. */
    @Test fun dohProviderSubdomainsAreAlsoBlocked() {
        for (n in listOf("family.cloudflare-dns.com", "security.cloudflare-dns.com", "doh.dns.google", "x.dns.quad9.net"))
            assertTrue(n, DohBlock.isDohName(n))
    }
    /** The user's own strict provider stays exempt even when it sits under a blocked suffix; its siblings do not. */
    @Test fun aSpecifierUnderABlockedSuffixIsExemptOnlyForItself() {
        assertNull(DnsUtil.nxdomainFor(query("family.cloudflare-dns.com", 1)) { "family.cloudflare-dns.com" })
        assertEquals(3, rcode(DnsUtil.nxdomainFor(query("security.cloudflare-dns.com", 1)) { "family.cloudflare-dns.com" }!!))
    }
    /** [guard] case / trailing dot / spaces. */
    @Test fun dohNameMatchingIsCaseAndDotInsensitive() {
        assertTrue(DohBlock.isDohName("DNS.Google.")); assertTrue(DohBlock.isDohName(" dns.google "))
        assertFalse(DohBlock.isDohName("dns.google.evil.com")); assertFalse(DohBlock.isDohName("notdns.google"))
    }

    // ================================================ strict Private DNS: the relay sees no DNS
    /** [guard] When all DNS goes over DoT (strict), YtIpSet is filled only from SNI. A UDP 443 packet to an address never seen is refused (QUIC falls back to TCP, which the bridge sees), not forwarded. So strict mode does not open QUIC by itself. */
    @Test fun strictModeUnknownAddressQuicIsRefused() {
        val yt = YtIpSet()
        assertEquals(UdpAction.ICMP_UNREACHABLE, UdpPolicy.classify(ip(142, 250, 4, 4), 443, yt, 1_000))
    }
    /** [guard] UDP 853 (DoQ) is forwarded for any address: DoQ is invisible to the relay (pin; red10 flagged). */
    @Test fun udp853IsForwardedPin() {
        assertEquals(UdpAction.FORWARD, UdpPolicy.classify(ip(9, 9, 9, 9), 853, YtIpSet(), 1_000))
    }

    // ================================================ Browsers.ALLOWED
    /** [guard] shape of the list: unique, package-name syntax, Chrome family and Cromite present. */
    @Test fun allowedListShape() {
        val l = Browsers.ALLOWED
        assertEquals(l.size, l.toSet().size)
        for (p in l) assertTrue(p, Regex("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+").matches(p))
        assertTrue(l.containsAll(listOf("com.android.chrome", "com.chrome.beta", "com.chrome.dev", "com.chrome.canary", "org.cromite.cromite")))
    }
    /** Superseded by lane/rc-browsers: the catalog now holds every browser the picker can turn on, and which of them the tun
     *  covers is the user's choice (BrowserSelectionTest). This test keeps the catalog itself from drifting by accident. */
    @Test fun theCatalogIsTheSupportedSet() {
        assertEquals(13, Browsers.ALLOWED.size)
        assertEquals(Browsers.CATALOG.map { it.pkg }, Browsers.ALLOWED)
    }

    // ================================================ VpnPlan
    /** A network that is known and has no IPv4 keeps the plain v4-only tun (decided: only an UNKNOWN network changes). */
    @Test fun knownNetworkWithoutV4StaysV4Only() {
        assertTrue(VpnPlan.routes(false).none { it.first.contains(':') })
        assertTrue(VpnPlan.addresses(false).none { it.first.contains(':') })
    }
    @Test fun dualStackPlanRoutesBothFamilies() {
        val r = VpnPlan.routes(true)
        assertTrue(r.any { it.first == "::" && it.second == 0 })
        assertTrue(r.any { it.first == "0.0.0.0" && it.second == 0 })
    }
    @Test fun hasV4Matrix() {
        assertFalse(VpnPlan.hasV4(emptyList(), emptyList()))
        assertFalse(VpnPlan.hasV4(listOf("2001:db8::1"), listOf(false)))
        assertTrue(VpnPlan.hasV4(listOf("192.168.1.5", "2001:db8::1"), listOf(true)))
    }
    /** Decision (1): no network to look at (boot, a Wi-Fi switch) or an exception while reading it: build dual-stack, so IPv6 cannot go around the tun. The v6 sink is harmless (refused with ICMPv6). */
    @Test fun anUnknownNetworkBuildsDualStack() {
        assertTrue(VpnPlan.dualStackFor(known = false, hasV4 = false))
        assertTrue(VpnPlan.dualStackFor(known = false, hasV4 = true))
    }
    @Test fun aKnownNetworkDecidesByItsOwnFamily() {
        assertTrue(VpnPlan.dualStackFor(known = true, hasV4 = true))
        assertFalse(VpnPlan.dualStackFor(known = true, hasV4 = false))
    }
    @Test fun underlyingHasV4UsesItForTheUnknownAndTheErrorCase() {
        val b = svcBetween("privatefununderlyingHasV4():Boolean=try{", "privateval icmp6Limit".filterNot { it.isWhitespace() })
        assertTrue(b.contains("VpnPlan.dualStackFor(lp!=null,"))
        assertTrue("the exception case is dual-stack too", b.contains("catch(_:Exception){VpnPlan.dualStackFor(false,false)}"))
        assertFalse(b.contains("catch(_:Exception){false}"))
    }

    // ================================================ browser set at establish vs now (decision 2)
    @Test fun onlySupportedBrowserPackagesAreRelevant() {
        for (p in Browsers.ALLOWED) assertTrue(p, BrowserSet.relevant(p))
        assertFalse(BrowserSet.relevant("com.example.notabrowser")); assertFalse(BrowserSet.relevant(null)); assertFalse(BrowserSet.relevant(""))
    }
    @Test fun aRebuildIsNeededOnlyWhenTheUsableSetDiffers() {
        val chrome = setOf("com.android.chrome")
        assertFalse(BrowserSet.needsRebuild(chrome, setOf("com.android.chrome")))
        assertTrue("a browser appeared or was enabled", BrowserSet.needsRebuild(chrome, chrome + "org.cromite.cromite"))
        assertTrue("a browser went away or was disabled", BrowserSet.needsRebuild(chrome + "org.cromite.cromite", chrome))
        assertTrue(BrowserSet.needsRebuild(chrome, emptySet()))
    }
    @Test fun theBrowserRebuildFollowsTheSameGatesAsTheLinkRebuild() {
        val a = setOf("com.android.chrome"); val b = a + "org.cromite.cromite"
        assertTrue(RebuildGate.shouldTearDownOnBrowserChange(armed = true, stopRequested = false, established = a, now = b))
        assertFalse("watchdog off: nothing would bring the filter back", RebuildGate.shouldTearDownOnBrowserChange(armed = false, stopRequested = false, established = a, now = b))
        assertFalse("a Stop is under way", RebuildGate.shouldTearDownOnBrowserChange(armed = true, stopRequested = true, established = a, now = b))
        assertFalse("same set", RebuildGate.shouldTearDownOnBrowserChange(armed = true, stopRequested = false, established = a, now = a))
    }
    @Test fun theServiceWatchesPackageChangesWhileItRuns() {
        val r = svcBetween("privatefunregisterPackageWatch(){", "privatefununregisterPackageWatch()")
        for (x in listOf("ACTION_PACKAGE_ADDED", "ACTION_PACKAGE_CHANGED", "ACTION_PACKAGE_REMOVED")) assertTrue(x, r.contains("addAction(Intent.$x)"))
        assertTrue(r.contains("addDataScheme(\"package\")"))
        assertTrue("only a supported browser matters", r.contains("BrowserSet.relevant("))
        assertTrue(r.contains("checkBrowserChange()"))
    }
    @Test fun theBrowserCheckSharesTheDebounceAndTheRateLimitOfTheLinkRebuild() {
        val c = svcBetween("privatefuncheckBrowserChange(){", "privatefunusableBrowsers()")
        assertTrue(c.contains("rebuildPending.compareAndSet(false,true)"))
        assertTrue(c.contains("Thread.sleep(RebuildGate.waitMs(lastRebuildAt,System.currentTimeMillis()))"))
        assertTrue("re-checked after the wait", Regex("RebuildGate\\.shouldTearDownOnBrowserChange\\(").findAll(c).count() >= 2)
        assertTrue(c.contains("Watchdog.schedule(this,RebuildGate.RESTART_MS)") && c.contains("tearDown(onlyRun=ep)"))
    }
    @Test fun theEstablishedSetIsRecordedBeforeTheBrowserCheckAndTheWatchIsRegisteredAfterTheNetworkCallback() {
        val s = svc
        val rec = s.indexOf("establishedBrowsers=covered"); val may = s.indexOf("StartGate.mayEstablish(")
        assertTrue(rec in 0 until may)
        assertTrue(s.indexOf("registerPackageWatch()", s.indexOf("networkcallbackregistrationfailed")) > 0)
    }
    @Test fun theWatchIsReleasedOnTearDownAndOnAStaleStart() {
        assertTrue(svcBetween("privatefuntearDown(", "overridefunonTaskRemoved").contains("unregisterPackageWatch()"))
        assertTrue(svcBetween("privatefunabortStaleStart()", "/**[stopStartId]").contains("unregisterPackageWatch()"))
    }

    // ================================================ README
    /** lane/rc-browsers: the README says the picker decides, and names the browsers it offers. */
    @Test fun readmeSaysThePickerDecidesWhichBrowsersAreFiltered() {
        val en = readDoc("README.md"); val vi = readDoc("README.vi.md")
        assertTrue(en.contains("Only the browsers you turn on are filtered"))
        assertTrue(vi.contains("Chỉ những trình duyệt bạn bật mới được lọc"))
        for (d in listOf(en, vi)) { assertTrue(d.contains("Opera")); assertTrue(d.contains("Vivaldi")); assertTrue(d.contains("Brave")); assertTrue(d.contains("Firefox")) }
    }

    private fun readDoc(n: String) = listOf("../$n", n).map { File(it) }.first { it.isFile }.readText()
    private val svc by lazy { listOf("src/main/java/com/ytfocus/app/vpn/YtVpnService.kt", "app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt").map { File(it) }.first { it.isFile }.readText().filterNot { it.isWhitespace() } }
    private fun svcBetween(a: String, b: String): String { val i = svc.indexOf(a); assertTrue("$a exists", i >= 0); val j = svc.indexOf(b, i + a.length); assertTrue("$b follows", j > i); return svc.substring(i, j) }
}
