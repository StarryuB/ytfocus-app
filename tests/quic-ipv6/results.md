# QUIC and IPv6, measured on a device

Rows are appended by `tools/rig-quic-ipv6.sh`. No harness row exists yet: no device or rig was reachable from the lane
that built it, and the emulator never brought up a tun (tun0 count 0, empty logcat). An empty table here is not a pass.

The device measurements that do exist were taken with `tcpdump` on a clean Android container, not with this harness:
they are in the "Device half" section of `docs/QUIC_IPV6_EVIDENCE.md` (packet counts with the filter off and on, and a
per-uid UDP/443 probe). The JVM half, which measures the decision code and not the browser, is in the same file.

| Scenario | Filter | Browser | Page | Load | Sockets and netlog | VPN after | Verdict |
| --- | --- | --- | --- | --- | --- | --- | --- |
