# Chrome variants, profiles and Incognito: what the filter covers (code + sources)

## Package identities

| Variant | Package id | Check |
|---|---|---|
| Chrome stable | com.android.chrome | in Browsers.ALLOWED, the manifest queries block and the browser_missing text (pinned by BrowserListTest) |
| Chrome Beta | com.chrome.beta | same; the Play page with this id exists (Chrome Beta) |
| Chrome Dev | com.chrome.dev | same; the Play page exists (Chrome Dev) |
| Chrome Canary | com.chrome.canary | same; the Play page exists (Chrome Canary (Unstable)) |
| Cromite | org.cromite.cromite | same; not on Play (the fetch returned not found), the id comes from the Cromite project |

Package-id verification details are in docs/BROWSERS.md ("Verified names").

## Which user's Chrome the VPN covers

The VPN is built in the user or profile the YTFocus app itself runs in. The allowlist loop resolves package names with the app's own packageManager and calls builder.addAllowedApplication(pkg) (YtVpnService.kt:331-343, isUsableBrowser at :504-508). Android runs one VPN per user or profile: "Your app connects the system networking for a user (or a work profile) to a VPN gateway. Each user (or work profile) can run a different VPN app... There's only one active service per user or profile" (developer.android.com/develop/connectivity/vpn). The same package name in another user or profile is a separate installation that this VPN does not see.

Android's relevant user types (source.android.com/docs/devices/admin/multi-user): profile.MANAGED (work profile), profile.CLONE (the OEM dual-app feature: two instances of one app), profile.PRIVATE (Private Space; apps are installed as separate copies, source.android.com/docs/security/features/private-space), full.SECONDARY (a second Android user).

| Where the browser runs | Package ids | Filtered by YTFocus installed in the main user? |
|---|---|---|
| Main user (where YTFocus is installed) | the five above | yes |
| Work profile (profile.MANAGED) | same ids, separate install | no: one VPN per profile (README states this; a decided limitation) |
| Second Android user (full.SECONDARY) | same ids, separate install | no: one VPN per user |
| Private Space (profile.PRIVATE) | same ids, separate copies | no |
| Dual-app clone (profile.CLONE, an OEM feature) | same package id, clone user | no |
| Any of the above, with YTFocus itself installed inside that user or profile | the five above | installing YTFocus inside that profile is the only way to filter it; not checked |

If no allowed browser is usable in the current user, the VPN refuses to start: with an empty allowlist it would cover every app of that user (YtVpnService.kt:345-348, StartGate). The allowlist is exactly what scopes the VPN.

## Incognito

An Incognito tab is the same package, the same process, the same Android user and the same CA store. Nothing in the code knows or cares about tab type: capture is per package (addAllowedApplication), the MITM decision is per TLS SNI (FilterConfig.isTarget), injection is per HTTP response, and the DNS relay answers whatever the browser resolves. So Incognito tabs are filtered like normal tabs, and Chrome's Secure DNS setting (shared by normal and Incognito tabs) behaves the same for both.

Rig check (redroid container, not a phone; 2026-12-08; build 1.39 versionCode 49 debuggable; Cromite 153.0.8010.37; script /tmp/ttfb_incognito_nolock.sh on Y, log /tmp/fin/ttfb-incognito.txt): a CDP incognito browser context (Target.createBrowserContext works on this Cromite) and a normal tab both loaded https://m.youtube.com/results?search_query=french&hl=vi through the filter, and both pages carried the injected #ytf-css element. The injection reaches Incognito tabs exactly like normal tabs, as reasoned. Keyword hiding was not demonstrated in either tab in this run: both probes saw hidden=0 because no keyword-matching cards had rendered when probed (an early-snapshot artifact, fixed in v2 of the script). The logcat 'TTFB forge' delta was 0 for both loads: that line is not emitted on this path, so 0 is uninformative, not evidence against forging. Still open: keyword-hide equivalence inside an Incognito tab (v2 re-run queued), and any check on a real phone.
Rig check (redroid container, not a phone; 2026-12-08; build 1.39 versionCode 49 debuggable; Cromite 153.0.8010.37; script /tmp/ttfb_incognito_nolock.sh on Y, log /tmp/fin/ttfb-incognito.txt): a CDP incognito browser context (Target.createBrowserContext works on this Cromite) and a normal tab both loaded https://m.youtube.com/results?search_query=french&hl=vi through the filter, and both pages carried the injected #ytf-css element. The injection reaches Incognito tabs exactly like normal tabs, as reasoned. Keyword hiding was not demonstrated in either tab in this run: both probes saw hidden=0 because no keyword-matching cards had rendered when probed (an early-snapshot artifact, fixed in v2 of the script). The logcat 'TTFB forge' delta was 0 for both loads: that line is not emitted on this path, so 0 is uninformative, not evidence against forging.

