# Real bugs fixed in YTFocus and Tally (2026-12-06)

Product bugs only (wrong behaviour, a hang, an out-of-memory, a leaked resource, a wrong filter). Each row is one sentence and the SHA of the fix.
"Status": `main` means it was in origin/main when this was written; `branch` means it is still on its own branch, not merged.
The numbers come from the red/green logs of each work session. The rows that did not come from a fault-injection session were copied from the commit message and not re-run.

> History, may be out of date (checked against the code on 2026-12-08): every YTFocus SHA is in the repo; the Tally SHAs T1 to T14 are not checked here. Three numbers changed after these rows were written: row 10 "pages over 8 MB" is now 6 MiB for HTML and 4 MiB for JSON (Http1.kt MAX_REWRITE, MAX_REWRITE_JSON); row 19 "at most 512 flows" is now 256 (TcpBridge.MAX_FLOWS); row 20 once said 6 hours and the row was corrected to 24 hours (YtIpSet.ttlFloorMs). The other numbers (5 minutes, 30 seconds, 15 seconds, 10 seconds, 64 KB) match the code.

## 1. Proxy and HTTP/1.1 relay

| # | Bug (before the fix) | SHA | Status |
|---|---|---|---|
| 1 | A failed origin left the browser with a dropped connection; now it gets a full 502 page | 6cb1fd2 | main |
| 2 | A POST was replayed when the origin failed; now a non-idempotent request is never replayed | 6cb1fd2 | main |
| 3 | A broken status line, or a body that hung with no length, was passed on as a complete page | 6cb1fd2 | main |
| 4 | A CONNECT tunnel lived forever when both sides went quiet; now it closes after 5 minutes | 35ec9f7 | main |
| 5 | Reading the request head had no timeout; now 30 seconds | 35ec9f7 | main |
| 6 | Body, chunk and gunzip had no limit (an OOM risk); now there is a ceiling, and an unknown Content-Encoding or broken gzip passes through unchanged | 17ca06a | main |
| 7 | The payload could land in a fake `</head>` inside a script, style or comment; now it goes before the real `</head>` | b6aa884 | main |
| 8 | A client sending `Expect: 100-continue` hung waiting for a 100 that never came | 4245562 | main |
| 9 | obs-fold headers were not joined; conflicting Content-Length was not refused; HEAD lost the origin's Content-Length | 4245562 | main |
| 10 | 8 parallel connections, each a 40 MB gzipped HTML page: `OutOfMemoryError` (512 MB heap, up 488 MB). Now a page over 8 MB passes through without injection and the heap grows 11 MB | 9376907 | main |
| 11 | A body with no length was read into RAM without limit (80 MB cost 342 MB); now it streams (40 MB) | 9376907 | main |
| 12 | A client that closed halfway through its request made `relay()` throw `EOFException`; now it returns quietly | 9376907 | main |
| 13 | A browser that connected and then went silent mid-handshake held a thread and a socket forever; now a 15 second timeout | e942a3c | main |
| 14 | A request line that is not HTTP/1.x (for example `PRI * HTTP/2.0` from an h2 client) was passed up to YouTube; now it gets 400 and nothing goes to the origin | e942a3c | main |
| 15 | Reading the CONNECT answer from the local proxy in TcpBridge had no timeout; now 15 seconds | e942a3c | main |
| 16 | An idle origin socket was reused after the origin had closed it; now it expires after 30 seconds and is probed before use | 2099899 | main |
| 17 | The injected payload was escaped wrongly: a `<` in embedded JSON could break the script tag, and a `</head>` inside a quoted attribute, a title or a textarea was taken for the real one | 49c8691 | main |
| 18 | Responses through the proxy kept Alt-Svc (which can send the browser to QUIC; inferred from the commit message); now Alt-Svc is removed | 61ee363 | main |

## 2. VPN, packets, TcpBridge

