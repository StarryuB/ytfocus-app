# QUIC and IPv6, measured on a device

Rows are appended by `tools/rig-quic-ipv6.sh`. No row exists yet: no device or rig was reachable from the lane that
built the harness, and the emulator never brought up a tun (tun0 count 0, empty logcat). An empty table here is not a
pass. The JVM half of the evidence, which measures the decision code and not the browser, is in
`docs/QUIC_IPV6_EVIDENCE.md`.

| Scenario | Filter | Browser | Page | Load | Sockets and netlog | VPN after | Verdict |
| --- | --- | --- | --- | --- | --- | --- | --- |
