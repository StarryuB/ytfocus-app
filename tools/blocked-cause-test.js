/* The empty-state page must name the filter that really hid the results (owner 2026-12-10).
   blockedCauseText is the one place that wording lives, so the three states are checked by running it. */
const fs = require('fs');
const path = require('path');
const root = process.argv[2] || '.';
const src = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const m = src.match(/function blockedCauseText\(cause, vi\) \{[\s\S]*?\n  \}/);
if (!m) { console.log('FAIL no blockedCauseText in injection.js'); process.exit(1); }
const fn = eval('(' + m[0] + ')');
let bad = 0;
function ck(what, got, want) { if (got !== want) { console.log('FAIL ' + what + ': ' + JSON.stringify(got) + ' != ' + JSON.stringify(want)); bad++; } }

ck('keyword/en', fn('kw', false), 'Blocked by the YTFocus keyword filter');
ck('topic/en', fn('topic', false), 'Blocked by the YTFocus topic filter');
ck('both/en', fn('both', false), 'Blocked by the YTFocus filters');
ck('keyword/vi', fn('kw', true), 'Bị chặn bởi bộ lọc từ khóa YTFocus');
ck('topic/vi', fn('topic', true), 'Bị chặn bởi bộ lọc chủ đề YTFocus');
ck('both/vi', fn('both', true), 'Bị chặn bởi bộ lọc YTFocus');
ck('unknown falls back to the keyword wording', fn('', false), 'Blocked by the YTFocus keyword filter');

/* the page picks the cause once, and the query path is always the keyword filter */
/* 1.48: a blocked query can also have been emptied by a Show-only topic, so the data cause upgrades it to "both" */
if (!/var dc = docCause\(\);\s*\n\s*var cause = queryBlocked \? \(dc === 'topic' \|\| dc === 'both' \? 'both' : 'kw'\) : \(dc \|\| 'kw'\);/.test(src)) { console.log('FAIL the cause is not chosen in checkSearchPage'); bad++; }
if (!/s\.textContent = blockedCauseText\(cause, vi\);/.test(src)) { console.log('FAIL the subtitle does not follow the cause'); bad++; }
if (!/results\.parentNode\.insertBefore\(blockedNotice\(cause\)/.test(src)) { console.log('FAIL the notice is inserted without a cause'); bad++; }
if (!/sp\.appendChild\(blockedNotice\(cause\)\)/.test(src)) { console.log('FAIL the fallback notice is inserted without a cause'); bad++; }

/* the Kotlin layer is the only side that knows a Show-only topic dropped the cards */
const kt = fs.readFileSync(path.join(root, 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'), 'utf8');
for (const [what, re] of [
  ['kwHit set on a hide keyword', /if \(byKw\) kwHit = true/],
  ['topicHit set on a Show-only miss', /if \(byTopic\) topicHit = true/],
  ['both causes are evaluated for one card, so "both" is reachable', /val byTopic = showActive && !\(showKw\.any/],
  ['ytfRemovedCause written', /root\.put\("ytfRemovedCause", if \(bl\.kwHit && bl\.topicHit\) "both" else if \(bl\.kwHit\) "kw" else "topic"\)/],
]) if (!re.test(kt)) { console.log('FAIL ' + what); bad++; }

console.log(bad === 0 ? 'ALL GREEN blocked-cause (3 states x 2 languages + fallback)' : bad + ' FAILED');
process.exit(bad === 0 ? 0 : 1);
