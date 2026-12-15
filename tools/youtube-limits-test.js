// Pins the YouTube-feature lines in docs/KNOWN_LIMITS.md:
// (1) youtube-nocookie.com embeds are not filtered (Name Constraints reason), (2) cast device
// discovery can fail while the filter runs (TV code still works), (3) live chat popout / Studio /
// Community posts unverified, (4) back-forward cache restore unchecked.
// The Vietnamese twin was removed with the other Vietnamese documents; the EN/VI parity half is gone.
// Includes a mutation self-test: the checker must fail on doctored copies.
const fs = require('fs'), path = require('path');
const R = path.join(__dirname, '..');
const rd = p => fs.readFileSync(path.join(R, p), 'utf8');

const EN_HEAD = '## YouTube feature paths';
const EN_LINES = [
  'Embeds on youtube-nocookie.com are not filtered',
  'finding a device on the local network can fail',
  'Live chat popout, YouTube Studio and Community posts are not verified',
  'Returning to a page from the back-forward cache is not checked',
];
const README_EN = 'linking with a TV code still works';

function check(en, readmeEn) {
  const bad = [];
  for (const m of EN_LINES) {
    const n = en.split(m).length - 1;
    if (n !== 1) bad.push('KNOWN_LIMITS.md holds "' + m.slice(0, 40) + '..." x' + n + ' (want 1)');
  }
  // the feature-paths section (heading to the next ## heading) carries one bullet per line above
  const tail = (doc, head) => { const i = doc.indexOf(head); if (i < 0) return null; const rest = doc.slice(i + head.length); const j = rest.indexOf('\n## '); return (j < 0 ? rest : rest.slice(0, j)).split('\n').filter(l => l.startsWith('- ')).length; };
  const te = tail(en, EN_HEAD);
  if (te === null) bad.push('feature-paths heading missing (EN=' + te + ')');
  else if (te !== EN_LINES.length) bad.push('feature-path bullet count is ' + te + ', want ' + EN_LINES.length);
  if (!readmeEn.includes(README_EN)) bad.push('README.md lost the cast/TV-code row');
  return bad;
}

let fail = 0;
const ck = (n, ok) => { if (!ok) { fail++; console.log('FAIL', n); } else console.log('ok', n); };

const bad = check(rd('docs/KNOWN_LIMITS.md'), rd('docs/GUIDE.md'));
bad.forEach(b => console.log('FAIL', b));
ck('all four feature lines present once, tail count matches, README row present', bad.length === 0);

// mutation self-test: the checker must catch a missing line, a tail drift and a missing README row
const en0 = rd('docs/KNOWN_LIMITS.md'), re0 = rd('docs/GUIDE.md');
ck('mutation: dropped EN nocookie line is caught', check(en0.replace(EN_LINES[0], 'x'), re0).length > 0);
ck('mutation: an extra tail line is caught', check(en0.replace(/(## YouTube feature paths[^\n]*\n)/, '$1- extra\n'), re0).length > 0);
ck('mutation: dropped README cast row is caught', check(en0, re0.replace(README_EN, 'x')).length > 0);

console.log(fail ? fail + ' FAILED' : 'ALL GREEN');
process.exit(fail ? 1 : 0);
