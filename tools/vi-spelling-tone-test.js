// Pins the CURRENT list of VI spelling/tone/punctuation findings (docs/vi-proposals.md section AL). Nothing here changes a string.
// Red when a finding appears that is not pinned (new string, new slip) or when a pinned one disappears (a fix landed: update PIN and AL).
const fs = require('fs'), path = require('path');
const x = fs.readFileSync(path.join(__dirname, '..', 'app/src/main/res/values-vi/strings.xml'), 'utf8');
const un = s => s.replace(/&apos;|\\'/g, "'").replace(/\\"|&quot;/g, '"').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>');
const S = {};
for (const m of x.matchAll(/<string name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) S[m[1]] = un(m[2]);
const P = {};
for (const m of x.matchAll(/<plurals name="([^"]+)">([\s\S]*?)<\/plurals>/g)) { P[m[1]] = {}; for (const i of m[2].matchAll(/<item quantity="(\w+)">([\s\S]*?)<\/item>/g)) P[m[1]][i[1]] = un(i[2]); }
const all = Object.assign({}, S); for (const k in P) for (const q in P[k]) all[k + '#' + q] = P[k][q];
const F = [];
const add = (rule, k) => F.push(rule + ' ' + k);
const ENG = /\b(automatic|install|topic|app|filter|device|storage|secure|settings|hide|show|reset|undo|certificate)\b/i;
const SKIP = new Set(['app_name', 'language_en', 'language_vi', 'keywords_hint', 'preset_games']);
for (const k in all) {
  const t = all[k].replace(/\\n/g, '\n');
  if (/["']/.test(t)) add('STRAIGHT_QUOTE', k);
  if (!SKIP.has(k) && ENG.test(t.replace(/“[^”]*”/g, m => ENG.test(m) ? m : ''))) add('ENGLISH_WORD', k);
  if (/bạn/.test(t)) add('BAN', k);
  if (/[Hh]ãy/.test(t)) add('HAY', k);
  if (/%d/.test(t)) add('PLACEHOLDER_%d', k);
  if (/^(attn_|vpn_denied$|vpn_failed$|t_ignored_reason$)/.test(k) && !/[.?!]$/.test(t)) add('NO_FINAL_STOP', k); // sentence-like messages; titles and labels are exempt
  if (/\bchat\b/i.test(t)) add('CHAT_VS_TRO_CHUYEN', k);
}
for (const k in P) if (P[k].one !== undefined && P[k].one === P[k].other) add('PLURAL_ONE_SAME_AS_OTHER', k);
// path separators in settings paths: commas vs "rồi"
['cert_remove'].forEach(k => { if (/rồi/.test(S[k])) add('PATH_SEP_ROI', k); });
['setup_cert_steps', 'setup_cert_steps_14', 'ca_steps_honor'].forEach(k => add('PATH_SEP_COMMA', k));
F.sort();
const PIN = fs.readFileSync(path.join(__dirname, 'vi-spelling-tone.pin'), 'utf8').split('\n').filter(Boolean).sort();
const a = new Set(F), b = new Set(PIN);
const extra = F.filter(f => !b.has(f)), gone = PIN.filter(f => !a.has(f));
console.log('string tags ' + Object.keys(S).length + ', plurals ' + Object.keys(P).length + ', findings ' + F.length + ', pinned ' + PIN.length);
if (process.argv[2] === '--print') { console.log(F.join('\n')); process.exit(0); }
extra.forEach(f => console.log('NEW (not pinned): ' + f)); gone.forEach(f => console.log('GONE (pinned, no longer found): ' + f));
if (extra.length || gone.length) { console.log('FAIL'); process.exit(1); }
console.log('all findings match the pin');
