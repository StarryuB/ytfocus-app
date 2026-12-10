// Pins the CURRENT list of EN spelling/capitalization/punctuation/terminology findings (docs/vi-proposals.md section AM). Nothing here changes a string.
// Red when a finding appears that is not pinned (new string, new slip) or when a pinned one disappears (a fix landed: update the pin and AM).
const fs = require('fs'), path = require('path');
const x = fs.readFileSync(path.join(__dirname, '..', 'app/src/main/res/values/strings.xml'), 'utf8');
const un = s => s.replace(/&apos;|\\'/g, "'").replace(/\\"/g, '"').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/&lt;/g, '<').replace(/&gt;/g, '>');
const all = {}, S = {}, P = {};
for (const m of x.matchAll(/<string name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) all[m[1]] = S[m[1]] = un(m[2]);
for (const m of x.matchAll(/<plurals name="([^"]+)">([\s\S]*?)<\/plurals>/g)) { P[m[1]] = 1; for (const i of m[2].matchAll(/<item quantity="(\w+)">([\s\S]*?)<\/item>/g)) all[m[1] + '#' + i[1]] = un(i[2]); }
const F = [], add = (r, k) => F.push(r + ' ' + k);
const PROPER = new Set('YTFocus YouTube Chrome Cromite Android VPN DNS Shorts Mixes Explore Trending More Subscriptions Subscribe Home Beta Dev Canary Samsung Wi-Fi ECH CA Downloads Unrestricted Stop Privacy Automatic Install Certificate Settings Security Encryption Private Use Tiếng Việt English IPv IPv4 IPv6 Data Saver OK Always-on'.split(' '));
const SKIP = new Set(['app_name', 'language_en', 'language_vi', 'keywords_hint']);
const vals = {};
for (const k in all) {
  const t = all[k].replace(/\\n/g, '\n'), line1 = t;
  if (SKIP.has(k)) continue;
  if (/"/.test(t)) add('STRAIGHT_QUOTE', k);
  if (/[“”‘’]/.test(t)) add('CURLY_QUOTE', k);
  if (/&/.test(t)) add('AMPERSAND', k);
  if (/Encryption and/.test(t)) add('AND_WORD_IN_PATH', k);
  if (/^(attn_|vpn_denied$|vpn_failed$|t_ignored_reason$|topic_on_disabled$|status_json_skipped#)/.test(k) && !/[.?!]$/.test(t)) add('NO_FINAL_STOP', k);
  if (/\bTurn (on|off)\b/.test(t)) add('TURN_VERB_THEN_ON_OFF', k);
  if (/\bTurn \w+ (on|off)\b/.test(t)) add('TURN_OBJECT_THEN_ON_OFF', k);
  if (/\b[Dd]isable\b/.test(t)) add('DISABLE_WORD', k);
  if (/\b(phone|device)\b/.test(t)) add('PHONE_OR_DEVICE', k);
  if (t.length < 30 && /\bonly\b/i.test(t) && /^(Only|Show only|Show-only)/.test(t)) add('ONLY_WORD_ORDER', k);
  if (/\bInstall (a |the )?certificate\b/.test(t)) add('INSTALL_CERT_FORM:' + (t.match(/Install (a |the )?certificate/)[0]), k);
  if (/\bstable\b/.test(t)) add('LOWERCASE_STABLE_IN_BROWSER_LIST', k);
  // sentence case: capitalised word after the first, outside the proper-name list and outside quotes
  const bare = t.replace(/"[^"]*"/g, '').replace(/\n/g, ' ');
  const words = bare.split(/\s+/).slice(1).map(w => w.replace(/[^A-Za-z-]/g, '')).filter(w => /^[A-Z]/.test(w) && !PROPER.has(w));
  if (words.length && !/[.!?:]\s/.test(bare) && !/\n/.test(t)) add('CAPITAL_MID_LABEL', k + ' (' + words.join(' ') + ')');
  (vals[t] = vals[t] || []).push(k);
}
for (const v in vals) if (vals[v].length > 1 && v.length > 3) add('DUPLICATE_VALUE', vals[v].sort().join('+'));
F.sort();
const PIN = fs.readFileSync(path.join(__dirname, 'en-spelling-tone.pin'), 'utf8').split('\n').filter(Boolean).sort();
const a = new Set(F), b = new Set(PIN);
const extra = F.filter(f => !b.has(f)), gone = PIN.filter(f => !a.has(f));
console.log('string tags ' + Object.keys(S).length + ', plurals ' + Object.keys(P).length + ', findings ' + F.length + ', pinned ' + PIN.length);
if (process.argv[2] === '--print') { console.log(F.join('\n')); process.exit(0); }
extra.forEach(f => console.log('NEW (not pinned): ' + f)); gone.forEach(f => console.log('GONE (pinned, no longer found): ' + f));
if (extra.length || gone.length) { console.log('FAIL'); process.exit(1); }
console.log('all findings match the pin');
