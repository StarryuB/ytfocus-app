// postmerge-check.sh runs other scripts by path. Nothing checked that those paths are in the tree, so a step could call a
// file that was deleted months ago and the only symptom was a step that failed every time (tools/vi-doc-quotes-test.js,
// removed 2026-12-17). This reads the script, drops comment lines, and requires every tools/ path it names to exist.
// It does not run the script and does not judge the arguments a step passes.
const fs = require('fs'), path = require('path');
const root = process.cwd();
const file = 'tools/postmerge-check.sh';
let fail = 0, ok = 0, refs = 0;
function check(name, cond, detail) { if (cond) { ok++; console.log('ok   ' + name); } else { fail++; console.log('FAIL ' + name + (detail ? ' :: ' + detail : '')); } }
const lines = fs.readFileSync(path.join(root, file), 'utf8').split('\n');
const seen = new Map();
lines.forEach((line, i) => {
  if (/^\s*#/.test(line)) return;                        // a name in a comment is not a call
  const code = line.replace(/\s+#.*$/, '');
  for (const m of code.matchAll(/(?:^|[\s"'=(])((?:tools|tests)\/[A-Za-z0-9_./-]+\.(?:js|py|sh|mjs))/g)) {
    if (!seen.has(m[1])) seen.set(m[1], i + 1);
  }
});
for (const [p, line] of seen) { refs++; check('names a file that exists: ' + p, fs.existsSync(path.join(root, p)), file + ':' + line + ' is not in the tree'); }
check('the script names at least 5 scripts (a match that found nothing must not read as green)', refs >= 5, 'found ' + refs);
console.log((fail ? 'FAILED ' : 'PASSED ') + ok + ' ok, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
