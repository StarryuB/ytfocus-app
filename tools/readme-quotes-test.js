#!/usr/bin/env node
// README vs code: every quoted UI string in docs/GUIDE.md must be a real string (values/strings.xml, with %d as N),
// or text that really exists in app code or the docs it points to, or an entry of ALLOW below (system Settings labels, keyword examples).
// Also: the "Hide page elements" bullet must list the 5 groups and the toggles in the order HomeScreen.kt shows them, with the strings.xml names.
// Prints "ran N cases" and FAIL lines (tools/run-parity.sh rules). Run from the repo root.
const fs = require('fs'), path = require('path');
const R = f => fs.readFileSync(f, 'utf8');
let ran = 0, fails = 0;
const ok = (c, name, detail) => { ran++; if (!c) { fails++; console.log('FAIL ' + name + (detail ? ' ' + detail : '')); } };
function walk(d, out) { for (const n of fs.readdirSync(d)) { const p = path.join(d, n); if (fs.statSync(p).isDirectory()) walk(p, out); else out.push(p); } return out; }
const norm = s => s.replace(/[\u201c\u201d]/g, '"').replace(/%\d?\$?[ds]/g, 'N');
const code = walk('app/src/main/java', []).concat(walk('app/src/main/assets', []).filter(f => /\.(js|css|json|txt|html)$/.test(f))).map(f => R(f)).join('\n');
const docs = R('docs/device-checks.md');
function strings(file) {
  const out = {}, s = R(file);
  for (const m of s.matchAll(/<string name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g)) out[m[1]] = m[2];
  const un = x => x.replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&amp;/g, '&').replace(/\\'/g, "'").replace(/\\"/g, '"').replace(/\\n/g, '\n');
  const items = [...s.matchAll(/<item[^>]*>([\s\S]*?)<\/item>/g)].map(m => m[1]);
  return { by: Object.fromEntries(Object.entries(out).map(([k, v]) => [k, un(v)])), all: Object.values(out).concat(items).map(un).map(norm) };
}
// Quotes that are not YTFocus strings. Each must still appear in a README (a stale entry fails).
const ALLOW = {
  'Android system Settings label': ['Unrestricted data usage', 'Unrestricted mobile data usage', 'Allowed to use data while Data saver is on', 'Allow app while Data saver on',
    'Sử dụng dữ liệu không hạn chế', 'Sử dụng dữ liệu di động không bị hạn chế', 'Chặn các đường kết nối không qua VPN', 'allow-user-certificates', 'user certificate'],
  'Cromite/Chrome Settings label (Use secure DNS, automatic mode), read on a device 2026-12-08': ['Use your current service provider', 'Sử dụng nhà cung cấp dịch vụ hiện tại của bạn'],
  'argument of a shell command in the build section': ['platforms;android-36'],
  'keyword or search example in the keyword table': ['game', 'gamer', 'nba', 'lam', 'Blender', 'geometry nodes', 'blueprint', 'TED', 'TED-Ed', 'TED Talks', 'TEDx', 'starts with', 'bắt đầu bằng'],
  'heading of docs/device-checks.md': ['Boot and update'],
};
const allowed = new Set([].concat(...Object.values(ALLOW)));
// The Vietnamese guide was removed with the other Vietnamese documents, so its allow-list entries go with it:
// a VI-only entry can never appear in the English guide again.
const VI_TEXT = /[\u00C0-\u024F\u1E00-\u1EFF]/;
for (const t of [...allowed]) if (VI_TEXT.test(t)) allowed.delete(t);
const used = new Set();
for (const [readme, res] of [['docs/GUIDE.md', 'app/src/main/res/values/strings.xml']]) {
  const S = strings(res), blob = S.all.join('\n'), exact = new Set(S.all);
  R(readme).split('\n').forEach((line, i) => {
    const q = norm(line).split('"');
    for (let k = 1; k < q.length - 1; k += 2) {                 // odd segments are inside quotes (pairs are checked below)
      const t = q[k];
      if (!t.trim() || t.length < 2) continue;
      if (allowed.has(t)) { used.add(t); continue; }
      /* "N response(s)" in a README is the shorthand for an Android plural: it is real when the plural ("other") form, with (s) written as s, is an app string */
      const plural = t.includes('(s)') ? t.replace(/\(s\)/g, 's') : null;
      const real = exact.has(t) || blob.includes(t) || (t.length >= 4 && code.includes(t)) || docs.includes(t) || (plural !== null && (exact.has(plural) || blob.includes(plural)));
      ok(real, readme + ':' + (i + 1) + ' quoted string is not in the app', JSON.stringify(t));
    }
    ok((norm(line).split('"').length - 1) % 2 === 0, readme + ':' + (i + 1) + ' odd number of double quotes (a pair is unclosed)');
  });
}
for (const t of allowed) ok(used.has(t) || R('docs/GUIDE.md').includes(t), 'ALLOW entry no longer in a README (remove it)', JSON.stringify(t));
// Toggle bullet: groups and order from HomeScreen.kt
const home = R('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const groups = [...home.matchAll(/R\.string\.(blocks_group_\w+) to listOf\(([^)]*)\)/g)].map(m => [m[1], [...m[2].matchAll(/"(\w+)"/g)].map(x => x[1])]);
ok(groups.length === 5, 'HomeScreen.kt has 5 toggle groups', String(groups.length));
const total = groups.reduce((a, g) => a + g[1].length, 0);
for (const [readme, res, marker] of [['docs/GUIDE.md', 'values', '- **Hide page elements**']]) {
  const S = strings('app/src/main/res/' + res + '/strings.xml').by, line = R(readme).split('\n').find(l => l.startsWith(marker));
  ok(!!line, readme + ' has the toggle bullet'); if (!line) continue;
  /* the bullet counts the app's toggles (Config.TOGGLE_FIELDS); the group listing below covers the 29 on Home, the
     channel whitelist has its own switch on its own page and its own bullet */
  const cfgN = [...R('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt').match(/val TOGGLE_FIELDS = listOf\(([\s\S]*?)\n        \)/)[1].matchAll(/"(\w+)"/g)].length;
  ok(line.includes(cfgN + ' toggles'), readme + ' toggle count is ' + cfgN);
  let rest = line.replace(/\u201c|\u201d/g, '"'), pos = 0;
  for (const [cap, keys] of groups) {
    const c = S[cap], at = rest.indexOf(c + ':', pos);
    ok(at >= 0 && at >= pos, readme + ' group "' + c + '" is listed, in code order'); if (at < 0) continue;
    pos = at + c.length + 1;
    for (const key of keys) {
      const label = (S['t_' + key] || '').replace(/\u201c|\u201d/g, '"'), at2 = rest.indexOf(label, pos);
      ok(label && at2 >= 0, readme + ' toggle ' + key + ' ("' + label + '") is listed in order after the previous one'); if (at2 >= 0) pos = at2 + label.length;
    }
  }
}
// Pin: README "Secure DNS in the browser" names the real automatic-mode label, not "Automatic"/"Tự động" (those are Android Private DNS words).
{
  const en = R('docs/GUIDE.md').split('\n').find(l => l.startsWith('**Secure DNS in the browser.**')) || '';
  ok(en.includes('choose "Use your current service provider"'), 'README.md secure-DNS line names the real label');
  ok(!/choose Automatic/.test(en), 'secure-DNS line no longer says Automatic');
}

console.log('ran ' + ran + ' cases');
process.exit(fails ? 1 : 0);
