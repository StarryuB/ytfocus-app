// aapt2 refuses an unescaped apostrophe in a string resource, and that failure lands at :app:mergeDebugResources, so the
// whole build stops and no test ever runs. It happened on 2026-12-13 with setup_skip_cert = "Skip for now (YouTube won't be
// filtered)": every Kotlin test and every node check stayed green while the app could not be assembled. This reads both
// strings.xml files and fails on any apostrophe that is neither escaped with a backslash nor written as &apos;.
// Run: node tools/strings-apostrophe-test.js
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };
const BS = String.fromCharCode(92), AP = String.fromCharCode(39);
const unescaped = (body) => /(^|[^\\])'/.test(body.replace(/&apos;/g, ''));
ok(unescaped('Skip for now (YouTube won' + AP + 't be filtered)'), 'the check flags a plain apostrophe');
ok(!unescaped('Skip for now (YouTube won' + BS + AP + 't be filtered)'), 'the check accepts a backslash-escaped apostrophe');
ok(!unescaped('Skip for now (YouTube won&apos;t be filtered)'), 'the check accepts &apos;');
for (const rel of ['app/src/main/res/values/strings.xml', 'app/src/main/res/values-vi/strings.xml']) {
  const src = fs.readFileSync(path.join(root, rel), 'utf8');
  let n = 0, hits = 0;
  for (const m of src.matchAll(/<(string|item)([^>]*)>([\s\S]*?)<\/\1>/g)) {
    n++;
    if (unescaped(m[3])) {
      hits++;
      const name = (/name="([^"]+)"/.exec(m[2]) || [])[1] || '?';
      ok(false, rel + ': <' + name + '> has an unescaped apostrophe: ' + m[3].trim().slice(0, 70));
    }
  }
  ok(n > 100 && hits === 0, rel + ' holds ' + n + ' string entries, ' + hits + ' with an unescaped apostrophe');
}
console.log(bad ? 'FAIL strings-apostrophe' : 'PASS strings-apostrophe');
process.exit(bad ? 1 : 0);