v2 re-run (same rig, same build, same day; log /tmp/fin/ttfb-incognito-v2.txt, screenshots /tmp/fin/ttfb-incognito-v2-normal.png and -incognito.png): the script now waits for rendered cards and raises the browser activity before capturing. Both the normal tab and the CDP Incognito context PASS: hidden=1, cards=0, #ytf-css present, and the block notice rendered ("Ket qua da bi an / Bi chan boi bo loc tu khoa YTFocus" - Results hidden / Blocked by the YTFocus keyword filter). The normal-tab screenshot shows the browser at m.youtube.com with exactly that notice (the v1 screenshots had wrongly shown the YTFocus app). The Incognito screenshot is black - consistent with Android's secure-window flag on Incognito surfaces - so the Incognito evidence is DOM-level (the CDP probe), not pixels. The TTFB-forge delta stayed uninformative (normal 0, Incognito -2). Demonstrated on the rig: the page-level keyword block works the same in an Incognito tab as in a normal tab - in both, the whole results page was blocked and the notice rendered. NOT demonstrated in this run: per-card hiding, in either tab. Both probes saw cards=0 because the run blocked the whole page before any keyword-matching card rendered, so no individual cards existed to compare. Still open: per-card hiding inside an Incognito tab (and in a normal tab on the rig), and anything on a real phone.
An Incognito tab is the same package, the same process, the same Android user and the same CA store. Nothing in the code knows or cares about tab type: capture is per package (addAllowedApplication), the MITM decision is per TLS SNI (FilterConfig.isTarget), injection is per HTTP response, and the DNS relay answers whatever the browser resolves. So Incognito tabs are filtered like normal tabs, and Chrome's Secure DNS setting (shared by normal and Incognito tabs) behaves the same for both. Caveat: no rig run or device check used an Incognito tab; this follows from the capture layer sitting below the browser UI, not from a measurement.

## README vs code

Before this change docs/GUIDE.md:89 / docs/GUIDE.vi.md:89 named only the work profile: correct, but narrower than the model. The change extends both lines to name a second user, Private Space and dual-app clones, and adds an Incognito line in both languages; ReadmeProfileModelTest pins the new statements in both languages (written RED first). DocParityTest compares docs/GUIDE.md and docs/GUIDE.vi.md line for line (line kinds, numbers, code spans); the edits keep all three equal, verified locally with the same comparison. No README statement contradicted the code.

## Not verified

- Behavior on a real multi-user device, a real work profile, a real Private Space or a real OEM clone: the sources are the Android docs above; no device check (the README says the same for the work profile).
- Incognito keyword hiding specifically: injection into Incognito tabs is verified on the redroid rig (2026-12-08); hiding of keyword-matching items inside an Incognito tab is not yet demonstrated (v2 re-run queued); nothing Incognito-related is checked on a real phone.
- Incognito keyword hiding specifically: the page-level block (whole results page blocked, notice rendered) is proven in an Incognito tab on the redroid rig (2026-12-08, v2 re-run), DOM-level evidence (the Incognito screenshot is black under the secure-window flag). Per-card hiding inside an Incognito tab is NOT proven: the v2 run blocked the whole page (cards=0), so no rendered cards existed to compare. Nothing Incognito-related is checked on a real phone.
- Incognito filtering on a real phone (reasoned from the capture layer).
- profile.CLONE availability is OEM-dependent (AOSP does not ship the full feature).
