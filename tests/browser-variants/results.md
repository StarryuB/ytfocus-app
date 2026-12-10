# Browser variants and the WebView model: results

Question: for Chrome (stable/Beta/Dev/Canary), Cromite, Brave, Edge, Firefox, Samsung Internet,
Opera, DuckDuckGo, Vivaldi, in-app WebView and the YouTube app, does the code, the README and
docs/BROWSERS.md agree on what YTFocus does?

Method: read vpn/Browsers.kt, AndroidManifest.xml queries, YtVpnService (per-app routing),
strings.xml (browser_missing), README EN/VI and docs/BROWSERS.md on the base commit; verified
external claims against primary sources; pinned the agreement in tools/browser-variants-test.js.

RED-first: the pin test failed 5 cases on the unpatched docs (3 missing rows, missing DuckDuckGo /
WebView evidence links, missing QUIC rollout link) and passes after the BROWSERS.md patch.
The 3 mutation self-tests pass on both runs.

## The table

| App | Trusts user CA | Result with YTFocus | README / docs say | Match? |
|---|---|---|---|---|
| Chrome (stable) | yes (Chromium source, trust_store_android.cc) | filtered | "Only Chrome ... and Cromite are filtered" | yes |
| Chrome Beta/Dev/Canary | same Chromium code (not run) | filtered | same line | yes |
| Cromite | NO by default; flag allow-user-certificates opts in | filtered only after the flag; install step 2 says so | same line + install note | yes |
| Brave | not verified | bypasses the VPN (not in the allowed list), never filtered | "Brave ... not" | yes |
| Edge | not verified | bypasses the VPN | "Edge ... not" | yes |
| Firefox | off by default (Secret Settings, bugzilla 2090777) | bypasses the VPN; even routed it would fail the MITM CA | "Firefox ... not" | yes |
| Samsung Internet | not verified | bypasses the VPN | "Samsung Internet ... not" | yes |
| Opera | not verified | bypasses the VPN | BROWSERS.md row (README line lists examples only) | yes |
| DuckDuckGo | not verified (system WebView browser, issues 834/7128) | bypasses the VPN | missing row | FIXED (row added) |
| Vivaldi | not verified | bypasses the VPN | BROWSERS.md row | yes |
| WebView inside an app | host app decides; API 24+ default is no user CA | bypasses the VPN (host app not in the list) | missing row | FIXED (row added) |
| YouTube app + mods (Vanced, ReVanced) | not verified (pinning reported, no primary source read) | bypasses the VPN: neither blocked nor tunnelled | "The YouTube app is not filtered" | yes; row added for completeness |

## Not checked

- Brave, Opera, Samsung Internet, Vivaldi user-CA and DoH behavior: no primary source read;
  irrelevant to YTFocus today because none of them enters the VPN.
- ECH in Chrome: no primary source.
- YouTube app certificate pinning: widely reported, no primary source read here; irrelevant
  because the app never enters the VPN.
