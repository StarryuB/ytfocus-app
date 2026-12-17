/* Scroll-path cost: append cards in batches (as a scrolling feed does), dispatch yt-page-data-updated per batch,
 * and time each batch from the append to the end of the filter's scheduled flush. Compares trees.
 * Usage: node scroll.mjs <tree> [reps] [batches] [perBatch]
 */
import fs from 'node:fs';
import http from 'node:http';
import path from 'node:path';
import {spawn} from 'node:child_process';

const TREE = process.argv[2] || 'm80';
const REPS = +(process.argv[3] || 12);
const BATCHES = +(process.argv[4] || 20);
const PER = +(process.argv[5] || 25);
const ROOT = `/tmp/${TREE}`;
const PORT = 8931 + (TREE === 'm80' ? 0 : TREE === 'pre80' ? 1 : 2);
const CDP = 9241 + (TREE === 'm80' ? 0 : TREE === 'pre80' ? 1 : 2);

const src0 = fs.readFileSync(path.join(ROOT, 'app/src/main/assets/injection.js'), 'utf8');
const fl = JSON.parse(fs.readFileSync(path.join(ROOT, 'filters/filters.json'), 'utf8'));
const FLAGS = [...src0.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+):\s*'/g)].map(m => m[1]);
const kt = fs.readFileSync(path.join(ROOT, 'app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'), 'utf8');
const DEF = {};
for (const m of kt.matchAll(/val (hide\w+|disableAnnotations|disableAutoplay): Boolean = (true|false)/g)) DEF[m[1]] = m[2] === 'true';

function payload(kw) {
  const cfg = {keywords: [kw], showKeywords: [], showOnChannels: true};
  for (const k of FLAGS) cfg[k] = !!DEF[k];
  const js = src0.replace('__YTF_SELECTORS__', JSON.stringify(fl.selectors)).replace('__YTF_CONFIG__', JSON.stringify(cfg));
  if (js === src0) throw new Error('placeholders not found');
  return `<style id="ytf-css">${fl.css}</style>\n<script id="ytf-js">${js}</script>\n`;
}

