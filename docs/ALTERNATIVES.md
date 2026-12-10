# Alternatives considered, and why VPN + on-device MITM

Scope: filter youtube.com **in a browser on Android** (hide feed elements, block
by keywords/topics). Status of evidence: [rig] = measured on the redroid 14 +
Cromite 153 test machine (see README "Tested"), [reasoned] = analysis, not
measured. Nothing below was measured on a real phone.

## 1. Browser extension (the Unhook model)

- Feasibility on Android: Chrome for Android has no extension support; Cromite
  has partial support; Kiwi / Firefox for Android run extensions. So an
  extension answers "filter YouTube" only by also answering "switch browsers".
  [reasoned]
- Cost: no VPN, no proxy, no CA install; near-zero CPU/battery. [reasoned]
- UI-change resilience: same failure class as our injected layer - it is the
  same DOM-selector game. An extension sees the DOM directly; our layer sees
  the DOM plus the embedded JSON (ytInitialData, /youtubei/ continuations),
  which lets blocked cards be removed before they render. [reasoned]
- Verdict: simplest where it runs, but it cannot cover Chrome/Cromite, which
  is the target.

## 2. DNS-level blocking (own DoH / RethinkDNS / personalDNSfilter)

- Can only block or allow whole domains. It cannot hide the home feed while
  keeping playback: the feed, search and the player all come from
  www.youtube.com / m.youtube.com. Blocking googlevideo.com kills all video.
  [reasoned]
- Cost: lowest; a DNS forwarder is trivially cheap. [reasoned]
- Verdict: solves a different problem (domain blocking), not feed filtering.

## 3. VPN + on-device MITM (YTFocus)

- Cost [rig]: idle 10 min = 15 CPU ticks + 10 alarm wakeups; browsing 10 min
  (52 page loads) = 238 ticks; proxy latency overhead median +19 ms (~8%) on
  the mweb homepage. No real battery on the rig, so no honest mAh number.
- Card-hide latency [rig]: median 49 ms, rescan before the next paint, plus a
  400 ms backstop when rAF stalls in a hidden tab.
- Resilience [rig]: the JSON layer removes blocked cards from ytInitialData
  and /youtubei/ responses before render; the DOM layer is the fallback.
  YouTube markup changes can still break selectors; csscheck.js proves the CSS
  compiles against its fake DOM, not against YouTube's real one.
- Risk: the per-device CA must be installed once by hand (Android 14 flow
  verified on the rig [rig]); some apps refuse user CAs, but only the two
  browsers are routed through the VPN, everything else bypasses it.

## Summary

| Approach | Works in Chrome/Cromite | Fine-grained feed filtering | Measured cost |
|---|---|---|---|
| Extension | no | yes | ~0 [reasoned] |
| DNS block | yes | no (domain only) | lowest [reasoned] |
| VPN+MITM (YTFocus) | yes | yes | +19 ms/page, 238 ticks/10 min browsing [rig] |

The VPN+MITM design is the only one that both covers the target browsers and
filters feed content; its cost is measured and small, its price is the
one-time CA install and selector maintenance.
