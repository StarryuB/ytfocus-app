# Proxy tail latency: what the local proxy adds to a YouTube request (rig measurement)

## What this measures

How much latency the full filter path adds to one YouTube request in the browser, on the rig:

- **browser**: the request goes through the whole filter path (VPN tun, userspace TCP termination in TcpBridge, local MITM proxy, upstream).
- **direct**: the same request from the host, bypassing the filter.
- **added** = browser minus direct, in milliseconds.

Two phases: **idle** (browser quiet) and **load** (background tabs active). ttfb = time to first byte; hs = the handshake the client side of that path performs.

## Setup and labels

- Rig "Y": a redroid Android container on the rig-b host. NOT a real phone; absolute numbers transfer only as a model.
- Build 1.39 (versionCode 49, debuggable); Cromite 153.0.8010.37 in the foreground.
- n = 30 per phase and path. Raw log: /tmp/fin/ttfb-proxytail.txt on rig-b.

## Numbers (ms)

| phase | browser-ttfb p50 | browser-ttfb p95 | direct-ttfb p50 | direct-ttfb p95 | added-ttfb p50 | added-ttfb p95 |
|---|---|---|---|---|---|---|
| idle | 23 | 32 | 17 | 22 | +5 | +15 |
| load | 21 | 40 | 17 | 24 | +4 | +23 |

| phase | browser-hs p50 | browser-hs p95 | direct-hs p50 | direct-hs p95 | added-hs p50 | added-hs p95 |
|---|---|---|---|---|---|---|
| idle | 7 | 13 | 15 | 19 | -8 | -2 |
| load | 7 | 14 | 15 | 18 | -8 | -1 |

## Reading the numbers

- The filter path adds single-digit milliseconds at the median (about +4 to +5 ms) and at most a few tens of milliseconds at p95 under load. That is the tail cost of the tun, the userspace TCP termination and the local proxy on this rig.
- added-hs is negative **by construction**: browser-hs is the browser's handshake to the local proxy on loopback, while direct-hs is a real TLS handshake to the origin across the network. The two handshakes have different endpoints, so a negative added-hs does not mean the proxy is faster than a direct connection.

## Caveats

- redroid container, not a real phone (see "Setup and labels").
- The direct baseline runs on the host: its NAT route differs from the in-container route by about one hop, so added-ttfb is measured against a slightly different path.
- Background tabs and the origin connection pool (warm, reused connections) shift ttfb between runs; a warm pool can make added-ttfb negative in individual runs.
- n = 30 on a shared host: rig noise is the same order as a few milliseconds, so no claim is made below that scale.

## Not shown here

- Real phone hardware or any carrier network.
- The QUIC-to-TCP fallback path; that is covered in docs/TLS_EDGE.md.