const REAL = process.env.REAL === '1' ? JSON.parse(fs.readFileSync('/tmp/perf80/cards.json', 'utf8')) : null;
function page() {
  const first = [];
  for (let i = 0; i < 50; i++) first.push(`<ytm-video-with-context-renderer id="c0-${i}"><a href="/watch?v=v0-${i}"><h3>${i % 7 === 3 ? 'lofi' : 'calm'} video number ${i}</h3></a><ytm-badge-and-byline-renderer><span>Channel ${i % 40}</span><span>${i * 37} views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>`);
  if (REAL) {
    const mkReal = (i) => REAL[i % REAL.length];
    const init = [];
    for (let i = 0; i < 50; i++) init.push(mkReal(i));
    const scrollReal = `<script>
(function(){var _raf=window.requestAnimationFrame?window.requestAnimationFrame.bind(window):null;window.__rafMs=0;window.__rafN=0;
 if(_raf)window.requestAnimationFrame=function(cb){return _raf(function(ts){var t0=performance.now();try{cb(ts);}finally{window.__rafMs+=performance.now()-t0;window.__rafN++;}});};})();
var CARDS=${JSON.stringify(REAL)};
function mk(i){var d=document.createElement('div');d.innerHTML=CARDS[i%CARDS.length];return d.firstElementChild;}
window.addEventListener('load',function(){setTimeout(function(){
  var out={batches:[],tree:${JSON.stringify(TREE)}};
  var box=document.getElementById('contents');
  var hiddenPrev=document.querySelectorAll('.ytf-keyword-hidden').length, n=0;
  function step(){
    if(n>=${BATCHES}){out.totalDispatch=out.batches.reduce(function(a,x){return a+x.dispatch;},0);
      out.totalFlush=out.batches.reduce(function(a,x){return a+x.flush;},0);
      out.totalWork=out.batches.reduce(function(a,x){return a+x.dispatch+x.flush;},0);
      out.cards=${50 + BATCHES * PER};out.hiddenEnd=document.querySelectorAll('.ytf-keyword-hidden').length;out.rafN=window.__rafN;
      try{fetch('/r',{method:'POST',body:JSON.stringify(out)});}catch(e){}return;}
    var t0=performance.now();var frag=document.createDocumentFragment();
    for(var i=0;i<${PER};i++)frag.appendChild(mk(50+n*${PER}+i));
    box.appendChild(frag);var t1=performance.now();
    setTimeout(function(){var r0=window.__rafMs;var d0=performance.now();
      window.dispatchEvent(new Event('yt-page-data-updated'));var d1=performance.now();
      setTimeout(function(){var flush=window.__rafMs-r0;var hid=document.querySelectorAll('.ytf-keyword-hidden').length;
        out.batches.push({append:+(t1-t0).toFixed(2),dispatch:+(d1-d0).toFixed(2),flush:+flush.toFixed(2),hidden:hid,newHidden:hid-hiddenPrev});
        hiddenPrev=hid;n++;step();},60);},0);
  }
  step();
},300);});
</script>`;
    return `<!doctype html><html><head><title>scroll</title>${payload('lofi')}</head>` +
      `<body><div id="contents">${init.join('')}</div>${scrollReal}</body></html>`;
  }
  const scroll = `<script>
(function(){
  var _raf = window.requestAnimationFrame ? window.requestAnimationFrame.bind(window) : null;
  window.__rafMs = 0; window.__rafN = 0;
  if (_raf) window.requestAnimationFrame = function(cb){
    return _raf(function(ts){ var t0 = performance.now(); try { cb(ts); } finally { window.__rafMs += performance.now() - t0; window.__rafN++; } });
  };
})();
function mk(i){var d=document.createElement('div');d.innerHTML='<ytm-video-with-context-renderer id="c'+i+'"><a href="/watch?v=v'+i+'"><h3>'+(i%7===3?'lofi':'calm')+' video number '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span><span>'+(i*37)+' views</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';return d.firstChild;}
window.addEventListener('load',function(){setTimeout(function(){
  var out={batches:[],tree:${JSON.stringify(TREE)}};
  var box=document.getElementById('contents');
  var hiddenPrev=document.querySelectorAll('.ytf-keyword-hidden').length, n=0;
  function step(){
    if(n>=${BATCHES}){
      out.totalDispatch=out.batches.reduce(function(a,x){return a+x.dispatch;},0);
      out.totalFlush=out.batches.reduce(function(a,x){return a+x.flush;},0);
      out.totalWork=out.batches.reduce(function(a,x){return a+x.dispatch+x.flush;},0);
      out.cards=${50 + BATCHES * PER}; out.hiddenEnd=document.querySelectorAll('.ytf-keyword-hidden').length;
      out.rafN=window.__rafN;
      try{fetch('/r',{method:'POST',body:JSON.stringify(out)});}catch(e){}
      return;
    }
    var t0=performance.now();
    var frag=document.createDocumentFragment();
    for(var i=0;i<${PER};i++){frag.appendChild(mk(50+n*${PER}+i));}
    box.appendChild(frag);
    var t1=performance.now();
    setTimeout(function(){
      var r0=window.__rafMs;
      var d0=performance.now();
      window.dispatchEvent(new Event('yt-page-data-updated'));
      var d1=performance.now();
      setTimeout(function(){
        var flush=window.__rafMs-r0;
        var hid=document.querySelectorAll('.ytf-keyword-hidden').length;
        out.batches.push({append:+(t1-t0).toFixed(2),dispatch:+(d1-d0).toFixed(2),flush:+flush.toFixed(2),hidden:hid,newHidden:hid-hiddenPrev});
        hiddenPrev=hid; n++; step();
      },60);
    },0);
  }
  step();
},300);});
</script>`;
  return `<!doctype html><html><head><title>scroll</title>${payload('lofi')}</head>` +
    `<body><div id="contents">${first.join('')}</div>${scroll}</body></html>`;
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
  if (u.pathname === '/p') { res.writeHead(200, {'content-type': 'text/html; charset=utf-8', 'cache-control': 'no-store'}); res.end(page()); return; }
  res.writeHead(404); res.end('x');
});

