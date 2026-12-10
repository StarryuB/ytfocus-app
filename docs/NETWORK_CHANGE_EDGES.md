# Network change edge cases while the filter runs

What the proxy, the tun and the watchdog do for each network event. Read from `YtVpnService.kt`, `NetChange.kt`, `RebuildGate.kt` and `DnsUpstream.kt`, not run on a phone. The app never calls `setUnderlyingNetworks`, so the system treats the default network as the one under the VPN. That is the documented behaviour for a VPN that sets none.

Two watchers exist. The default-network callback does the work. If registering it throws, a 60 s poll takes over (`startNetPoll`). Both now give the same plan to `applyNet`.

| Event | What the callback sees | What the service does | Worst result |
| --- | --- | --- | --- |
| Wi-Fi to mobile, or back | `onAvailable` for the new network, later `onLost` for the old one | Pooled origin sockets, DNS preference, UDP flows, TCP flows and live proxy sessions are reset at once. The late `onLost` is ignored (`isStaleLost`) so it cannot reset the new network | A page in flight fails once and the browser retries |
| Airplane mode on | `onLost`, no new network | The same resets run with no new network. The tun stays up. DNS and origin connections fail until a network returns | Pages fail with network errors, as without the filter. Nothing is torn down |
| Airplane mode off, or the network returns after any gap (10 minutes or more) | `onAvailable` with no earlier network | Pools and the DNS preference are dropped. Nothing else is stale, because the loss already reset it. If the link has gained or lost IPv4 since the tun was built, `checkRebuild` runs | If IPv4 availability changed: tear down after a debounce of up to one minute, then the watchdog restarts in 3 s. The filter is off for that time (known, on the owner's list) |
| New network is IPv6 only, or dual stack after IPv6 only | `onLinkPropertiesChanged` | `checkLinkChange` tears the run down once per minute at most, only while the watchdog is armed | Same as the row above |
| DNS servers of the same network change | `onLinkPropertiesChanged` | Nothing: the relay asks its own servers first and the network's servers only after both fail, read at the time of each query | None |
| Private DNS turned on, off or to another host while running | no event | `PrivateDns` is read when a name is asked (`strictPrivateDns`, `privateDnsHost`), so the next query follows the setting. No rebuild | Names resolved over the provider's encrypted channel are not seen by the filter (listed in KNOWN_LIMITS.md) |
| Callback registration throws, network switches | no callback | The poll, every 60 s, compares the active network with the last one and applies the same plan | Up to 60 s before the reset, instead of at once |

## Found and fixed

The poll fallback looked only at IPv4. After a Wi-Fi to mobile switch it left pooled origin sockets, UDP flows, TCP flows and live proxy sessions on the old network until an idle limit (5 to 30 minutes for TCP flows, per `NetChange`). It now keeps the last network handle, seeds it when the poll starts, and calls `applyNet` with `NetChange.plan` when the handle changes or the network is gone. `NetPollResetTest` pins this. The callback path was not changed.

## Limits

Not traced on a device. The callback itself fails rarely (`SecurityException`, `TooManyRequestsException`, see UNCAUGHT_SWEEP.md), so the fixed path is rare. Confidence: high on the callback table, medium on how Android reports the order of `onAvailable` and `onLost` for a switch.
