# YTFocus — 5 device checks on real Chrome

Run: GitHub Actions, Android emulator, 2026-12-14. Workflow run https://github.com/StarryuB/ytfocus-app/actions/runs/49313511243 (branch `demo/emulator-video-checks`, script `chrome-checks/device-tests.sh`). Artifacts: `chrome-checks-49313511243` (screenshots, `ui-*.xml`, `log.txt`, `RESULTS.md`, `t6-samples.txt`).

Environment: Android emulator api 34, target `google_apis`, arch `x86_64`, profile `pixel_2`; browser `com.android.chrome` 113.0.5672.136 (real Chrome, not Cromite); app YTFocus 1.0, versionCode 78, sha256 `95545f6c6990b7058641d8bef1b69eae04e44ebe779f5e7827812391c47de7de`.

| # | Test | Result | Measurements |
|---|---|---|---|
| T1 | Clean install, wizard, CA, consent, filter runs in Chrome | PASS | 6 taps (Allow, ALLOW, Not now, Open settings, Turn on, OK); `appops_fallback=0`; tun0 up in 0 s; Chrome on `m.youtube.com/results`: `css=1`, `cls=18`, `cards=40`; app CA `CN=YTFocus CA e08353b7`, PEM sha256 `80da948e68a70b85…`, one file in `/data/misc/user/0/cacerts-added` mode 644 |
| T2 | Reboot: consent reset by Android, notification, recovery | PASS (by design) | boot 26 s; `appops ACTIVATE_VPN: allow` → **ignore** after reboot; notification "Turn YTFocus back on" at **10 s**; tapping it opens the VPN consent dialog, tapping OK returns the app-op to **allow** and the VPN is up **~1 s** later (app-op allow at 15:10:57, OK tapped 15:10:56); Home shows "Filter is on"; Chrome `css=1 cls=18 cards=40`; ≈57 s from boot to filtering again, with 2 user taps |
| T4 | Uninstall | PASS | tun0 1→0, app process gone, package `none`, user CA store 1→1 (the YTFocus CA is left behind, as the app's own guidance says) |
| T5 | Airplane mode 30 s | PASS | tun0 1→1→1, recovery 0 s, pid unchanged (6107), `css=1 cls=18` afterwards |
| T6 | 15 minutes screen off (battery saver) | PASS | tun0 alive in 15/15 one-minute samples, pid unchanged (6107), after wake `css=1 cls=18` |
| T3 | Upgrade | NOT RUN HERE | the repo carries a single APK (vc78), so a real version upgrade cannot be exercised on this workflow. Reinstalling the same build kept the keyword row and the CA (1→1). The 1.67 → 1.0 upgrade was measured separately on the redroid rig before release. |

Notes:

1. Environment as measured: Android 14 emulator (`sdk_gphone64_x86_64`), Chrome 113.0.5672.136, YTFocus 1.0 vc78 sha256 `95545f6c…`. Filtering was verified from the page DOM through the Chrome DevTools protocol (`style#ytf-css`, `ytf-hide-*` classes), not from a screenshot alone.

2. T2 is expected system behaviour, not an app defect. Android resets the `ACTIVATE_VPN` app-op to `ignore` on every boot, so no VPN app can re-establish without the user; YTFocus posts "Turn YTFocus back on" and one tap (plus the consent OK) restores filtering. The measured cost is ~57 s from boot, dominated by the two taps.

3. One measurement flaw, stated so nobody misreads the numbers: the harness checked for a link named exactly `tun0`, so after the VPN was re-established in T2 it reported 0. The VPN really was up, proven by three independent signals: the app-op flipped back to `allow` at the moment OK was tapped, the Home screen showed "Filter is on" (that text appears only while the tunnel is live), and Chrome reported `css=1 cls=18`. A future run should match `tun*` instead of `tun0`.
