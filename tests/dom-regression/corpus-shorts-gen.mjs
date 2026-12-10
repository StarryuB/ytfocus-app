// lane json-shorts-audit: Shorts forms in the real corpus and what a hideShorts-only pass leaves. Plain JS.
// MODEL below is transcribed from reading JsonFilter (SHORTS_KEYS, hasShortsLeaf depth 8, section keys, richItemRenderer content): it predicts the Kotlin result, it is not Kotlin.
// Output: tests/fixtures/json-shorts-vectors.json.gz, read by JsonShortsAuditTest.kt (NOT COMPILED, NOT RUN). Run: node corpus-shorts-gen.mjs
import { readFileSync, writeFileSync } from 'node:fs'; import zlib from 'node:zlib';
const R = new URL('../../', import.meta.url).pathname; const CD = R + 'tests/fixtures/json-corpus/';
const FILES = ['api-mob-next', 'api-mob-next-cont0', 'api-mob-search', 'api-mob-browse-channel', 'api-desk-next', 'api-desk-next-cont1', 'api-desk-search', 'real-ch-MKBHD', 'real-ch-3Blue1Brown', 'real-ch-3Blue1Brown-c1', 'real-chv-MKBHD', 'real-mob-mkbhd-videos', 'real-desk-mkbhd-videos'];
const SK = new Set(['reelItemRenderer', 'shortsLockupViewModel', 'reelShelfRenderer']); const SECT = new Set(['richSectionRenderer', 'richShelfRenderer', 'gridShelfViewModel', 'shelfRenderer']);
const leaf = (n, d = 0) => { if (n == null || d > 8) return false; if (Array.isArray(n)) return n.some(x => leaf(x, d + 1)); if (typeof n !== 'object') return false;
  for (const [k, v] of Object.entries(n)) { if (SK.has(k)) return true; if (k === 'iconType' && typeof v === 'string' && v.includes('SHORTS')) return true; if (v && typeof v === 'object' && leaf(v, d + 1)) return true; } return false; };
const rm = el => { if (!el || typeof el !== 'object' || Array.isArray(el)) return false;
  for (const k of Object.keys(el)) { if (SECT.has(k) && leaf(el[k])) return true; if (k === 'richItemRenderer') { const c = el[k]?.content; if (c && typeof c === 'object' && [...SK].some(x => x in c)) return true; } if (SK.has(k)) return true; } return false; };
function apply(n) { if (Array.isArray(n)) { for (let i = n.length - 1; i >= 0; i--) if (rm(n[i])) n.splice(i, 1); n.forEach(apply); } else if (n && typeof n === 'object') Object.values(n).forEach(apply); }
const count = (n, f, c = { v: 0 }) => { if (Array.isArray(n)) n.forEach(x => count(x, f, c)); else if (n && typeof n === 'object') { for (const [k, v] of Object.entries(n)) { if (f(k, v, n)) c.v++; count(v, f, c); } } return c.v; };
const urls = n => count(n, (k, v) => k === 'url' && typeof v === 'string' && v.startsWith('/shorts/'));
const out = { files: [] };
// Expected by the audit (independent of JsonFilter): a hideShorts-only pass leaves NO url "/shorts/..." in a card. The MODEL predicts what the current JsonFilter leaves (predictedLeft).
for (const f of FILES) {
  const t = zlib.gunzipSync(readFileSync(CD + f + '.json.gz')).toString(); const doc = JSON.parse(t);
  const forms = {
    shortsLockupViewModel: count(doc, k => k === 'shortsLockupViewModel'), reelItemRenderer: count(doc, k => k === 'reelItemRenderer'), reelShelfRenderer: count(doc, k => k === 'reelShelfRenderer'),
    richShelfShorts: count(doc, (k, v) => k === 'richShelfRenderer' && leaf(v)), gridShelfShorts: count(doc, (k, v) => k === 'gridShelfViewModel' && leaf(v)),
    videoWithContextTotal: count(doc, k => k === 'videoWithContextRenderer'), videoWithContextShorts: count(doc, (k, v) => k === 'videoWithContextRenderer' && /"style":"SHORTS"/.test(JSON.stringify(v))),
    videoRendererShorts: count(doc, (k, v) => (k === 'videoRenderer' || k === 'compactVideoRenderer' || k === 'gridVideoRenderer') && /"\/shorts\/|"style":"SHORTS"/.test(JSON.stringify(v))),
    lockupViewModelShorts: count(doc, (k, v) => k === 'lockupViewModel' && /"\/shorts\/|"style":"SHORTS"/.test(JSON.stringify(v))),
  };
  const before = urls(doc); apply(doc); const left = urls(doc); const vwcAfterModel = count(doc, k => k === 'videoWithContextRenderer');
  out.files.push({ file: f, shortsUrlsBefore: before, predictedLeft: left, forms, videoWithContextKept: forms.videoWithContextTotal - forms.videoWithContextShorts });
}
writeFileSync(R + 'tests/fixtures/json-shorts-vectors.json.gz', zlib.gzipSync(Buffer.from(JSON.stringify(out)), { level: 9 }));
for (const r of out.files) console.log(r.file.padEnd(26), 'urls', r.shortsUrlsBefore, '-> left', r.predictedLeft, JSON.stringify(Object.fromEntries(Object.entries(r.forms).filter(([, v]) => v))));
