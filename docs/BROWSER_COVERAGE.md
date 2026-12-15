# Browser coverage: what the filter can see, per browser (code + sources)

Model: the VPN is built per package. When the tun starts, every installed and enabled package of `Browsers.ALLOWED` (Chrome stable, Beta, Dev, Canary, Cromite; vpn/Browsers.kt) is added with `builder.addAllowedApplication(pkg)` (YtVpnService.kt:327-332); the manifest <queries> block and the browser_missing text must name the same packages (pinned by BrowserListTest). The traffic of every other app never enters tun0: it is not filtered, not DNS-relayed, not touched. RebuildGate rebuilds the VPN when the set of usable browsers changes (install, remove, enable, disable).

## What "inside the VPN" means for an allowed browser

- TCP 443 reaches the local proxy: no system HTTP proxy is set (YtVpnService.kt:318); every TCP flow on tun0 ends in TcpBridge, which reads the SNI and hands YouTube names to the proxy with a CONNECT (TcpBridge.kt:388-389). A non-YouTube SNI goes straight on to the browser's IP, blind; youtube.com and its subdomains are MITM-filtered (FilterConfig.isTarget).
- DNS (UDP and TCP 53) is relayed by the app in plain DNS to 8.8.8.8, then 1.1.1.1, then the network's own servers, for every site the browser visits, not only YouTube (README "DNS").
- QUIC: UDP to a learned YouTube address gets ICMP port-unreachable, so a QUIC attempt to YouTube fails fast and the browser falls back to the proxied TCP path (UdpPolicy.classify over YtIpSet, whose addresses are learned from the DNS relay and from TLS SNI). UDP to an address the relay learned for a non-YouTube name is forwarded untouched through the NAT, so QUIC to other sites keeps its speed; an address never seen resolved, or whose entry expired, still gets ICMP. Attempts toward learned YouTube addresses are counted per distinct address (YtVpnService.kt:621, InjectEvidence.quicDropped, cap QUIC_IP_CAP = 512). The fail-fast half is verified on the rig, see the QUIC section below.
- DoH: well-known DoH host names get NXDOMAIN and TCP 443 to well-known DoH addresses is reset (DohBlock.kt; counted on Home as "Secure DNS blocked"; the full model is docs/SECURE_DNS.md). A browser in automatic mode then falls back to system DNS and YouTube stays filtered; a browser in strict/secure mode fails lookups instead, which is why README step 5 asks to turn Secure DNS off.

## Browser x (through the VPN? trusts a user CA? QUIC? DoH?)

"Through the VPN" comes from the code. "Trusts a user CA" and "Secure DNS / DoH" come from the sources in docs/BROWSERS.md, marked where secondary or unread. For a browser outside the list these cells are reference only: its traffic never meets the forged CA and never meets the app's DNS defense, so nothing in the app depends on them.

| Browser | Through the VPN | Trusts a user CA | QUIC | Secure DNS / DoH |
|---|---|---|---|---|
| Chrome stable | yes | yes (Chromium source; not run on a phone) | YouTube QUIC fails fast on ICMP into the proxied TCP path (rig-verified, redroid); QUIC to other sites is forwarded untouched; attempts counted | automatic by default: the app blocks DoH, Chrome falls back to system DNS, still filtered. A custom strict provider fails lookups (README step 5) |
| Chrome Beta / Dev / Canary | yes | same Chromium code, not run | same | same |
| Cromite | yes | NO by default; the AllowUserCertificates flag re-enables it (README setup step 2 covers this) | same | stock default is DoH secure mode: blocked and does NOT fall back (docs/BROWSERS.md rig note); README says turn it off |
| Firefox | no | moot; default is no anyway (bugzilla 2090777, comment-grade source) | untouched | untouched |
| Brave | no | moot; yes per httptoolkit (secondary, not run) | untouched | untouched |
| Edge | no | moot; yes per httptoolkit (secondary, not run) | untouched | untouched |
| Samsung Internet | no | moot; not verified | untouched | untouched |
| Vivaldi | no | moot; not verified | untouched | untouched |
| Opera | no | moot; not verified | untouched | untouched |
| Kiwi | no | moot; not verified (Chromium-based per kiwibrowser/src) | untouched | untouched |
| WebView in another app | no (the host package is not in the list) | moot, and no by platform default: apps targeting API 24+ do not trust user-added CAs unless the app opts in (developer.android.com) | untouched | untouched |
| YouTube app | no, by design (README) | moot, and no by platform default (targets API 24+; not verified for this app) | untouched | untouched |

Custom Tabs vs WebView: a Custom Tab runs inside the browser's own package, so a Custom Tab from Chrome or Cromite is filtered; a WebView runs inside the host app's package, so it is not.

## Rig check: QUIC cannot leak (redroid, 2026-12-08)

- Setup: redroid container (not a phone), build 1.39 (versionCode 49), Cromite 153 with --origin-to-force-quic-on for www.youtube.com, m.youtube.com and i.ytimg.com (QUIC attempts to YouTube forced), filter started after a force-stop, packet capture on any interface for 60 s per run, 3 runs (job quic4, logs /work/shared/ytf-critic/quic-leak4/run1..3/log.txt).
- Filter OFF: 458 / 345 / 432 UDP/443 packets (QUIC flows freely).
- Filter ON: 12-13 UDP/443 packets visible on tun0 per run; 4 per run to learned YouTube addresses, answered ICMP port-unreachable (5 ICMP in total); 0 UDP/443 packets egressed eth0; YouTube pages loaded over the TCP fallback. 3/3 PASS.
- Proven: with QUIC forced, no UDP/443 packet toward YouTube leaves the device while the filter runs; the fail-fast into the proxied TCP path works.
- Not proven: a YouTube address shared with another Google service (YtIpSet is per-IP, so a shared address would take the YouTube treatment), and anything on a real phone (the rig is a redroid container).

## README vs code

docs/GUIDE.md:96 and docs/GUIDE.vi.md:96 ("Supported browsers" / "Trình duyệt được hỗ trợ") name exactly the five ALLOWED packages, say the YouTube app is not filtered, and say Samsung Internet, Brave, Edge, Firefox, Opera, Vivaldi "and any other browser" connect directly, not through the VPN. docs/GUIDE.vi.md:135 repeats the split. All of this matches Browsers.ALLOWED and the addAllowedApplication call. Kiwi is not named; "any other browser" covers it. No README statement is wrong or missing against the code, so this change carries no RED test.
Pins around this: BrowserListTest (the ALLOWED set, manifest <queries>, browser_missing text in both languages, the rig-not-stock strings in docs/BROWSERS.md), DocReadmeTest (both READMEs name every ALLOWED package), PrivateDnsBrowsersTest:173 (both READMEs mention Opera and Vivaldi).

## Not verified

- Chrome Beta/Dev/Canary on a real phone (same Chromium code as stable, not run).
- Brave and Edge trusting user CAs: secondary source only (httptoolkit docs, not run).
- Samsung Internet, Vivaldi, Opera, Kiwi user-CA and DoH defaults: not read from a primary source; the cells say "not verified".
