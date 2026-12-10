// Which field gives a card its channel in the REAL JSON captures (tests/fixtures/json-corpus), mirror of JsonFilter.channelTextOf, and how many cards have NO channel text
// (so channel Hide/Show cannot judge them). Also: is the @handle / UC id in the card JSON, and do the matchers see it? node tests/dom-regression/channel-field-census.mjs
import fs from 'node:fs'; import zlib from 'node:zlib'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const kt = fs.readFileSync(path.join(root, 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt'), 'utf8');
const setOf = n => { const m = kt.match(new RegExp('val ' + n + '(?::[^=]*)? = setOf\\(([\\s\\S]*?)\\)\\n')); return m ? [...m[1].matchAll(/"([^"]+)"/g)].map(x => x[1]) : []; };
const VIDEO = setOf('VIDEO_KEYS'), SHORTS = setOf('SHORTS_KEYS'), CH = setOf('CHANNEL_KEYS');
const PL = ['playlistRenderer', 'compactPlaylistRenderer', 'radioRenderer', 'compactRadioRenderer', 'gridPlaylistRenderer'];
const KINDS = new Set(VIDEO.concat(SHORTS, PL));
const collect = (n, out, d = 0) => { if (d > 12 || n == null) return; if (Array.isArray(n)) { for (const x of n) collect(x, out, d + 1); return; } if (typeof n !== 'object') return;
  if (typeof n.simpleText === 'string' && n.simpleText) out.push(n.simpleText); if (Array.isArray(n.runs) && n.runs.length) out.push(n.runs.map(r => r && r.text || '').join('')); if (typeof n.content === 'string' && n.content) out.push(n.content);
  for (const k of Object.keys(n)) { if (k === 'runs' || k === 'simpleText' || k === 'content') continue; const v = n[k]; if (v && typeof v === 'object') collect(v, out, d + 1); } };
const lockupCh = r => { if (r.contentType !== 'LOCKUP_CONTENT_TYPE_VIDEO') return null; try { const t = r.metadata.lockupMetadataViewModel.metadata.contentMetadataViewModel.metadataRows[0].metadataParts[0].text.content; return t || null; } catch { return null; } };
const stats = {}; const has = (o, re) => re.test(JSON.stringify(o));
const walk = (n, file) => { if (n == null || typeof n !== 'object') return; if (Array.isArray(n)) { for (const x of n) walk(x, file); return; }
  for (const k of Object.keys(n)) { const v = n[k];
    if (KINDS.has(k) && v && typeof v === 'object' && !Array.isArray(v)) { const out = []; const via = []; for (const ck of Object.keys(v)) if (CH.includes(ck)) { const b = []; collect(v[ck], b); if (b.join('').trim()) via.push(ck); out.push(...b); } const lc = lockupCh(v); if (lc) { out.push(lc); via.push('lockup.row0'); }
      const s = (stats[k] ||= { n: 0, withCh: 0, via: {}, noCh: 0, handleInJson: 0, ucInJson: 0, handleInChText: 0 }); s.n++; const ch = out.join(' ').trim();
      if (ch) { s.withCh++; const key = via.join('+') || '?'; s.via[key] = (s.via[key] || 0) + 1; if (/@[\w.-]+/.test(ch)) s.handleInChText++; } else s.noCh++;
      if (has(v, /"canonicalBaseUrl":"\/@/)) s.handleInJson++; if (has(v, /"browseId":"UC/)) s.ucInJson++; }
    walk(v, file); } };
const dir = path.join(root, 'tests/fixtures/json-corpus'); let files = 0;
for (const f of fs.readdirSync(dir).filter(f => f.endsWith('.json.gz'))) { try { walk(JSON.parse(zlib.gunzipSync(fs.readFileSync(path.join(dir, f))).toString('utf8')), f); files++; } catch (e) { console.log('skip', f, String(e).slice(0, 60)); } }
console.log(`CHANNEL_KEYS=${CH.join(',')}  files=${files}\n| card kind | cards | with channel text | NO channel text | channel field(s) used | @handle in channel text | @handle path in card JSON | UC browseId in card JSON |\n|---|---|---|---|---|---|---|---|`);
for (const [k, s] of Object.entries(stats).sort((a, b) => b[1].n - a[1].n)) console.log(`| ${k} | ${s.n} | ${s.withCh} | ${s.noCh} | ${Object.entries(s.via).map(([a, b]) => a + ' x' + b).join(', ') || '-'} | ${s.handleInChText} | ${s.handleInJson} | ${s.ucInJson} |`);
