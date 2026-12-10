// Playlist detail page (lane/playlist-page-filter). REAL evidence: /data/ytfocus/real3/playlist.json (desktop /playlist, logged out) has 11
// lockupViewModel entries, all LOCKUP_CONTENT_TYPE_VIDEO, header = pageHeaderRenderer; playlist_c1.json (continuation) is an EMPTY response
// (no items, no continuationItemRenderer). NO capture of the playlist-page DOM, and none contains playlistVideoRenderer / ytm-playlist-video-renderer.
// So everything below is a SYNTHETIC shape (ytd-playlist-video-renderer container IS in filters.json selectors; its inner markup is invented).
// Run: node playlist-page-filter-test.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
let pass = 0, fail = 0; const check = (n, c, d) => { c ? pass++ : fail++; console.log(c ? ' PASS' : ' FAIL', n, c ? '' : (d || '')); };
const ent = (id, tag, t, ch) => `<${tag} id="${id}"><a href="/watch?v=${id}&list=PLx"><h3 id="video-title">${t}</h3></a><div id="channel-name">${ch}</div></${tag}>`;
const hdr = t => `<div id="hdr"><h1>${t}</h1></div>`;
async function go(tag, cfg, late) {
  const body = `<ytd-app><ytd-browse><div id="list">${hdr('Skatepark Builds')}${ent('a1', tag, 'Concrete pour basics', 'Chan A')}${ent('a2', tag, 'Rail grinding tips', 'Chan B')}<div id="cont"><ytd-continuation-item-renderer id="ci"></ytd-continuation-item-renderer></div></div></ytd-browse></ytd-app>`;
  const dom = new JSDOM(`<!doctype html><html><head></head><body>${body}</body></html>`, { url: 'https://www.youtube.com/playlist?list=PLx', runScripts: 'outside-only', pretendToBeVisual: true });
  const d = dom.window.document; const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  dom.window.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [] }, cfg))));
  await sleep(500);
  if (late) { d.getElementById('list').insertAdjacentHTML('beforeend', ent('a3', tag, 'Concrete curing mistakes', 'Chan C') + ent('a4', tag, 'Bowl coping', 'Chan D')); await sleep(600); }
  const hid = id => { const e = d.getElementById(id); return [e, ...e.querySelectorAll('*')].some(x => dom.window.getComputedStyle(x).display === 'none'); };
  return ['a1', 'a2', 'a3', 'a4', 'hdr', 'ci'].filter(i => d.getElementById(i) && hid(i));
}
const H = JSON.stringify;
let g = await go('ytd-playlist-video-renderer', { keywords: ['concrete'] }, true);
check('E1 entries judged by title, incl. continuation-loaded (a1,a3 hit; a2,a4 stay)', H(g) === H(['a1', 'a3']), H(g));
g = await go('ytd-playlist-video-renderer', { keywords: ['skatepark'] }, true);
check('E2 keyword = playlist NAME hides no entry, header and continuation item stay (design: header is not a card)', H(g) === '[]', H(g));
g = await go('ytd-playlist-video-renderer', { hideChannels: ['Chan B'] }, true);
check('E3 hideChannels hits entry by #channel-name text (real selector)', H(g) === H(['a2']), H(g));
g = await go('ytm-playlist-video-renderer', { keywords: ['concrete'] }, true);
console.log(' PROBE (GAP, not a pin): ytm-playlist-video-renderer (mobile tag, from memory of YT, NOT in any capture) hidden =', H(g));
console.log(`ran ${pass + fail} checks: ${pass} pass, ${fail} fail`); process.exit(fail || !pass ? 1 : 0);
