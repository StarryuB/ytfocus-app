// Build a payload for tools cloud_browser execute-js: injects the real injection.css + injection.js with a config into a live
// YouTube page, then returns the related/comments counts of that page. Usage:
//   node tools/live-audit-payload.mjs '{"keywords":["x"]}' /downloads/payload.js
//   tools cloud_browser execute-js --lease-id=L --tab-id=1 --script-file /downloads/payload.js
// The page is judged by the same code the app ships; nothing here is a re-implementation.

import { readFileSync, writeFileSync } from 'node:fs';
const css = readFileSync('app/src/main/assets/injection.css','utf8');
const sel = JSON.stringify(JSON.parse(readFileSync('filters/filters.json','utf8')).selectors);
let code = readFileSync('app/src/main/assets/injection.js','utf8').replace('__YTF_SELECTORS__', sel);
const cfg = JSON.parse(process.argv[2] || '{}');
code = code.replace('__YTF_CONFIG__', JSON.stringify(Object.assign({keywords:[],hideChannels:[],showKeywords:[],showChannels:[]}, cfg)));
const out = process.argv[3] || '/downloads/payload.js';
writeFileSync(out, `
const CSS = ${JSON.stringify(css)};
const CODE = ${JSON.stringify(code)};
const st = document.createElement('style'); st.id='ytf-audit-style'; st.textContent = CSS; document.head.appendChild(st);
if (!window[Symbol.for('ytf.injected')]) { (0,eval)(CODE); }
await new Promise(r=>setTimeout(r,1200));
const vis = el => { try { return el.checkVisibility ? el.checkVisibility({checkOpacity:true,checkVisibilityCSS:true}) : !!el.offsetParent; } catch(e) { return !!el.offsetParent; } };
const norm = s => String(s||'').normalize('NFKD').replace(/[\\u0300-\\u036f]/g,'').replace(/[đĐ]/g,'d').toLowerCase().replace(/\\s+/g,' ').trim();
const kws = ${JSON.stringify((cfg.keywords||[]).map(s=>String(s).toLowerCase()))};
const ctext = el => { const t = el.querySelector('#content-text, .comment-text, .YtmCommentRendererText'); return t ? t.textContent.trim() : ''; };
const cmts = [...document.querySelectorAll('ytm-comment-thread-renderer, ytd-comment-thread-renderer, ytd-comment-view-model')];
const crows = cmts.map(el => ({t: ctext(el).slice(0,60), vis: vis(el), full: el.innerText ? el.innerText.slice(0,60) : ''}));
const rel = [...document.querySelectorAll('ytm-video-with-context-renderer')];
return JSON.stringify({
  url: location.href,
  comments: {total: crows.length, visible: crows.filter(r=>r.vis).length, hidden: crows.filter(r=>!r.vis).length,
    leaks: crows.filter(r=>r.vis && kws.some(k=>norm(r.t).includes(k)||norm(r.full).includes(k))).map(r=>r.t),
    hiddenTexts: crows.filter(r=>!r.vis).slice(0,3).map(r=>r.t)},
  related: {total: rel.length, visible: rel.filter(e=>vis(e)).length},
  pageBlocked: !!document.getElementById('ytf-unavailable')
});
`);
