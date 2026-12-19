# Merge log: what entered main, and whether it was green

Written by the gatekeeper agent. Every row is one merge into main; the CI column is the workflow "CI" result for that exact sha, looked up when the row was written, and it is left as it came back rather than explained. "squash" rows are PRs that landed as one commit with no PR number in the subject.

| PR | merge commit | merged (local +07) | CI on main |
|---|---|---|---|
| #147 | ec42008 | 2026-12-19T20:11:54+07:00 | success (release-english: a code span is a value, not prose) |
| #146 | a00291a | 2026-12-19T20:22:13+07:00 | success (a topic alone must remove the Home hint; proved red on a throwaway PR) |
| #145 | fc6f8b6 | 2026-12-19T19:04:13+07:00 | success (release 1.3: versionCode 81, the changelog section) |
| #144 | 59370b0 | 2026-12-19T18:40:53+07:00 | success (the merge log picks up #138 through #142) |
| #143 | b0cc1fb | 2026-12-19T18:29:59+07:00 | success (the keyword box has no known failures left) |
| #142 | 21872cc | 2026-12-19T18:08:17+07:00 | success (the merge log catches up on #127 through #137) |
| #141 | f7c75f3 | 2026-12-19T17:59:41+07:00 | success (dead-selector count pinned exactly: 72 and 6, not a floor) |
| #140 | 831b780 | 2026-12-19T17:50:26+07:00 | success (the proxy lock gate catches the access being deleted; 11 -> 15 checks) |
| #139 | cb5a60c | 2026-12-19T17:41:58+07:00 | success (emu probe counts the cards the mobile page renders; the 0/0 column was the probe) |
| #138 | 58c1e38 | 2026-12-19T18:16:57+07:00 | success (Home first-run row; 8 gates followed it, a11y 64/64) |
| #137 | 1ff9851 | 2026-12-19T17:17:20+07:00 | success |
| #136 | 5173737 | 2026-12-19T17:04:31+07:00 | success |
| #135 | f166ca4 | 2026-12-19T16:49:58+07:00 | success (the emu-measure workflow, dispatch only; the two probes registered in gates-not-run) |
| #134 | 6ab2a04 | 2026-12-19T16:33:14+07:00 | success (17/17 jobs; a11y 12/12) |
| #133 | f5f4438 | 2026-12-19T14:46:30+07:00 | success |
| #132 | 9431a1c | 2026-12-19T12:49:56+07:00 | success (behaviour change: a bang before punctuation is a phrase, VS16 dropped in the exact form) |
| #131 | 0740c3e | 2026-12-19T12:08:36+07:00 | success (pin 433 -> 434) |
| #130 | e9e432c | 2026-12-19T11:57:29+07:00 | success |
| #129 | 2f1f8ed | 2026-12-19T11:39:55+07:00 | success (the merged CSS: hideHeader keeps the Sign in button, shorts remember blocked ids) |
| #128 | d644b9a | 2026-12-19T11:20:51+07:00 | success |
| #127 | 16b7b80 | 2026-12-19T02:41:35+07:00 | success (this doc had no row for it when it merged) |
| #126 | fc33933 | 2026-12-19T01:11:42+07:00 | success (carries #74, rebased; one doc line ref re-anchored) |
| #125 | 450a0ae | 2026-12-19T00:30:17+07:00 | success (CI green twice on this sha; fixes the held-frame race behind the #74 red) |
| #123 | f9b5d76 | 2026-12-18T20:49:28+07:00 | success (CI twice on this sha; the Perf workflow first run failed cold_sweep_ms 66.7 vs 45 and passed on re-run) |
| #122 | 1ac5680 | 2026-12-18T19:54:37+07:00 | success |
| #121 | 12db906 | 2026-12-18T19:21:11+07:00 | success |
| #120 | 2e25063 | 2026-12-18T18:44:18+07:00 | success |
| #119 | 8e03738 | 2026-12-18T18:03:50+07:00 | success |
| #72 | fb374e8 | 2026-12-18T15:31:26+07:00 | success |
| #115 | 2b59ef0 | 2026-12-18T15:19:53+07:00 | success (2nd attempt; 1st failed on the TcpBridgeCore flake) |
| #114 | c6d81bb | 2026-12-18T14:51:29+07:00 | success |
| #113 | 56edcb5 | 2026-12-18T09:58:55+07:00 | success |
| #112 | c30d4ed | 2026-12-18T02:13:19+07:00 | success |
| #111 | 56de17c | 2026-12-18T02:04:16+07:00 | success |
| #110 | 66a5537 | 2026-12-18T01:56:15+07:00 | success |
| #109 | 1ab18c5 | 2026-12-18T01:20:07+07:00 | success |
| #106 | f15281a | 2026-12-18T01:10:04+07:00 | success |
| #108 | 3382eee | 2026-12-17T23:52:41+07:00 | success |
| #107 | ab75ecc | 2026-12-17T23:29:13+07:00 | success |
| #105 | 5fdce2f | 2026-12-17T22:56:18+07:00 | success |
| #104 | da6eeb3 | 2026-12-17T22:44:35+07:00 | success |
| #97 | 3b0a9ff | 2026-12-17T22:35:12+07:00 | success |
| #34 | 37f8412 | 2026-12-17T22:03:37+07:00 | success |
| #102 | a0b4a4d | 2026-12-17T21:49:05+07:00 | success |
| #101 | 0b75659 | 2026-12-17T21:40:32+07:00 | success |
| #100 | 9fd76b2 | 2026-12-17T21:32:42+07:00 | success |
| #99 | 0db8b1c | 2026-12-17T21:18:17+07:00 | success |
| #98 | 661e2c8 | 2026-12-17T21:17:56+07:00 | cancelled |
| #103 | 721a1b0 | 2026-12-17T21:10:12+07:00 | success |
| #94 | 9718e6f | 2026-12-17T20:44:32+07:00 | failure |
| #95 | ea87b38 | 2026-12-17T20:34:34+07:00 | success |
| #93 | c7be12e | 2026-12-17T20:24:31+07:00 | success |
| #96 | 1483363 | 2026-12-17T20:07:25+07:00 | success |
| #91 | 06e8b99 | 2026-12-17T19:57:42+07:00 | success |
| #92 | 0687911 | 2026-12-17T19:21:55+07:00 | success |
| #90 | f0b8fa7 | 2026-12-17T19:03:17+07:00 | success |
| #88 | a7ccc7d | 2026-12-17T18:55:34+07:00 | success |
| #87 | fd5c3d5 | 2026-12-17T18:46:21+07:00 | success |
| #86 | 559bf36 | 2026-12-17T18:14:32+07:00 | success |
| #85 | 531545d | 2026-12-17T18:03:04+07:00 | success |
| #84 | 499dfc6 | 2026-12-17T17:43:13+07:00 | success |
| #82 | 3b23184 | 2026-12-17T17:02:11+07:00 | success |
| #80 | 7476214 | 2026-12-17T16:56:45+07:00 | cancelled |
| #81 | 00b5674 | 2026-12-17T16:48:35+07:00 | cancelled |
| #73 | e15338a | 2026-12-17T15:40:34+07:00 | success |
| #76 | c6fe578 | 2026-12-17T15:24:45+07:00 | success |
| #70 | 6c28db8 | 2026-12-17T14:58:05+07:00 | success |
| #75 | 24221b8 | 2026-12-17T14:26:01+07:00 | success |
| #71 | b25d181 | 2026-12-17T14:04:10+07:00 | success |
| #69 | b24a8b5 | 2026-12-17T11:31:57+07:00 | success |
| #68 | dfdec71 | 2026-12-17T09:16:11+07:00 | success |
| #67 | 65fa1a5 | 2026-12-17T03:20:09+07:00 | success |
| #41 | 8ad21e1 | 2026-12-16T23:32:35+07:00 | success |
| #66 | c8c8a25 | 2026-12-16T23:01:50+07:00 | success |
| #65 | 3a6d73d | 2026-12-16T22:49:40+07:00 | success |
| #35 | 9bf7220 | 2026-12-16T22:22:32+07:00 | success |
| #44 | 4247522 | 2026-12-16T22:11:32+07:00 | success |
| #64 | 1c9c8e1 | 2026-12-16T20:48:33+07:00 | success |
| #63 | fb7170c | 2026-12-16T18:14:22+07:00 | success |
| #62 | 61128cd | 2026-12-16T17:55:58+07:00 | success |
| #61 | b562e87 | 2026-12-16T17:22:40+07:00 | success |
| #59 | f55b53a | 2026-12-16T13:48:32+07:00 | success |
| #60 | 47fcc9d | 2026-12-16T13:16:14+07:00 | success |
| #58 | 5a3c5e2 | 2026-12-16T12:58:31+07:00 | success |
| #57 | 9e7c12c | 2026-12-16T12:45:56+07:00 | success |
| #56 | 603ce68 | 2026-12-16T12:22:05+07:00 | success |
| #55 | 4406126 | 2026-12-16T11:52:38+07:00 | success |
| #54 | ef33480 | 2026-12-16T11:21:58+07:00 | success |
| #53 | 374814c | 2026-12-16T10:27:30+07:00 | success |
| #25 | f2476f3 | 2026-12-16T10:04:23+07:00 | success |
| #51 | 6c0de33 | 2026-12-16T05:28:17+07:00 | success |
| #52 | a1723b2 | 2026-12-16T05:14:40+07:00 | success |
| #50 | 8064365 | 2026-12-16T04:56:40+07:00 | success |
| #40 | d2790dc | 2026-12-16T04:41:55+07:00 | success |
| #46 | de9eb36 | 2026-12-16T04:19:39+07:00 | success |
| #42 | 9e69b23 | 2026-12-16T03:56:50+07:00 | success |
| #15 | 591da1b | 2026-12-16T03:37:44+07:00 | success |
| #47 | bc5efff | 2026-12-16T03:35:24+07:00 | cancelled |
| #39 | 5e41fd9 | 2026-12-16T03:19:22+07:00 | success |
| #43 | 2868da1 | 2026-12-16T03:10:42+07:00 | cancelled |
| #48 | 6cf6306 | 2026-12-16T02:50:32+07:00 | success |
| #32 | 516b514 | 2026-12-16T02:34:11+07:00 | success |
| #36 | 63b5dd3 | 2026-12-16T02:22:07+07:00 | success |
| #45 | 29c3470 | 2026-12-16T02:07:17+07:00 | success |
| #49 | 0a1733e | 2026-12-16T01:49:23+07:00 | success |
| #37 | ae43c3d | 2026-12-16T00:16:23+07:00 | success |
| #23 | fe669fd | 2026-12-15T23:54:18+07:00 | success |
| #38 | b29ceeb | 2026-12-15T23:51:17+07:00 | cancelled |
| #22 | 3b1de08 | 2026-12-15T23:51:05+07:00 | cancelled |
| #24 | 5fa5066 | 2026-12-15T23:01:56+07:00 | success |
| #10 | 4c8f2fd | 2026-12-15T22:39:41+07:00 | cancelled |
| #30 | f661bfe | 2026-12-15T22:13:13+07:00 | success |
| squash | 582b2ba | 2026-12-15T21:04:25+07:00 | success | settings: back up and restore every setting as a versioned JSON file (#8) |
| squash | e599138 | 2026-12-15T12:34:00Z | cancelled | ci: ride out Maven outages — three attempts with a pause, and cache the Robolectric jars |
| squash | e7a6b76 | 2026-12-15T11:45:18Z | success | ci: retry the unit test task once when Maven drops the Robolectric jar |
