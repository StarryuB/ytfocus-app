# Fault paths: RED to GREEN expected results

Nothing here was compiled or run when this table was written (rig-a was paused). "RED" is the expected result at the RED commit, with the stub or old behaviour still in place. "GREEN" is the expected result at the fix commit. Any difference from this table is a finding: say whether it is a product bug or a wrong test expectation.

Run: `flock /tmp/ytf-build.lock ./gradlew testDebugUnitTest --tests <class>` (JVM tests only, no assemble, no sign).

| Area | Test class | RED commit | Fix commit | Expected at RED | Expected at GREEN |
|---|---|---|---|---|---|
| CA on disk expired, damaged or mismatched; leaf from expired CA | CaFaultTest | cd200ea | 887ffa2 | key/cert mismatch and expired-forge cases fail; the rest pass (guards) | all pass |
| 3 handshake failures in 5 min tunnel the host for 5 min (window was 60 s until 3191c8e) | MitmFailPolicyTest | d41265c, 3191c8e | bd9190f, ac77081, c21e665 | fails (stub never tunnels); at 3191c8e threeFailuresInFiveMinutesTunnelTheHost fails | all pass |
| Home note MISSING / PAUSED / EXPIRING (30 days) | CaHealthTest | 46940d5 | aec19e5 | fails (stub returns NONE) | all pass |
| No VPN without a supported browser | StartGateTest, WatchdogGateTest | 404f629, 73ea600 | 79056ad, e79538c | fail (stubs keep old behaviour) | all pass |
| Stalled client window gets RST | TcpBridgeCoreTest (zero-window cases) | 404f629 | 79056ad | fail | all pass |
| CSP stripped only for injectable HTML | CspScopeTest | 404f629 | 79056ad | fails | pass |
| Existing CSP behaviour kept (default strips) | Http1CspTest | n/a | n/a | passes | passes (default parameter unchanged) |
| DNS falls back to network resolvers | DnsSystemFallbackTest, DnsUpstreamTest | 73ea600 | e79538c | DnsSystemFallbackTest fails; DnsUpstreamTest passes (8.8.8.8 order unchanged) | all pass |
| Offline filter-list fetch backs off 1 h | FilterOfflineBackoffTest, FilterUpdateE2ETest | 73ea600 | e79538c | backoff test fails; E2E passes | all pass |
| QUIC flow stays known while traffic flows | QuicTtlTest, YtIpSetTest | 6195d73 | 309be9a | QuicTtlTest fails; YtIpSetTest passes | all pass |
| Plain relay read timeout 30 s | PlainRelayTest | 6195d73 | 309be9a | fails | pass |
| Tunnel cap 128 | TunnelLimiterTest | 6195d73 | 309be9a | fails | pass |
| Stop sent with startService | StopStartTest, StopPolicyTest | 6195d73 | 309be9a | StopStartTest fails; StopPolicyTest passes | all pass |
| Blind SNI hosts go to the browser IP | RouteTest (FlowRoute cases) | 4864379 | 256fe6f | fails (stub sends every SNI flow to the proxy) | all pass |
| Proxy crash loopback scenarios (proxy down, no answer, 502, dies mid-transfer) | TcpBridgeCoreTest | 32f938d (no separate RED) | n/a | may already pass (guards) | pass |
| Direct flows end after 300 s idle | TcpBridgeCoreTest (idle cases) | 7c3cf0b | 3d9d2c8 | 2 idle tests fail | all pass |
| AAAA NODATA for YouTube names | DnsAaaaYtTest | e433183 | 404ba5d | aaaaForYouTubeNamesGetsNodata fails; other 3 pass | all 4 pass |
| AAAA for other names still passes | DnsUtilTest (aaaaPassesThrough, name "www") | n/a | n/a | passes | passes |
| Plain relay never forwards proxy credentials | PlainRelayAuthTest | b2965f2 | 0d309e7 | fails (origin sees Proxy-Authorization and X-YTF-Auth) | pass |
| Only certificate alerts count as a rejected handshake | MitmRejectTest | b2965f2 | 0d309e7 | socketClosedMidHandshakeIsNotARejection and onlyCertificateAlertsCount fail; the untrusting-client test passes | all pass (risk: JDK alert wording) |
| Paused clears when the tunnel window ends | CaTrustStateTest | b2965f2 | 0d309e7 | pausedEndsWhenTheTunnelWindowEnds fails | all pass |
| Unreadable CA key is kept, not replaced | CaReadErrorTest | b2965f2 | 0d309e7 | fails (old code swallows the IOException and replaces) | pass |
| Refused tunnel closes the client, slot released on throw | GuardedTunnelTest | b2965f2 | 0d309e7 | refusedTunnelClosesTheClient fails; other 2 pass | all pass |
| CA load error at start is caught | CaStartTest | 3bbe563 | 7e8c5e5 | ioErrorFromTheCaIsCaughtNotThrown and anyStartupExceptionIsCaught fail (exception propagates); readableCaIsUsable passes | all pass |

Notes:
- Compile risk (never compiled): HomeScreen.kt (string with a format argument, home_cert_expiring), ProxyServer.kt, MitmSession.kt, YtVpnService.kt, FilterList.kt, TcpBridge.kt. A compile error is not a test failure: send the first error lines.
- Rig scenarios (not JVM): `/data/tmp/ytf-fault-rig.sh` on rig-b: ipv6, video-plays, vpn-drop, doze, cromite-kill, app-kill, app-force-stop, net-change, ca-removed.

Merged tree (the service-path change merged with the settings fault-path change 6b9ed64):

| Area | Test class | RED commit | Fix commit | Expected at RED | Expected at GREEN |
|---|---|---|---|---|---|
| Watchdog back-off 1,2,4,8,10 min | WatchdogBackoffTest | 893ae0a | 4acf9f5 | doubling and cap tests fail | all pass |
| Missing consent disarms watchdog | ConsentDisarmTest | 893ae0a | 4acf9f5 | missingConsentDisarmsTheWatchdog fails | all pass |
| Notifications-off note rule | NotifNoteTest | 893ae0a | 4acf9f5 | runningWithNotificationsOffShowsTheNote fails | all pass |
| NOTIF_OFF priority in Home notices | HomeNoticeTest | 3191c8e | c21e665 | notificationsOffComesAfterPrivateDnsAndBeforePagesFiltered and the single-note case fail; the stopped case passes | all pass |
