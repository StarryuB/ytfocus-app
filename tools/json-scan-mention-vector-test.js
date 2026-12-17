/* Regression vector for the JSON scan: one mention that cannot be parsed must not stop the
 * scan, the cards after it still have to be read (#72).
 * Fixture is inline and ready; the behavioural half needs the app's JSON filter, which is
 * Kotlin (app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt), so this file cannot run
 * it here: java 11 is on the box but the tree has no gradle wrapper and no dependency cache.
 * Until that JVM half exists this file self-SKIPs (exit 0) and only checks its own fixture.
 * Pre-fix tree must be red: on the commit before #72 the card after the bad mention is lost. */
const fs = require('fs');
const path = require('path');
const root = path.join(__dirname, '..');
const kt = path.join(root, 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt');

const FIXTURE = {
  contents: [
    { type: 'video', title: 'before the bad mention', channel: '@ok' },
    { type: 'video', title: 'bad mention card', channel: 'this is not a mention @' },
    { type: 'video', title: 'after the bad mention', channel: '@still-here' },
  ],
};
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };

ok(FIXTURE.contents.length === 3, 'fixture holds the card before, the unparseable mention and the card after');
ok(FIXTURE.contents[2].title === 'after the bad mention', 'the card after the bad mention is the one that must survive');
ok(fs.existsSync(kt), 'the JSON filter this vector targets is still at ' + path.relative(root, kt));

if (bad) { console.log('FAIL json-scan-mention-vector ' + bad); process.exit(1); }
console.log('SKIP json-scan-mention-vector: fixture ready, the assertion needs the JVM JSON filter (no gradle wrapper on this box).');
console.log('SKIP pre-fix tree must be red: before #72 the scan stops at the bad mention and the third card is never read.');
process.exit(0);
