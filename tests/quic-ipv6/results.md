# QUIC and IPv6 measurements

Raw output of `tools/rig-quic-ipv6.sh`, one row per device run. The JVM half of the evidence (the app's own decision
code replayed with real inputs) is in docs/QUIC_IPV6_EVIDENCE.md and is produced by `QuicIpv6BypassEvidenceTest`.

No device row exists yet. An emulator has no real IPv6, so the IPv6 row there is expected to read "not measured",
and that is not evidence of safety.

| Scenario | Browser | Keyword still visible | Transport evidence | Verdict |
| --- | --- | --- | --- | --- |
