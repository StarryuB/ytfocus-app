# Interim 1xx answers through the MITM relay

What the HTTP/1 relay does with every informational answer in both directions, where it does it, and the test that pins it. The relay never forwards an origin's 1xx to the browser; the only 1xx a browser ever sees is the 100 Continue the relay writes itself. Nothing here may hang: every refusal is loud (501 or a clean 502) inside the head deadline.

## Request direction (browser to relay)

| Case | Behavior | Where | Pinned by |
| --- | --- | --- | --- |
| `Expect: 100-continue` | the relay answers `HTTP/1.1 100 Continue` itself, before reading the body, so a client that waits for it sends the body right away; the Expect field is hop-by-hop (SKIP_REQ) and never reaches the origin, so the origin sends no 100 of its own | Http1.kt:976 (relayImpl), Http1.kt:76 (SKIP_REQ) | RelayLimitsTest.expectContinueGets100ThenTheAnswerAndTheBodyArrivesWholeWithoutExpectUpstream, RelayLimitsTest.expect100ContinueIsAnsweredLocallyAndNeverReachesTheOrigin |
| `Upgrade` request (WebSocket) or a nested CONNECT | refused 501 + close before the origin is contacted; the buffered path cannot relay a protocol switch and says so instead of hanging. YouTube live features are long-polled /youtubei POSTs, not WebSockets, so no YouTube page needs the tunnel | Http1.kt:964 (relayImpl), Http1.kt:526 (isUpgrade) | WsUpgradeTimeoutTest |

## Response direction (origin to relay)

| Case | Behavior | Where | Pinned by |
| --- | --- | --- | --- |
| 100 / 102 / 103 ahead of the final answer | read and discarded in one loop; a 103's Link preload hints are not forwarded (a hint only, never correctness) | Http1.kt:1105 (relayImpl interim loop) | RelayLimitsTest.interimAnswersFrom100To103AreSwallowedAndOneFinalAnswerIsSent, HttpStreamFuzz2Test |
| chain of several 1xx then 200 | the same loop; the browser gets exactly one final answer | Http1.kt:1106 (relayImpl) | RelayLimitsTest.interimAnswersFrom100To103AreSwallowedAndOneFinalAnswerIsSent, fuzz: Http1ResponseKeepAliveFuzzTest, Http1SeedFuzzTest |
| 101 Switching Protocols from the origin | never swallowed and never relayed: the loop throws and the browser gets a clean 502 | Http1.kt:1107 (relayImpl) | RelayFuzzTest.anUnsolicited101IsNotSwallowedAsInformational, RelayLimitsTest.originSwitchingProtocols101IsAnswered502NotRelayed |
| an interim's Content-Length | shapes nothing: the final answer is framed by its own head | Http1.kt:1106 (relayImpl) | RelayLimitsTest.anInterimAnswersContentLengthDoesNotShapeTheFinalAnswer |
| a non-101 answer carrying an Upgrade header | the header means nothing without a 101 and is dropped hop-by-hop | Http1.kt:58 (clientResponseHeaders) | RelayLimitsTest.non101AnswerWithAnUpgradeHeaderDropsIt |
| 1xx and a body | 1xx have no body by definition; noBody in responseFraming | Http1.kt:200 (responseFraming) | Http1ResponseModelTest, Http1ResponseKeepAliveFuzzTest |

## The interim cap

At most 8 interim answers per response; the 9th fails the exchange with a clean 502, inside the head total deadline, never a hang (Http1.kt:1107 (relayImpl)). Real chains are 1 to 3 (a 100, plus one or two 103 Early Hints), so 8 is generous headroom, and an origin that floods interims is cut like any other misbehavior. Pinned by RelayLimitsTest (nine 103s are a 502, not a hang) and by HttpStreamFuzz2Test (an interim flood stays well-formed).

## Adjacent: an early final answer during a streamed upload

Not a 1xx, but the other direction's version of the same question: the relay writes the upload, then reads the answer, on one thread. An origin that answers early and closes fails the upload write through StallGuardOut; the browser gets a clean 502 (the request was already sent, so it is not replayed). No read waits on the other direction.
