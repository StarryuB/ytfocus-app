/* Perceived-cost harness: time from navigation start to the first card hidden by a keyword (and the first hide of
 * any kind), plus heap/node footprint, in real Chrome (headless) on committed captures.
 * Usage: node run.mjs <tree m80|pre80> <time|mem> [reps]
 */
import fs from 'node:fs';
import zlib from 'node:zlib';
import http from 'node:http';
import path from 'node:path';
import {spawn} from 'node:child_process';

const TREE = process.argv[2] || 'm80';
const MODE = process.argv[3] || 'time';
const REPS = +(process.argv[4] || 12);
const ROOT = `/tmp/${TREE}`;
const PORT = 8899 + (TREE === 'm80' ? 0 : 1);
const CDP = 9222 + (TREE === 'm80' ? 0 : 1);
const SETTLE = 1200;

const src0 = fs.readFileSync(path.join(ROOT, 'app/src/main/assets/injection.js'), 'utf8');
const fl = JSON.parse(fs.readFileSync(path.join(ROOT, 'filters/filters.json'), 'utf8'));
const FLAGS = [...src0.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+):\s*'/g)].map(m => m[1]);
const kt = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'), 'utf8');
const DEF = {};
for (const m of kt.matchAll(/val (hide\w+|disableAnnotations|disableAutoplay): Boolean = (true|false)/g)) DEF[m[1]] = m[2] === 'true';

const FIX = path.join(ROOT, 'tests/dom-regression/fixtures');
const PAGES = [
  {id: 'home', file: 'home-desktop.html.gz', kw: 'bunny'},
  {id: 'search', file: 'search-ads-desktop.html.gz', kw: 'omnibook'},
  {id: 'msearch', file: 'm-search.html.gz', kw: 'lofi girl'},
  {id: 'mix', file: 'watch-mix-real-desktop.html.gz', kw: 'lofi'},
];

