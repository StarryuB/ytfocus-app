// Playlist / Mix / Radio cards through the DOM layer vs the JSON rules of JsonFilter.kt (shouldRemove: compactPlaylistRenderer, radioRenderer, compactRadioRenderer, lockupViewModel PLAYLIST/RD).
// `json` = what JsonFilter removes (read from the code, Kotlin not run). Run: node playlist-cards-test.mjs
import { readFileSync } from 'node:fs';
import { JSDOM } from 'jsdom';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const css = readFileSync(HERE + '../../app/src/main/assets/injection.css', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const item = (inner) => `<ytm-rich-item-renderer>${inner}</ytm-rich-item-renderer>`;
const KIND = {
  playlist: t => `<ytm-compact-playlist-renderer><a href="/playlist?list=PLa"><h3 class="media-item-headline">${t}</h3></a></ytm-compact-playlist-renderer>`,
  radio: t => `<ytm-radio-renderer><a href="/watch?v=r&list=RDa"><h3 class="media-item-headline">${t}</h3></a></ytm-radio-renderer>`,
  cradio: t => `<ytm-compact-radio-renderer><a href="/watch?v=r&list=RDa"><h3 class="media-item-headline">${t}</h3></a></ytm-compact-radio-renderer>`,
  lockPl: t => `<ytm-lockup-view-model><a href="/playlist?list=PLb"><h3 class="media-item-headline">${t}</h3></a></ytm-lockup-view-model>`,
  lockMixW: t => `<ytm-lockup-view-model><a href="/watch?v=m&list=RDb"><h3 class="media-item-headline">${t}</h3></a></ytm-lockup-view-model>`,
  lockMix: t => `<ytm-lockup-view-model><a href="/playlist?list=RDb"><h3 class="media-item-headline">${t}</h3></a></ytm-lockup-view-model>`,
};
const VID = `<ytm-rich-item-renderer id="v"><ytm-media-item><a href="/watch?v=ok"><h3 class="media-item-headline">plain video</h3></a></ytm-media-item></ytm-rich-item-renderer>`;
// [name, kind, cfg, json-removes, path, domHides]  domHides (optional) = what the DOM layer must do when it is NOT the same as json-removes (a documented by-design divergence)
const T = [
  ['playlist hidePlaylist', 'playlist', { hidePlaylist: true }, true],
  ['playlist all off', 'playlist', {}, false],
  ['playlist keyword, switch off', 'playlist', { keywords: ['prank'] }, true],
  ['playlist hidePlaylist on Library', 'playlist', { hidePlaylist: true }, false, '/feed/playlists'],
  ['radio hideMixes', 'radio', { hideMixes: true }, true],
  ['radio all off', 'radio', {}, false],
  ['radio keyword, switch off', 'radio', { keywords: ['prank'] }, true],
  ['compact radio hideMixes', 'cradio', { hideMixes: true }, true],
  ['compact radio keyword, switch off', 'cradio', { keywords: ['prank'] }, true],
  ['playlist lockup hidePlaylist', 'lockPl', { hidePlaylist: true }, true],
  ['playlist lockup all off', 'lockPl', {}, false],
  ['mix lockup hideMixes', 'lockMix', { hideMixes: true }, true],
  /* BY DESIGN divergence, pinned (was a KNOWN-GAP): JSON removes a lockupViewModel with contentType PLAYLIST and contentId RD... under hideMixes (JsonFilter.isListLockup), upstream of the DOM.
     The DOM has no contentId/contentType: a Mix lockup whose link is /watch?v=..&list=RD.. is the same markup as a video opened in a Mix (dom-mobile-lockup-model-test pins that video as KEPT).
     Hiding it here would risk hiding real videos, and no real capture of a mobile Mix lockup exists to tell them apart, so no selector is invented. DOM must KEEP it. When JSON runs the card never reaches the DOM. */
  ['mix lockup opened as /watch?v&list=RD: DOM KEEPS it by design (JSON removes it upstream)', 'lockMixW', { hideMixes: true }, true, undefined, false],
  ['mix lockup hidePlaylist only', 'lockMix', { hidePlaylist: true }, false],
];
let pass = 0, fail = 0, known = 0;
const KNOWN = JSON.parse(readFileSync(HERE + 'playlist-cards-known.json', 'utf8').toString());
for (const [name, kind, cfg, json, path, domHides] of T) {
  const html = '<!doctype html><html><head></head><body><ytm-app>' + item(KIND[kind]('Prank mix title').replace('id="x"', '')) + VID + '</ytm-app></body></html>';
  const dom = new JSDOM(html.replace('<ytm-rich-item-renderer><', '<ytm-rich-item-renderer id="c"><'), { url: 'https://m.youtube.com' + (path || '/feed/subscriptions'), runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window, d = w.document;
  const st = d.createElement('style'); st.textContent = css; d.head.appendChild(st);
  w.eval(js.replace('__YTF_SELECTORS__', SELJ).replace('__YTF_CONFIG__', JSON.stringify(Object.assign({ keywords: [], hideChannels: [], showKeywords: [], showChannels: [], hideShorts: false, hidePlaylist: false, hideMixes: false }, cfg))));
  await sleep(450);
  const card = d.getElementById('c');
  const gone = el => { for (let e = el; e && e !== d.documentElement; e = e.parentElement) if (e.classList.contains('ytf-keyword-hidden') || w.getComputedStyle(e).display === 'none') return true; return false; };
  const dg = gone(card); /* the WRAPPER must go too: no gap */
  const vidOk = !gone(d.getElementById('v'));
  const ok = dg === (domHides === undefined ? json : domHides) && vidOk;
  const k = KNOWN.includes(name);
  if (ok) { pass++; console.log(' PASS', name, k ? '(listed as known gap but now passes: remove from known)' : ''); if (k) fail++; }
  else if (k) { known++; console.log(' KNOWN-GAP', name, 'dom=' + dg, 'json=' + json); }
  else { fail++; console.log(' FAIL', name, 'dom hides=' + dg, 'json removes=' + json, 'video kept=' + vidOk); }
}
console.log(`ran ${pass + fail + known} cases: ${pass} pass, ${fail} fail, ${known} known gaps`);
process.exit(fail || !(pass + known) ? 1 : 0);
