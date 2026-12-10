# observer burst (jsdom stand-in, NOT phone/Chrome). Benches: tools/observer-burst-bench.js <rev>, RED test tools/observer-rescan-test.js <rev>.
Feed of 300 cards, then 20 batches (150 ms apart) of 500 added nodes. Revs: 8d7741cb (mutation-storm fix: dedup + requeue) and abf17af6 (fuzz rich-item fix, no dedup). jsdom ms are not phone ms; ratios and counts are what carry.
## 8d7741cb
| scenario | callbacks | records/cb | cb ms p50/p95/max | flushes | flush ms p50/p95/max | scanNode calls (ms/call) | scanCard calls |
| one500 (500 cards, 1 insertAdjacentHTML) | 20 | 1 | 0.33/228/228 | 18 | 162/463/463 | 18 (196, scope = the feed DIV) | 93900 |
| each500 (500 appendChild) | 20 | 500 | 0.81/165/165 | 20 | 142/377/377 | 20 (159, scope = feed DIV) | 111000 |
| noncard500 (text/comment/script/span) | 20 | 500 | 0.95/13.9/13.9 | 20 | 15/23/23 | 20 (14.4, feed DIV) | 6000 |
| noncard100 (100 per batch) | 20 | 100 | 0.55/7.2 | 20 | 14.9/22/22 | 1020: 20 DIV + 500 SCRIPT + 500 SPAN (0.3 avg) | 6000 |
Correctness in all: matching_not_hidden 0, wrongly_hidden 0.
## abf17af6 (no dedup)
one500: 20 cb, flush p50/p95 213/637 ms, scanNode 20 calls x 192 ms, scanCard 112000.
noncard100: flush p50/p95 271/352 ms (vs 15/22 on 8d7741cb), scanNode 2000 calls (1000 on the feed DIV), scanCard 300000 (vs 6000). The dedup in 8d7741cb is what removes it; the two branches diverge, a merge needs both.
(each500/noncard500 on abf17af6 did not finish in time, killed.)
## Findings
1. Batch with >150 added (the "many" branch) or any text/comment add: the observer marks the whole PARENT dirty and flushDirty runs scanNode(parent) = querySelectorAll of every container selector over the whole feed + scanCard on every card. Feed grows 300 -> 10300: 1 scanNode = 160-196 ms (jsdom) and ~5000 scanCard per batch: 93900-111000 scanCard calls to judge 10000 new cards (~10x redundant, O(N) per batch, O(N^2) total).
2. Non-element mutations (text, comment) cannot add a card but mark the parent anyway: A) 400-card feed + 1 text + 1 comment node -> 400 scanCard calls on 8d7741cb (800 on abf17af6). noncard500: 6000 scanCard calls for 0 new cards, 14 ms per flush on 300 cards (grows with feed size).
3. scanNode on a non-card element itself is cheap: ~0.02 ms per SPAN/SCRIPT (8d7741cb, 1000 nodes ~20 ms of the 307 total; the rest is the 20 parent scans).
4. flushDirty groups: 500 records -> dirty 500 -> 1 flush per burst (rAF), 20 flushes for 20 batches; dedup makes the parent scan once per flush on 8d7741cb.
5. Observer callback itself: p50 0.3-0.95 ms; the 146-229 ms p95 is the first-record work in the callback... (not isolated; callback is synchronous with the DOM insert in jsdom).
## RED (real runs, injection.js NOT edited)
node tools/observer-rescan-test.js <rev>: A (text+comment appended, want 0 scanCard) -> 400 on 8d7741cb, 800 on abf17af6 = RED. B (200 new cards in one insert into a 1000-card feed, want <= 400 scanCard) -> 1200 on both = RED.
Proposal (not applied): in the observer, (a) skip a childList record whose addedNodes contain no element (text/comment) instead of markDirty(parent); (b) in the "many" case mark each added top-level element dirty (they are already dedup'd and capped) rather than the parent, or scan only the added subtrees; keep the parent fallback only when the records exceed the 300 cap. Needs the Fuzz/flushDirty owner to confirm it keeps the recycled-card re-judge (abf17af6).
Not measured: phone, real Chrome, real YouTube batch sizes (a real continuation adds ~20-30 cards; 500 is a stress).
