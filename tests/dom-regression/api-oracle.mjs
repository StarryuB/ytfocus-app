// youtubei JSON responses (unauthenticated captures): Http1 runs JsonFilter.processCounted (the tree walk ONLY) on every /youtubei/ JSON that contains "Renderer".
// This lists per response: gate, VIDEO_KEYS cards, uncovered videoId owners, and the subtrees stripAutoplay/stripEndScreen would remove but the proxy path never calls.
import { readFileSync, readdirSync } from 'node:fs';
const DIR = process.argv[2]; const R = new URL('../../', import.meta.url).pathname;
const kt = readFileSync(R + 'app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt', 'utf8'); const vk = kt.slice(kt.indexOf('val VIDEO_KEYS = setOf('), kt.indexOf(')', kt.indexOf('val VIDEO_KEYS = setOf(') + 20)); const VK = new Set([...vk.matchAll(/"(\w+)"/g)].map(m => m[1]));
const tx = x => { if (!x) return ''; if (typeof x === 'string') return x; if (x.simpleText) return x.simpleText; if (x.runs) return x.runs.map(r => r.text || '').join(''); if (typeof x.content === 'string') return x.content; return ''; };
const norm = s => s.normalize('NFKD').toLowerCase().replace(/\s+/g, ' ').trim();
const cardTitle = c => tx(c.title) || tx(c.headline) || tx(c.videoTitle) || tx(c.metadata?.lockupMetadataViewModel?.title);
for (const fn of readdirSync(DIR).filter(f => /^api-.*\.json$/.test(f)).sort()) {
  const txt = readFileSync(DIR + '/' + fn, 'utf8'); let d; try { d = JSON.parse(txt); } catch { console.log(fn, 'not JSON'); continue; }
  const cards = {}, unc = {}, titles = new Map(); let ov = 0, es = 0, ca = 0, pf = 0;
  const walk = (n, keys, inCard) => {
    if (Array.isArray(n)) return n.forEach(x => walk(x, keys, inCard));
    if (!n || typeof n !== 'object') return;
    if (typeof n.videoId === 'string' && !inCard) { const k = keys[keys.length - 1] || '(root)'; unc[k] = (unc[k] || 0) + 1; }
    for (const [k, v] of Object.entries(n)) {
      const isCard = VK.has(k) && v && typeof v === 'object'; if (isCard && !inCard) { cards[k] = (cards[k] || 0) + 1; const t = norm(cardTitle(v)); if (t.length >= 8) titles.set(t, k); }
      if (k === 'playerOverlayAutoplayRenderer') ov++; if (k === 'endScreen') es++; if (k === 'autoplay' && /WatchNextResults/.test(keys[keys.length - 1] || '')) ca++; if (k === 'webPrefetchData') pf++;
      walk(v, keys.concat(k), inCard || isCard);
    }
  };
  walk(d, [], false);
  const leaks = {}; const w2 = (n, keys, inCard) => { if (Array.isArray(n)) return n.forEach(x => w2(x, keys, inCard)); if (n && typeof n === 'object') { for (const [k, v] of Object.entries(n)) w2(v, keys.concat(k), inCard || VK.has(k)); return; } if (typeof n !== 'string' || inCard || n.length < 8) return; const s = norm(n); for (const [t] of titles) if (s.includes(t)) { const g = keys.filter(k => !/^\d+$/.test(k)).slice(-3).join('.'); leaks[g] = (leaks[g] || 0) + 1; break; } };
  w2(d, [], false);
  console.log(fn.replace('.json', ''), 'bytes', txt.length, 'gate(Renderer)', txt.includes('Renderer'), '| cards', JSON.stringify(cards), '| uncovered videoId owners', JSON.stringify(unc).slice(0, 200), '| overlayAutoplay', ov, 'endScreen', es, 'contents.autoplay', ca, 'prefetch', pf, '| title leaks outside cards', JSON.stringify(leaks));
}
