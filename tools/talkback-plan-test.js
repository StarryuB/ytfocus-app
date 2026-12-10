'use strict';
/* TalkBack plan integrity: every quoted sentence in docs/TALKBACK_TEST_PLAN.md is a real
   string the app ships (English or Vietnamese, strings and plurals), the six screens and
   the gestures section are there, and the plan states it has not been run on a phone.
   Text check only; no device, no TalkBack. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const doc = fs.readFileSync(path.join(ROOT, 'docs/TALKBACK_TEST_PLAN.md'), 'utf8');
const unesc = s => s.replace(/\\'/g, "'").replace(/&quot;/g, '"').replace(/&apos;/g, "'").replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&amp;/g, '&');
const load = p => { const t = fs.readFileSync(path.join(ROOT, p), 'utf8'), out = new Set();
  for (const m of t.matchAll(/<string\s+name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g)) out.add(unesc(m[2]));
  for (const m of t.matchAll(/<item\s+quantity="(\w+)">([\s\S]*?)<\/item>/g)) out.add(unesc(m[2]));
  return out; };
const en = load('app/src/main/res/values/strings.xml'), vi = load('app/src/main/res/values-vi/strings.xml');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); console.log('ok ' + name); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const quotes = [...doc.matchAll(/"([^"\n]+)"/g)].map(m => m[1]).filter(s => /[\p{L}]/u.test(s));
T('the plan quotes at least 60 app strings (found ' + quotes.length + ')', () => assert.ok(quotes.length >= 60));
T('every quote is a real shipped string, EN or VI', () => {
  const bad = quotes.filter(s => !en.has(s) && !vi.has(s));
  assert.deepStrictEqual(bad, [], 'not in strings.xml: ' + bad.slice(0, 5).join(' | '));
});
T('all six screens plus the gestures section exist', () => {
  for (const h of ['## Setup', '## Home', '## Status', '## Topics', '## Settings', '## Certificate', '## Gestures'])
    assert.ok(doc.includes(h), 'missing section ' + h);
});
T('the plan says it has not been run on a phone or with TalkBack', () => {
  assert.ok(/has not been run on a phone or with TalkBack/.test(doc), 'disclaimer missing');
});
T('each screen section names a focus order and a gesture to try', () => {
  const sections = doc.split(/^## /m).slice(1);
  for (const s of sections) {
    if (/^(Gestures|What this plan)/.test(s)) continue;
    assert.ok(/Focus order/.test(s), s.slice(0, 20) + ': no focus order');
    assert.ok(/\nTry:/.test(s), s.slice(0, 20) + ': nothing to try');
  }
});
T('checks can fail', () => {
  assert.ok(!en.has('This string does not exist anywhere') && !vi.has('This string does not exist anywhere'), 'bogus quote must not resolve');
});
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks, ' + quotes.length + ' quotes verified)');
