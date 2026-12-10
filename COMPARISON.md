# Approach comparison (free methods only)

Goal: hide YouTube videos by title/channel keyword and apply Unhook-style toggles in Chrome/Cromite on Android.

Evidence level: M = measured on redroid 14 by us, R = reasoned from how the method works (not measured), U = unverified.

| Approach | Title/channel filter | Unhook CSS/JS toggles | Works in Chrome/Cromite | CPU | Battery | Resilience to YouTube UI changes |
|---|---|---|---|---|---|---|
| VPN + local MITM through TcpBridge (this app; no system HTTP proxy is set, YtVpnService.kt:318) | yes, M (16/16 loads in both runs) | yes, M | yes, M, also with browser proxy=direct | ~2.4% of one core under load, 1.7% idle, 30 min soak 87/87 OK, RSS ~150 MB, M (the older proxy mode, no longer in the code, measured ~2.1% under load) | not measured (no battery in redroid), U | JS/CSS selectors can break; data-level (JSON) filter survives layout changes, R |
| Own DoH / DNS-only blocking | no: only whole domains, R | no, R | yes, R | very low, R | low, R | immune to UI changes but cannot do per-video filtering, R |
| Browser extension (Firefox Android, Kiwi) | yes, R | yes, R | no: Chrome/Cromite on Android lack extension support, R | in-browser, U | U | same selector risk; fastest to patch, R |
| Accessibility-service overlay | partial, R | no | yes | continuous screen scraping, U | U | fragile, R |

Conclusion so far (evidence-limited): only the VPN+MITM family satisfies all requirements in Chrome/Cromite. The app now uses only the TcpBridge path: it does not depend on the browser honoring a VPN proxy. The older proxy mode, no longer in the code, used ~10-15% less CPU (measured, 2 alternating rounds). Extension and DoH rows are not measured here; extensions need a different browser (Firefox/Kiwi), which the rig does not have.
Not measured anywhere: battery, IPv6, large uploads, DoH-enabled Cromite, stock Chrome.
