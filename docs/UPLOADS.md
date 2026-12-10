# Uploads through the MITM relay

Every `*.youtube.com` host is a MITM target (`FilterConfig.isTarget`), so browser uploads - youtubei POSTs,
comment/like/subscribe, Studio resumable PUTs to upload.youtube.com - are relayed by `Http1.relay`, not tunnelled.
What happens to a request body, by shape:

## Content-Length bodies
- `<= SMALL_BODY` (32 KB): buffered, charged to BodyBudget with `force` (a small POST waits for nothing).
- `<= STREAM_REQ_MIN` (1 MB): buffered when BodyBudget has room, streamed when it does not (never a 413 for a
  legitimate POST because the proxy is busy).
- `> STREAM_REQ_MIN`: streamed in 32 KB pieces (`Http1.kt` relayImpl, `streamReq`). Never buffered, never replayed.
  No total time limit: a 50 MB upload on a slow link is fine as long as bytes keep moving.

## Chunked bodies
- Buffered up to `MAX_CHUNKED` (16 MB), budget-charged per chunk, then forwarded with a Content-Length.
- Budget exhausted mid-body: spilled (`ChunkSpill`) and streamed on as chunked, with no total cap (the spill loop in `relayImpl` has none; `MAX_BODY` only limits one `readN`).
- Over `MAX_CHUNKED`: streamed on like a big Content-Length (no 413 for size alone, no total cap either, same as Content-Length).

## Timeouts (write and idle)
- Client socket idle: `MITM_IDLE_MS` = 120 s between requests (MitmSession).
- Buffered request body: `BODY_TOTAL_MS` = 120 s TOTAL (Deadline), however many bytes trickle.
- Streamed/spilled upload: no total; each read waits at most `uploadIdleMs` = 60 s (Limits.uploadIdleMs) and each
  write to the origin is stall-guarded at the same 60 s (`StallGuardOut` + `Watch` closes a jammed origin socket).
- Origin answer head: `HEAD_TOTAL_MS` = 15 s total from its first byte; origin socket read timeout 30 s.
- A 50 MB upload on a slow network therefore survives any steady trickle; a full 60 s stall ends it with a 502.

## Expect: 100-continue
Answered at once by the relay before the body is read (`relayImpl`), so a client never hangs waiting for it;
the header itself is stripped upstream (`SKIP_REQ`). Pinned by RelayFuzzTest.expect100ContinueIsAnsweredSoTheClientSendsItsBody.

## Trailers
Chunked trailer FIELDS are consumed and dropped (readChunked/readHeaders) on both the buffered and the spilled path.
The `Trailer` HEADER is stripped upstream (`SKIP_REQ`): the relay re-frames every body, so it must not announce
fields it never sends (Http1UploadModelTest).

## Keep-alive and retry
Keep-alive is kept after exactly-framed bodies (the canary `/__ytf_canary` answer closes after an unread streamed
body). A streamed or spilled body is never replayed (`bodyStarted`): on failure mid-upload the client gets a clean
502 or a close. Non-idempotent POSTs are never retried; only a stale pooled socket that failed before any response
byte gets one free retry on a fresh connection.

## Memory
BodyBudget is shared by request and response bodies (`BodyHold` per relay, returned in `finally`). A held request
body is charged before it is read; streamed uploads hold one 32 KB buffer. Existing pins: uploadsTimes8Stream,
uploadsTimes8SurviveA64MbHeap, uploadOver64MbIsAcceptedAndStreamedWholeToTheOrigin, clientThatLeavesMidUploadEndsQuietly
(RelayLimitsTest).
