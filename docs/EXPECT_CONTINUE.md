# Expect: 100-continue and interim 1xx answers (audit 2026-12-08, no defect)

Who answers a client's `Expect: 100-continue`, what the client sees of an origin's 1xx, and why
neither side can wait on the other. Response-side 1xx details (101, 103, caps) are in
INTERIM_1XX.md; this file is the Expect handshake itself.

## The proxy answers 100 itself, immediately

`Http1.kt:974-977`: when the request head carries `Expect: 100-continue` the relay writes
`HTTP/1.1 100 Continue` to the client at once - before the streaming decision, before reading a
byte of the body, before the origin is asked anything. The Expect header is then dropped with the
other hop-by-hop names (`Http1.kt:76-79` SKIP_REQ), so the origin never takes part in the
handshake. The origin cannot make the client wait, and the client cannot make the origin wait:
there is no deadlock path.

- Pinned, small body: 100 comes first, then the final answer, the body arrives whole, and no
  Expect line reaches the origin (RelayLimitsTest.kt:1131).
- Pinned, live socket: a client that holds its body until the 100 gets it while the relay is
  already waiting - the anti-deadlock pin (RelayFuzzTest.kt:214).
- Pinned, streamed upload: a 3 MB body with Expect still gets its 100 first (the write sits
  before the stream/buffer branch at `Http1.kt:982-986`), the body arrives whole and unbuffered,
  Expect stays off the wire upstream
  (RelayLimitsTest.expectContinueWithAStreamedUploadGets100FirstThenTheWholeBodyArrives).

A client that ignores the 100 and sends the body anyway is indistinguishable from one that never
sent Expect: the body is read by the same framing rules either way.

An Expect value that is not 100-continue gets no 100; the header is still stripped and the
request is relayed normally (RFC 9110 10.1.1 only obliges a final answer, which the origin
supplies through the relay).

## Origin 1xx: swallowed, capped, never relayed

The response side skips 1xx blocks while reading the status line (`Http1.kt:1134-1140`):

- 100/102/103 from the origin never reach the client; exactly one final answer is sent
  (RelayLimitsTest.kt:1509; fuzz mixes in Http1SeedFuzzTest.kt:149,
  Http1ResponseKeepAliveFuzzTest.kt:110).
- More than 8 interim answers is an error (`Http1.kt:1142`), so a 1xx flood cannot hold the
  connection; stray blank lines between blocks are capped the same way (`Http1.kt:127`).
- 101 Switching Protocols is refused with 502, never relayed (RelayLimitsTest.kt:1513) - the
  relay speaks HTTP/1.1 only and a protocol switch would desync the keep-alive stream.

When the client sent Expect and the origin *also* sends a 100, the client still sees exactly one
100 (its own, from the relay): the origin's interim is skipped like any other 1xx before the
final answer is forwarded.