function config(kw) {
  const cfg = {keywords: kw ? [kw] : [], showKeywords: [], showOnChannels: true};
  for (const k of FLAGS) cfg[k] = !!DEF[k];
  return cfg;
}
function payload(kw) {
  const js = src0.replace('__YTF_SELECTORS__', JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__', JSON.stringify(config(kw)));
  if (js === src0) throw new Error('placeholders not found');
  return `<style id="ytf-css">${fl.css}</style>\n<script id="ytf-js">${js}</script>\n`;
}

const PROBE = `<script>
window.__P={firstAny:null,firstKw:null,lastHide:null,dcl:null,dclBefore:null,dclAfter:null,load:null,heap0:null,heap1:null,nodes1:null,hides:0,kwHidden:0,kwMarked:0,autoMarked:0};
window.__KW=__KWJSON__;
(function(){
  var P=window.__P, kw=window.__KW;
  function take(el){
    if(!el||el.nodeType!==1||!el.classList||!el.classList.contains('ytf-keyword-hidden'))return;
    var t=(el.textContent||'').toLowerCase();
    var rec={t:performance.now(),tag:el.tagName,txt:(el.textContent||'').replace(/\\s+/g,' ').trim().slice(0,70)};
    if(!P.firstAny)P.firstAny=rec;
    P.lastHide=rec.t;
    if(!P.firstKw&&t.indexOf(kw)>=0){var r2={t:rec.t,tag:rec.tag,txt:rec.txt};P.firstKw=r2;}
  }
  var mo=new MutationObserver(function(ms){
    for(var i=0;i<ms.length;i++){var m=ms[i];
      if(m.type==='attributes'){take(m.target);}
      else{var a=m.addedNodes;for(var j=0;j<a.length;j++){if(a[j].nodeType!==1)continue;take(a[j]);
        if(a[j].querySelectorAll){var h=a[j].querySelectorAll('.ytf-keyword-hidden');if(h.length)take(h[0]);}}}
    }
  });
  mo.observe(document,{subtree:true,attributes:true,attributeFilter:['class'],childList:true});
  document.addEventListener('DOMContentLoaded',function(){P.dcl=performance.now();if(P.dclBefore===null)P.dclBefore=performance.now();});
  window.addEventListener('load',function(){P.load=performance.now();});
})();
</script>`;

const REPORT = `<script>
document.addEventListener('DOMContentLoaded',function(){window.__P.dclAfter=performance.now();});
window.addEventListener('load',function(){setTimeout(function(){
  try{if(window.gc){window.gc();window.gc();}}catch(e){}
  var P=window.__P;
  var all=document.querySelectorAll('.ytf-keyword-hidden');
  P.hides=all.length;
  for(var i=0;i<all.length;i++)if((all[i].textContent||'').toLowerCase().indexOf(window.__KW)>=0)P.kwHidden++;
  P.kwMarked=document.querySelectorAll('[data-ytf-kw]').length;
  P.autoMarked=document.querySelectorAll('[data-ytf-auto]').length;
  P.nodes1=document.getElementsByTagName('*').length;
  P.heap1=performance.memory?performance.memory.usedJSHeapSize:null;
  P.sweep=[];
  for(var k=0;k<3;k++){var t0=performance.now();try{window.dispatchEvent(new Event('yt-page-data-updated'));}catch(e){}P.sweep.push(+(performance.now()-t0).toFixed(2));}
  try{fetch('/r',{method:'POST',body:JSON.stringify(P)});}catch(e){}
},${SETTLE});});
</script>`;

function memPage(kw) {
  const cards = [];
  for (let i = 0; i < 500; i++) {
    const t = i % 7 === 3 ? `lofi study mix number ${i}` : `video number ${i} about things`;
    cards.push(`<ytm-video-with-context-renderer><a href="/watch?v=v${i}"><h3>${t}</h3></a>` +
      `<ytm-badge-and-byline-renderer><span>Channel ${i % 40}</span><span>${i * 37} views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>`);
  }
  return `<!doctype html><html><head><title>500</title>${PROBE.replace('__KWJSON__', JSON.stringify(kw))}</head>` +
    `<body><div id="contents">${cards.join('')}</div>${REPORT}</body></html>`;
}

function buildPage(id, mode) {
  if (id === 'mem500') {
    const h = memPage('lofi');
    return mode === 'off' ? h : h.replace('</head>', payload('lofi') + '</head>');
  }
  const p = PAGES.find(x => x.id === id);
  let html = zlib.gunzipSync(fs.readFileSync(path.join(FIX, p.file))).toString();
  const probe = PROBE.replace('__KWJSON__', JSON.stringify(p.kw));
  const i = html.search(/<head[^>]*>/i);
  if (i >= 0) { const gt = html.indexOf('>', i) + 1; html = html.slice(0, gt) + probe + html.slice(gt); }
  else html = probe + html;
  if (mode === 'on') {
    const j = html.search(/<\/head>/i);
    html = j < 0 ? payload(p.kw) + html : html.slice(0, j) + payload(p.kw) + html.slice(j);
  }
  const b = html.search(/<\/body>/i);
  html = b < 0 ? html + REPORT : html.slice(0, b) + REPORT + html.slice(b);
  return html;
}

const results = [];
const server = http.createServer((req, res) => {
  const u = new URL(req.url, 'http://127.0.0.1');
  if (req.method === 'POST' && u.pathname === '/r') {
    let b = '';
    req.on('data', c => b += c);
    req.on('end', () => { try { results.push(JSON.parse(b)); } catch (e) {} res.writeHead(204); res.end(); });
    return;
  }
  const m = u.pathname.match(/^\/p\/([^/]+)$/);
  if (m) {
    res.writeHead(200, {'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store'});
    res.end(buildPage(m[1], u.searchParams.get('mode')));
    return;
  }
  res.writeHead(404); res.end('x');
});

const chrome = spawn('google-chrome', [
  '--headless=new', '--disable-gpu', '--no-sandbox', '--disable-dev-shm-usage', '--no-first-run',
  '--no-default-browser-check', '--disable-extensions', '--disable-background-timer-throttling',
  '--disable-renderer-backgrounding', '--disable-backgrounding-occluded-windows',
  '--enable-precise-memory-info', '--js-flags=--expose-gc',
  '--host-resolver-rules=MAP * ~NOTFOUND, EXCLUDE 127.0.0.1',
  `--user-data-dir=/tmp/perf80/prof-${TREE}`, `--remote-debugging-port=${CDP}`, 'about:blank',
], {stdio: ['ignore', 'ignore', 'ignore']});

const sleep = ms => new Promise(r => setTimeout(r, ms));
async function waitUp() {
  for (let i = 0; i < 120; i++) {
    try { const r = await fetch(`http://127.0.0.1:${CDP}/json/version`); if (r.ok) return; } catch (e) {}
    await sleep(100);
  }
  throw new Error('chrome did not come up');
}

async function one(id, mode, rep) {
  const url = `http://127.0.0.1:${PORT}/p/${id}?mode=${mode}&rep=${rep}`;
  const before = results.length;
  const r = await fetch(`http://127.0.0.1:${CDP}/json/new?${encodeURIComponent(url)}`, {method: 'PUT'});
  const tab = await r.json();
  for (let i = 0; i < 240 && results.length === before; i++) await sleep(50);
  await fetch(`http://127.0.0.1:${CDP}/json/close/${tab.id}`).catch(() => {});
  await sleep(100);
  return results.length > before ? results[results.length - 1] : null;
}

const med = a => { const s = [...a].sort((x, y) => x - y); return s[Math.floor(s.length / 2)]; };
const stats = a => a.length ? {median: +med(a).toFixed(1), min: +Math.min(...a).toFixed(1), max: +Math.max(...a).toFixed(1), n: a.length} : null;

await new Promise(r => server.listen(PORT, '127.0.0.1', r));
await waitUp();
const SEL = (process.env.PAGES || '').split(',').filter(Boolean);
const which = MODE === 'mem' ? ['mem500'] : (SEL.length ? PAGES.filter(p => SEL.includes(p.id)).map(p => p.id) : PAGES.map(p => p.id));
const modes = MODE === 'mem' ? ['off', 'on'] : ['on'];

for (const id of which) {
  for (const mode of modes) {
    const rows = [];
    for (let rep = 0; rep < REPS; rep++) {
      const r = await one(id, mode, rep);
      if (!r) { console.log(`${TREE} ${id} ${mode} rep ${rep}: NO RESULT`); continue; }
      rows.push(r);
    }
    if (!rows.length) continue;
    console.log(JSON.stringify({
      tree: TREE, page: id, mode, reps: rows.length,
      firstKw: stats(rows.filter(r => r.firstKw).map(r => r.firstKw.t)),
      firstAny: stats(rows.filter(r => r.firstAny).map(r => r.firstAny.t)),
      dcl: stats(rows.map(r => r.dcl).filter(x => x)),
      sweep1: stats(rows.map(r => r.sweep && r.sweep[0])),
      sweep3: stats(rows.map(r => r.sweep && r.sweep[2])),
      lastHide: stats(rows.map(r => r.lastHide).filter(x => x)),
      settleMs: stats(rows.map(r => (r.lastHide != null && r.dclBefore != null) ? +(r.lastHide - r.dclBefore).toFixed(1) : null).filter(x => x != null)),
      filterPassMs: stats(rows.map(r => (r.dclAfter != null && r.dclBefore != null) ? +(r.dclAfter - r.dclBefore).toFixed(2) : null).filter(x => x != null)),
      load: stats(rows.map(r => r.load).filter(x => x)),
      hides: stats(rows.map(r => r.hides)),
      kwHidden: stats(rows.map(r => r.kwHidden)),
      kwMarked: stats(rows.map(r => r.kwMarked)),
      nodes: stats(rows.map(r => r.nodes1)),
      heap1MB: stats(rows.map(r => +(r.heap1 / 1048576).toFixed(2))),
      sampleKw: rows[0].firstKw, sampleAny: rows[0].firstAny,
    }));
  }
}
chrome.kill('SIGKILL');
server.close();
process.exit(0);