| # | Bug (before the fix) | SHA | Status |
|---|---|---|---|
| 19 | A broken or fragmented IPv4 packet, or a wrong UDP length, reached the TCP/UDP path, and the TCP flow table had no ceiling. Now PacketGuard drops them and there are at most 512 flows | 96f4a5c | main |
| 20 | QUIC over UDP 443 went around the filter; now a YouTube address is refused for at least 24 hours (renewed while packets are refused) and another site's UDP is still forwarded | b88c960, cc5ca91 | main |
| 21 | A dataSync foreground service is capped by Android 15 at 6 hours in 24; DNS had no fallback; the pool was kept when the default network changed | e9e6c64 | main |
| 22 | After a phone restart the VPN lost its permission without telling the user; now there is a notification that turns it back on | 90f5b52 | main |
| 23 | **ACK race in TcpBridge**: an ACK that arrived before `sndNxt` was updated was dropped, closing the window for 200 ms each time. A 32 MB download reached 7.7 MB in 30 seconds (about 0.25 MB/s); after the fix 239 MB/s (JVM loopback, an upper bound) | 835fbe6 | main |
| 24 | The queue toward the origin had no limit: a fast client and a slow origin left 4.1 MB in RAM per flow; now the advertised window shrinks with the queue, at most 64 KB | 49d65e5 | main |
| 25 | Data the client sent after its own FIN was ACKed; now it gets RST and the flow is dropped | 49d65e5 | main |
| 26 | A client RST did not close the origin socket: the worker waited to read until the origin closed. Now `kill()` closes the socket, with a check for a kill that runs before the socket is assigned. Open then RST, 10 rounds x 512 flows: all 5120 sockets closed | 49d65e5 | main |
| 27 | After the origin closed, the worker slept a fixed 2 seconds; now it closes as soon as both sides have closed and ACKed (1 ms instead of 1501 ms) | 49d65e5 | main |
| 28 | The same race as #23 on the FIN path | 49d65e5 | main |
| 29 | An idle TcpBridge thread lived 60 seconds after a burst of 512 flows; now 10 seconds (537 threads left after 15 seconds, now 25) | 1d13fdd | main (1.21) |

## 3. Content filter (injection.js, JsonFilter, keywords)

| # | Bug (before the fix) | SHA | Status |
|---|---|---|---|
| 30 | One invalid selector broke the whole selector group; now only that selector is dropped. A keyword list that is not an array is ignored | 22e65ba | main |
| 31 | Whole-word matching used a RegExp that could throw "too large" and recompiled per keyword; the NFKD order cost quadratic time | df46b93 | main |
| 32 | Folding accents made Korean, kana and Thai words collide; now accents are folded for Latin, Greek and Cyrillic only | 172f3b5 | main |
| 33 | A very long run of marks was not capped before NFKC when a keyword was parsed | a92b6db | main |
| 34 | Every change swept the whole feed: 2000 cards took 23 seconds; now only new nodes are swept, 1.1 seconds (jsdom) | 2243f95 | main |
| 35 | The whole Shorts shelf on home and search stayed in place; now the shelf is removed and non-Shorts shelves stay | 6c6fa5c | main |
| 36 | A blocked Short led to a "not available" page; now it is skipped and the next Short plays | a8650c0 | main |
| 37 | An m.youtube.com page that embeds ytInitialData as a JS string was not filtered; now it is decoded, filtered and encoded again | de2bb0e | main |
| 38 | On a channel page a whitelisted channel still lost its own videos: the channel was read from the first "by" in a video's aria-label, so a title containing "by" gave "james webb by bright side mystery" and the whitelist missed it (1,004 of 20,221 cards on 399 channel pages, 4.97%); now the last "by" before the view count wins (492) and a co-author counts for both directions (286), missed-hides 13 before and after | 8d8b70e, a57a2a8 | branch |

## 4. Settings and UI

