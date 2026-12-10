# ECH and the HTTPS DNS record: what the DNS layer does today

Read from `app/src/main/java/com/ytfocus/app/vpn` (YtVpnService.kt, DnsUtil.kt, DnsTcpAnswer.kt, EchWatch.kt) at the branch tip. Question behind this note: if Google publishes an ECH config for youtube.com, the browser would learn it from a DNS HTTPS (type 65) or SVCB (type 64) record, encrypt the ClientHello SNI with it, and the proxy could no longer pick the per-host leaf. Does that record reach the browser today?

## System DNS path (the normal one): closed, and pinned

The tun DNS relay answers every one-question HTTPS (65) or SVCB (64) query locally with NODATA, for ANY name, not only YouTube names (DnsUtil.nodataFor, DnsUtil.kt:27-44; the comment at YtVpnService.kt:649-653 calls this the ECH defense). The same answer runs on the DNS-over-TCP path (DnsTcpAnswer.answer, DnsTcpAnswer.kt:8). The reply is cut right after the question so EDNS OPT bytes from the query do not trail a header that says zero counts, the transaction id and RD are copied, and a multi-question message (browsers never send one) is not answered locally.

So through the VPN's own DNS relay no browser ever receives an echconfig: there is nothing to strip from the answer because the query itself never goes upstream. A and AAAA traffic is untouched (except AAAA for YouTube names, a separate IPv4-only defense, same function).

Pins: DnsReplyMatchTest.httpsAndSvcbQueriesAreAnsweredLocallyWithNodataForAnyNameCaseAndEdns (both types, YouTube / googlevideo / other names, mixed case, trailing OPT), DnsFuzzTest.nodataKeepsTheQuestionAndZeroesTheCounts, DnsAaaaYtTest.httpsStillFilteredForAnyName, DnsPipelineModelTest (path order), DnsTcpAnswerTest (TCP order), DohVisibleTest.ednsQueryGetsAReplyWithZeroCountsAndCutAfterTheQuestion, httpsTypeForADohNameHasNoAnswer (NODATA wins over the DoH NXDOMAIN for a name that is both).

## Browser's own DoH (Secure DNS): bypasses the relay, observed only

Chrome Secure DNS / Cromite DoH talks HTTPS to its own resolver and never touches the tun DNS, so an echconfig could arrive that way. That flow is exactly what EchWatch counts: a ClientHello carrying the ECH extension with a non-YouTube outer SNI to an IP the YouTube set knows (EchWatch.kt; GREASE and shared front ends are excluded). It observes, never blocks; the Status surface shows the count (DohVisibleTest). Per-browser Secure DNS and ECH state: docs/BROWSERS.md.

If a real ECH handshake ever reaches the proxy this way, it aborts with a non-certificate alert: isCertRejection (MitmSession.kt:76-84) does not match it, the fail policy does not count it, and the connection simply drops until the browser stops insisting on ECH. That is the one residual risk, and it needs both a browser in enforcing Secure DNS mode AND Google publishing ech for youtube.com; neither holds on the rig today.

## Conclusion

The behaviour the risk called for (keep echconfig away from the browser) already exists on the only DNS path the proxy controls, and it is pinned. No code change, no RED. The residual (browser DoH plus a future ech publication) is monitored by EchWatch; a fix there would mean blocking or answering the browser's DoH itself, a design decision, not a defect repair.
