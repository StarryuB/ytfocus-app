// Inline payload size and script parse time for compiled topic lists, plus the cross-topic duplicate case. node tests/dom-regression/compile-payload-measure.mjs
// Payload = <style>css</style><script>injection.js with __YTF_CONFIG__ replaced</script>, spliced into EVERY html response of youtube.com (PageInjector.build is cached per FilterConfig.version, splice is per response).
import fs from 'node:fs'; import path from 'node:path'; import vm from 'node:vm'; import zlib from 'node:zlib'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const js = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const MAXC = 262144, MAXN = 20000;
const cap = l => { let u = 0, n = 0; for (const s of l.slice(0, MAXN)) { u += s.length + 3; if (u > MAXC) break; n++; } return l.slice(0, n); };
const rnd = (() => { let s = 7; return () => (s = (s * 1103515245 + 12345) & 0x7fffffff) / 0x7fffffff; })();
const w = n => { let o = ''; while (o.length < n) o += String.fromCharCode(97 + Math.floor(rnd() * 26)); return o; };
const mk = (n, len) => Array.from({ length: n }, () => w(len));
const cfgOf = (kw, sk, hc, sc) => JSON.stringify({ keywords: kw, showKeywords: sk, hideChannels: hc, showChannels: sc, showOnChannels: false });
const rows = [];
const run = (name, kw, sk, hc, sc) => {
  const c = cfgOf(cap(kw), cap(sk), cap(hc), cap(sc)); const body = js.replace('__YTF_CONFIG__', c).replace('__YTF_SELECTORS__', '{}');
  const times = []; for (let i = 0; i < 15; i++) { const t = process.hrtime.bigint(); new vm.Script('(function(){' + body + '\n})', { filename: 'x' + i }); times.push(Number(process.hrtime.bigint() - t) / 1e6); }
  times.sort((a, b) => a - b);
  rows.push(`| ${name} | ${(c.length / 1024).toFixed(0)} KiB | ${(Buffer.byteLength(body) / 1024).toFixed(0)} KiB | ${(zlib.gzipSync(body).length / 1024).toFixed(0)} KiB | ${times[7].toFixed(2)} ms |`);
};
run('no topics', [], [], [], []);
run('typical: 3000 hide lines x 12 chars', mk(3000, 12), [], [], []);
run('20000 hide lines x 8 chars (line cap)', mk(20000, 8), [], [], []);
run('hide list at the char cap (1291 x 200)', mk(1291, 200), [], [], []);
run('ALL FOUR lists at the char cap (worst case)', mk(1291, 200), mk(1291, 200), mk(1291, 200), mk(1291, 200));
console.log('| scenario | config JSON | whole inline payload (JS) | gzip of it | script compile p50 (node, 15 runs) |\n|---|---|---|---|---|'); console.log(rows.join('\n'));
console.log('css is extra, bundled filters.css size unknown here; a phone is slower than this host: read ratios.');
// cross-topic duplicates: compile has no distinct, so a repeated line counts again against the 20000-line / 256 KiB cap
const same = Array.from({ length: 2000 }, (_, i) => 'kw' + String(i).padStart(4, '0'));
const topics = Array.from({ length: 11 }, () => same).concat([['zzunique']]); // 11 topics with the same 2000 lines + a 12th with one new keyword
const flat = topics.flat(); const kept = cap(flat); const uniq = cap([...new Set(flat)]);
console.log(`duplicates: ${flat.length} lines compiled, kept ${kept.length} (cap ${MAXN}); "zzunique" kept: ${kept.includes('zzunique')}  | with distinct: ${[...new Set(flat)].length} lines, "zzunique" kept: ${uniq.includes('zzunique')}`);
