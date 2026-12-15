# VI docs parity

Base: 4b2e2d6b (z20: d6bd880a). Not compiled, not run (gradle closed); the checks below were done by reading and by a Python replica of DocParityTest.

## Checked
README, RELEASE_NOTES_1.0, RC_CHECKLIST and KNOWN_LIMITS, EN against VI: kind of each line, numbers (1.000 = 1,000; 3,8 = 3.8), code spans.

| File | Result |
|---|---|
| RELEASE_NOTES_1.0, RC_CHECKLIST | line for line, no difference |
| README | 1 pointer line missing in VI, 1 step differs (below) |
| KNOWN_LIMITS | VI covers the first 18 lines only; 1 bullet differs |

## Fixed
| Where | Was | Now | Source |
|---|---|---|---|
| docs/GUIDE.vi.md step 4 | first restart "after about a minute" | next watchdog check, up to 5 min (1 min with the lockdown on, a few seconds on self-stop or swipe), gaps up to 10 min; adds "Android 14 and later" | Watchdog.kt INTERVAL_MS 60 s, RUNNING_MS 5 min, MAX_MS 10 min |
| docs/GUIDE.vi.md "Giới hạn" | no pointer to KNOWN_LIMITS | pointer line like EN | docs/GUIDE.md line 85 |
| KNOWN_LIMITS.vi.md Large bodies | "chunked over 16 MiB is not filtered"; no Content-Length sentence | sent on as it arrives (was HTTP 413 until 0561a247); Content-Length over 1 MiB passed on unread (read from the code, not run) | Http1.kt MAX_CHUNKED, STREAM_REQ_MIN |
| KNOWN_LIMITS.md Large bodies | no "a third of the heap under 128 MiB" | added (VI already had it) | HeapCap.cap |
| KNOWN_LIMITS.vi.md end | nothing about the rest | one line: technical sections are EN only | - |

## Pins
DocParityTest: line count, kind, numbers and code spans for README, RELEASE_NOTES, RC_CHECKLIST, first 18 lines of KNOWN_LIMITS; the watchdog sentence; the large-bodies claims; the two pointer lines.

## Left open (closed since)
The KNOWN_LIMITS technical sections (measured captures, other hosts, duplicate JSON keys, search watch card, hidePlaylist) are now translated into KNOWN_LIMITS.vi.md (technical terms, code, URLs kept in English). The pointer line saying they are EN only is removed. DocParityTest now compares the whole file; the hidePlaylist EN: line is kept as is in the VI file so the files stay line for line.

## Not checked
Meaning drift in the README paragraphs beyond numbers and code spans (only a spot read); the first 18 KNOWN_LIMITS bullets were compared by numbers and code, not by a full read.
