// Desktop e2e: the 3 real desktop watch captures (tools/fixtures/watch-*-desktop.html.gz) through replica splice -> jsdom with scripts on and every hide* option on.
// Measures: where the payload lands, what was parsed when it ran, which manifest selectors match, and whether every matching hide selector ends display:none.
// NOTE: the captures are serialized DOM (0 <script>, 0 stylesheet links), not wire HTML. Run: JSDOM_PATH=/path/to/jsdom node desktop-e2e.mjs [--md]
import { readFileSync, writeFileSync } from 'node:fs'; import { gunzipSync } from 'node:zlib'; import { createRequire } from 'node:module';
import * as NEW from './splice-replica.mjs';
import { buildManifest } from './manifest.mjs';
const require = createRequire(import.meta.url); const { JSDOM, VirtualConsole } = require(process.env.JSDOM_PATH || 'jsdom');
const R = new URL('../../', import.meta.url).pathname; const A = R + 'app/src/main/assets/';
const css = readFileSync(A + 'injection.css', 'utf8'), jsT = readFileSync(A + 'injection.js', 'utf8');
const sel = JSON.stringify(JSON.parse(readFileSync(R + 'filters/filters.json', 'utf8')).selectors);
const ALL = ['hideHome', 'hideSidebar', 'hideRecommended', 'hideChat', 'hidePlaylist', 'hideFundraiser', 'hideEndscreen', 'hideEndcards', 'hideShorts', 'hideComments', 'hideMixes', 'hideMerch', 'hideVideoInfo', 'hideHeader', 'hideNotifications', 'hideInapt', 'hideExplore', 'hideMoreFromYouTube', 'hideSubscriptions', 'hideInaptShelves', 'hideActionBar', 'hideChannelBar', 'hideDescription', 'hideCommentAvatars', 'disableAnnotations'];
const cfg = { keywords: [], hideChannels: [], showKeywords: [], showChannels: [], redirectHomeToSubs: false, disableAutoplay: false, filterComments: false, showOnChannels: false }; for (const k of ALL) cfg[k] = true;
const js = jsT.replace('__YTF_SELECTORS__', sel).replace('__YTF_CONFIG__', JSON.stringify(cfg));
const PAY = `<style id="ytf-css">${css}</style>\n<script id="ytf-js">${js}</script>\n`;
const PROBE = '<script id="ytf-probe">window.__p={els:document.getElementsByTagName("*").length,body:!!document.body,cls:document.documentElement.className,css:!!document.getElementById("ytf-css"),custom:document.getElementsByTagName("custom-style").length}</script>';
const man = buildManifest(A);
const pages = ['watch-live-desktop', 'watch-mix-desktop', 'watch-player-desktop'];
const out = { pages: {}, sel: {} };
for (const p of pages) {
  const html = gunzipSync(readFileSync(R + 'tools/fixtures/' + p + '.html.gz')).toString('utf8');
  out.pages[p] = {};
  for (const [name, M] of [['new', NEW]]) {
    const k = M.headClose(html); const spliced = (name === 'new' ? html.slice(0, k) + PAY + PROBE + html.slice(k) : html.slice(0, k) + PAY + PROBE + html.slice(k));
    const errs = []; const vc = new VirtualConsole(); vc.on('jsdomError', e => errs.push(String(e.message).slice(0, 120)));
    const dom = new JSDOM(Buffer.from(spliced, 'utf8'), { contentType: 'text/html; charset=utf-8', url: 'https://www.youtube.com/watch?v=aqz-KE-bpKQ', runScripts: 'dangerously', pretendToBeVisual: true, virtualConsole: vc });
    await new Promise(r => setTimeout(r, 400));
    const w = dom.window, d = w.document; const probe = w.__p || null;
    const inHead = d.getElementById('ytf-css') && d.getElementById('ytf-css').parentNode === d.head;
    out.pages[p][name] = { index: k, inHead: !!inHead, probe, htmlClass: d.documentElement.className.split(/\s+/).filter(c => c.startsWith('ytf-')).length, errors: [...new Set(errs)].slice(0, 3) };
    if (name === 'new') {
      for (const e of man) { let els = []; try { els = [...d.querySelectorAll(e.sel)]; } catch {} let hid = 0; if (e.group.startsWith('ytf-hide-') || e.group.startsWith('ytf-disable')) for (const el of els) { try { if (w.getComputedStyle(el).display === 'none') hid++; } catch {} } (out.sel[e.id] ||= { group: e.group, sel: e.sel, ours: e.ours, n: [], hid: [] }); out.sel[e.id].n.push(els.length); out.sel[e.id].hid.push(hid); }
    }
    w.close();
  }
}

for (const p of pages) for (const n of ['new']) { const o = out.pages[p][n]; console.log(p.padEnd(20), n, 'index', String(o.index).padEnd(6), 'payload in head', o.inHead, '| at payload run: elements parsed', o.probe && o.probe.els, 'body exists', o.probe && o.probe.body, 'html ytf classes set', o.htmlClass, 'errors', o.errors.length); }
const rows = Object.values(out.sel); const hideRows = rows.filter(r => r.group.startsWith('ytf-hide-') || r.group.startsWith('ytf-disable'));
let matched = 0, hiddenAll = 0, partial = [], zero = 0; for (const r of rows) { const m = r.n.some(x => x > 0); if (m) matched++; else zero++; }
for (const r of hideRows) { const m = r.n.some(x => x > 0); if (m && r.hid.some((h, i) => h < r.n[i])) partial.push(r); }
console.log('selectors', rows.length, 'with >=1 match', matched, 'zero in all 3', zero, '| hide/disable selectors with matches where some element is NOT display:none after the payload:', partial.length);
for (const r of partial) console.log('  NOT HIDDEN', r.group, r.n.join('/'), 'hidden', r.hid.join('/'), r.sel.slice(0, 100));

if (process.argv.includes('--md')) {
  const mob = e => /ytm-|\.ytm|m\.youtube|mobile|yt-lockup|lockup-view-model|shorts-lockup|reel-item|player-controls-bottom/i.test(e.sel);
  let md = '| group | selector | live / mix / player matches | hidden after payload |\n|---|---|---|---|\n';
  for (const r of rows.filter(r => r.n.some(x => x > 0))) md += `| ${r.group} | \`${r.sel.replace(/\|/g, '\\|')}\` | ${r.n.join(' / ')} | ${r.group.startsWith('ytf-hide-') || r.group.startsWith('ytf-disable') ? r.hid.join(' / ') : 'n/a'} |\n`;
  md += '\nZero matches in all 3 (not mobile-looking):\n\n'; for (const r of rows.filter(r => !r.n.some(x => x > 0) && !mob(r))) md += `- ${r.group}: \`${r.sel}\`\n`;
  md += `\nZero matches in all 3 (mobile-only tokens, ${rows.filter(r => !r.n.some(x => x > 0) && mob(r)).length}): not applicable to desktop.\n`;
  writeFileSync(new URL('./desktop-e2e-selectors.md', import.meta.url).pathname, md);
}