const chrome = spawn('google-chrome', [
  '--headless=new', '--disable-gpu', '--no-sandbox', '--disable-dev-shm-usage', '--no-first-run',
  '--no-default-browser-check', '--disable-extensions', '--disable-background-timer-throttling',
  '--disable-renderer-backgrounding', '--disable-backgrounding-occluded-windows',
  '--enable-precise-memory-info', '--js-flags=--expose-gc',
  `--user-data-dir=/tmp/perf80/sprof-${TREE}`, `--remote-debugging-port=${CDP}`, 'about:blank',
], {stdio: ['ignore', 'ignore', 'ignore']});

const sleep = ms => new Promise(r => setTimeout(r, ms));
async function waitUp() {
  for (let i = 0; i < 120; i++) { try { const r = await fetch(`http://127.0.0.1:${CDP}/json/version`); if (r.ok) return; } catch (e) {} await sleep(100); }
  throw new Error('chrome did not come up');
}
async function one(rep) {
  const url = `http://127.0.0.1:${PORT}/p?rep=${rep}`;
  const before = results.length;
  const r = await fetch(`http://127.0.0.1:${CDP}/json/new?${encodeURIComponent(url)}`, {method: 'PUT'});
  const tab = await r.json();
  for (let i = 0; i < 400 && results.length === before; i++) await sleep(50);
  await fetch(`http://127.0.0.1:${CDP}/json/close/${tab.id}`).catch(() => {});
  await sleep(80);
  return results.length > before ? results[results.length - 1] : null;
}
const med = a => { const s = [...a].sort((x, y) => x - y); return s[Math.floor(s.length / 2)]; };

await new Promise(r => server.listen(PORT, '127.0.0.1', r));
await waitUp();
const rows = [];
for (let rep = 0; rep < REPS; rep++) { const r = await one(rep); if (r) rows.push(r); else console.log(`${TREE} rep ${rep}: NO RESULT`); }
if (!rows.length) { console.log('no rows'); process.exit(1); }
const perBatch = [], perDispatch = [], perFlush = [];
for (let b = 0; b < BATCHES; b++) {
  perBatch.push(med(rows.map(r => r.batches[b].dispatch + r.batches[b].flush)));
  perDispatch.push(med(rows.map(r => r.batches[b].dispatch)));
  perFlush.push(med(rows.map(r => r.batches[b].flush)));
}
const out = {
  tree: TREE, reps: rows.length, batches: BATCHES, perBatch: PER, cards: rows[0].cards,
  totalMs: {median: +med(rows.map(r => r.totalWork)).toFixed(1)},
  totalDispatchMs: {median: +med(rows.map(r => r.totalDispatch)).toFixed(1), min: +Math.min(...rows.map(r => r.totalDispatch)).toFixed(1), max: +Math.max(...rows.map(r => r.totalDispatch)).toFixed(1)},
  totalFlushMs: {median: +med(rows.map(r => r.totalFlush)).toFixed(1), min: +Math.min(...rows.map(r => r.totalFlush)).toFixed(1), max: +Math.max(...rows.map(r => r.totalFlush)).toFixed(1)},
  totalWorkMs: {median: +med(rows.map(r => r.totalWork)).toFixed(1), min: +Math.min(...rows.map(r => r.totalWork)).toFixed(1), max: +Math.max(...rows.map(r => r.totalWork)).toFixed(1)},
  rafN: med(rows.map(r => r.rafN)),
  perBatchMedianMs: +med(perBatch).toFixed(2),
  perBatchSeries: perBatch.map(x => +x.toFixed(1)),
  perDispatchSeries: perDispatch.map(x => +x.toFixed(1)),
  perFlushSeries: perFlush.map(x => +x.toFixed(1)),
  hiddenEnd: {median: med(rows.map(r => r.hiddenEnd)), min: Math.min(...rows.map(r => r.hiddenEnd)), max: Math.max(...rows.map(r => r.hiddenEnd))},
  newHiddenPerBatch: rows[0].batches.map(b => b.newHidden),
};
console.log(JSON.stringify(out));
chrome.kill('SIGKILL');
server.close();
process.exit(0);