| # | Bug (before the fix) | SHA | Status |
|---|---|---|---|
| 38 | A damaged settings file threw into the collector; now it falls back to defaults. SharedPreferences writes use `commit()` so a sudden stop does not lose them | 58cb9ab | main |
| 39 | Editing topics read and wrote outside a transaction, so an old list could overwrite a new topic; now it is atomic in DataStore | e83230f | main |
| 40 | Adding a topic and pressing Back left an empty duplicate "New" topic | dddcd3d | main |
| 41 | Two Vietnamese translations were wrong; an automatic check was added | 9f5e87a | main |
| 42 | The Back button was smaller than 48dp, the large button did not shrink with the font scale, and contrast was low | 9b9272e | main |
| 43 | **TCP window race in TcpBridge**: the advertised window was read before the write lock, so a packet carrying the old (near zero) window could be written after the ACK that reopened it, and the client never saw the window open. Now both happen under one lock. Not compiled, not run; the cause is read from the code | ad22a31 | branch |
| 44 | The same shape as 43 for seq/ACK numbers: `sendAck` and the data packets read `rcvNxt` outside the lock, so an old ACK number could be written after a newer one (the client drops the old ACK together with its window update). Now both are read under the lock. A two-thread test exists (not run) | 09f90c9 | branch |

## 5. Tally (repo StarryuB/tally, not YTFocus)

The SHAs here are Tally's. "main" means it is in Tally's origin/main (checked with `merge-base --is-ancestor`); "branch" means it is pushed to its own branch, not merged.
The first four rows are bugs found and fixed here. The rest were read from the commit messages in Tally's git log and not re-run.

| # | Bug (before the fix) | SHA | Status |
|---|---|---|---|
| T1 | A refused resume (the agent returned an error, or did not pass the pre-check) lost the agent and every other resumed session; now a healthy agent is kept | 012b568 | branch |
| T2 | The settings file was written non-atomically and lost or truncated a line on a sudden stop; now it is written atomically with fsync | 5bf3c93 | branch |
| T3 | Stop could not be pressed while resuming; now Stop ends in under 2 seconds and keeps the history and the draft | bb04c02 | branch |
| T4 | A permission request with no usable choice left the turn stuck on a card that could not be answered; now it is refused | 4db0c04 | main |
| T5 | A blocked write to the agent's stdin hung the worker; now it has a time limit, and the idle timer restarts after the permission is answered | 22758b9 | main |
| T6 | Stop had to wait out the idle window while blocked on a request write; now it cuts in at once | 73292dc | main |
| T7 | A frame that is not progress (another session's update, a stray reply, bare JSON) restarted the idle timer; now only progress frames do | e6ce6bc | main |
| T8 | A frame that arrived after a cancelled result leaked into the next turn; now it is dropped | ba19a70 | main |
| T9 | A failed or cancelled turn lost the attached session, and after the agent died there was no Resume button; now the most recent attached session is kept | 843d6dc | main |
| T10 | Text typed into a conversation whose session was lost was lost too; now it moves to the new input box | 82cea4d | main |
| T11 | A pages.json with a BOM, or one of 0 bytes, was treated as broken; now a BOM is accepted and 0 bytes means "not written yet" | 5c33334 | main |
| T12 | Rendering a markdown deck took quadratic time on long lines; now linear | 730db9e | main |
| T13 | Pressing Enter on a line over 1 MB cut the line before the event filter ran; now nothing is sent | 7dee0ec | main |
| T14 | Editing a line over 1 MB froze the UI; now it only reads, and the whole line can still be deleted | ac2201e | main |

## Not verified, or not done

- The YTFocus rows that did not come from a fault-injection session (groups 3 and 4, and rows 16 to 22) and Tally's T5 to T14 were read from the commit messages only.
- T12, T13 and T14: the "before the fix" text is inferred from the commit subject (the diff was not read).
- The speed numbers (MB/s) were measured on JVM loopback, not on a phone. Not run on the rig.
- There is no check for the real packet loop in `YtVpnService` (it needs a `VpnService`).
- QUIC: the policy as the code has it today (UdpPolicy.classify): UDP/53 goes to the DNS relay; every UDP port to an address already learned as YouTube is refused with ICMP (24 hour floor, since 2ed3b4b9); UDP/443 to an unknown address is refused with ICMP; UDP/443 to an address resolved for another site (300 s) and all other UDP are forwarded. Row 20 records the v1.17 fix. The final decision is Main's.
