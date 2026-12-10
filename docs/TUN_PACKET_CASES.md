# Tun packets: size and hostile cases

What the tunnel does with each odd packet that reaches the tun fd. Read from `YtVpnService.runTunLoop`, `PacketGuard`, `TcpBridge` and `DnsUtil`, and the tests named below; not run on a device. Confidence 85% for the table, medium for the MTU line (the app sets no MTU, so the system default applies; the default of 1500 is the assumption every size below rests on).

Only the allowed browsers send traffic into the tun, so these packets come from a browser's own network stack, not from arbitrary apps. A hostile case is a damaged packet, not an attacker, but the loop is written to survive both.

## Sizes

- The tun is built without `setMtu`, so it keeps the system default, taken as 1500. `tools/tun-size-test.js` fails when an MTU is set or any size below stops fitting it.
- Read buffer: 32767 bytes. A read longer than the packet's own length field is trimmed to that field; bytes after it are ignored.
- UDP payload limit 1472 (1500 minus the 20 byte IPv4 header and the 8 byte UDP header), used twice in `YtVpnService.kt` (forward and reply) and once as `TUN_MAX_PAYLOAD` in `DnsUtil`.
- TCP: we send segments of at most 1400 bytes (`MSS`). `TcpUtil.sendMss` takes the client's MSS option, 536 when it gives none, never below 128, never above ours. 1400 plus 40 header bytes fits 1500.

## Cases

| Case | What the code does | Result | Pinned by |
| --- | --- | --- | --- |
| Read of 0 bytes | `TunReader` sleeps and the loop continues | Nothing sent, no spin | TunReaderTest |
| Packet shorter than a header (under 20 bytes) | `PacketGuard.parse` returns null | Dropped | PacketGuardTest, TunPacketFuzzTest (cut at any byte) |
| Bad version, header length, or total length past the read | `parse` returns null | Dropped | PacketGuardTest, PacketGuardDiffFuzzTest |
| IPv4 fragment (MF set or an offset) | `parse` returns null, no reassembly | Dropped, no ICMP | PacketGuardTest, TunPacketFuzzTest (`ipv4FragmentsAreDropped`) |
| IPv4 with options | The header length skips them | Handled like any packet | TunPacketFuzzTest |
| Packet larger than the MTU | Not expected: the kernel fragments or the sender uses a smaller size. A fragment is dropped as above. A UDP payload over 1472 that still arrives is answered with an ICMP unreachable, not forwarded | Dropped or refused | none for the 1472 branch itself; the size test pins the constants |
| UDP reply from the network over 1472 | Dropped in the reader thread (`dp.length > 1472`) | Dropped, the client retries | size test pins the limit |
| DNS answer over the client's size or 1472 | `DnsUtil.fitReply` returns the question with TC set | The client retries over TCP | DnsFuzzTest, DnsHostileFuzzTest |
| TCP header length under 20 or past the segment | `PacketGuard.tcpOk` false | Dropped | PacketGuardTest, TunPacketFuzzTest (`aFalseTcpHeaderLengthChangesNothing`) |
| TCP MSS option odd, repeated, zero, or cut | `TcpUtil.mssOption` returns null or a value; `sendMss` clamps to 128..1400 | Segment size stays in range | TunPacketFuzzTest (`oddSynOptionsNeverBreakTheSegmentSize`) |
| Wrong IPv4 or TCP or UDP checksum | Not verified anywhere | Accepted like any other packet | TunPacketFuzzTest (`aWrongChecksumIsAcceptedLikeAnyOther`) |
| IPv6 | Never walked. A bare TCP or UDP packet between unicast addresses gets an ICMPv6 unreachable (rate limited), everything else is dropped | The browser falls back to IPv4 | Ipv6SinkTest, PacketGuardDiffFuzzTest |
| IPv6 extension header chain | `icmp6Allowed` accepts only next header 6 or 17, so a chain is dropped without an answer | Dropped | PacketGuardTest, PacketGuardDiffFuzzTest, TunPacketFuzzTest |
| IPv6 payload length past the read | `parse6` returns null | Dropped | Ipv6SinkTest |
| Any exception while one packet is handled | `tunPacketFailed` counts it and the loop goes on | Dropped, never a crash | TunLoopGuardTest |
| Random or mutated packets | The same paths | No exception, flow table stays bounded | TcpBridgePacketFuzzTest, TunPacketFuzzTest, PacketGuardTest |

## Findings

No crash path found, so no RED test. Two notes, neither a bug:

1. The wrong-checksum case is accepted on purpose. The packets come from a local network stack that computed them, and verifying would cost CPU for no protection.
2. The UDP limit 1472 is two literals in `YtVpnService.kt` and one constant in `DnsUtil`. They agree today and the size test pins that. The branch for a forwarded UDP payload over 1472 cannot be reached with an MTU of 1500, because a larger datagram arrives as fragments and fragments are dropped first.

Not verified: that the tun MTU really is 1500 on every supported Android version and maker. A device check is `adb shell ip link show` on the tun while the filter runs.
