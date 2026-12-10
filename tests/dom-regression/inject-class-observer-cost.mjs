// Cost of 'class' in the observer attributeFilter: 5000 cards, every card's class changes on each of 60 ticks (one tick = one macrotask, standing in for 16 ms),
// compared with no injection, injection without 'class', injection with 'class'. Wall ms in node/jsdom (the load of the machine matters: print loadavg). Run: node inject-class-observer-cost.mjs
import { readFileSync } from 'node:fs'; import { JSDOM } from 'jsdom'; import os from 'node:os';
const HERE = new URL('./', import.meta.url).pathname;
const js = readFileSync(HERE + '../../app/src/main/assets/injection.js', 'utf8');
const SELJ = JSON.stringify(JSON.parse(readFileSync(HERE + '../../filters/filters.json', 'utf8')).selectors);
const sleep = ms => new Promise(r => setTimeout(r, ms));
const N = 5000, TICKS = 60;
if (!js.includes("'href', 'class']")) console.log('note: injection.js attributeFilter has no class entry in this checkout');
const variants = { none: null, withoutClass: js.replace("'href', 'class']", "'href']"), withClass: js };
async function run(src, hiddenShare) {
  const cards = Array.from({ length: N }, (_, i) => `<ytm-compact-video-renderer data-i="${i}"><a href="/watch?v=v${i}"><h3 class="media-item-headline">${i % 20 === 0 ? 'blocked ' : ''}video ${i}</h3></a></ytm-compact-video-renderer>`).join('');
  const dom = new JSDOM(`<!doctype html><html><body><ytm-app><div id="feed">${cards}</div></ytm-app></body></html>`, { url: 'https://m.youtube.com/feed/subscriptions', runScripts: 'outside-only', pretendToBeVisual: true });
  const w = dom.window;
  if (src) { w.eval(src.replace('__YTF_SELECTORS__', () => SELJ).replace('__YTF_CONFIG__', () => JSON.stringify({ keywords: ['blocked'], hideChannels: [], showKeywords: [], showChannels: [] }))); await sleep(1500); }
  const els = [...w.document.querySelectorAll('ytm-compact-video-renderer')]; const hid = els.filter(e => e.classList.contains('ytf-keyword-hidden')).length;
  const t0 = process.hrtime.bigint();
  for (let t = 0; t < TICKS; t++) { for (let i = 0; i < els.length; i++) els[i].classList.toggle('hover-x'); await sleep(0); }
  const ms = Number(process.hrtime.bigint() - t0) / 1e6; const after = els.filter(e => e.classList.contains('ytf-keyword-hidden')).length; w.close(); return { ms, hid, after };
}
console.log('loadavg', os.loadavg().map(x => x.toFixed(2)).join(' '), 'cards', N, 'ticks', TICKS, '(' + N * TICKS + ' class mutations per run)');
const res = {};
for (let rep = 0; rep < 3; rep++) for (const [k, src] of Object.entries(variants)) { const r = await run(src); (res[k] = res[k] || []).push(r); }
for (const [k, a] of Object.entries(res)) { const ms = a.map(x => x.ms).sort((x, y) => x - y); console.log(k.padEnd(13), 'ms per run', ms.map(x => x.toFixed(0)).join(' '), '| median', ms[1].toFixed(0), '| per tick', (ms[1] / TICKS).toFixed(1), 'ms | hidden before/after', a[0].hid, a[0].after); }
const med = k => res[k].map(x => x.ms).sort((x, y) => x - y)[1];
console.log('class cost over no-class: +' + (med('withClass') - med('withoutClass')).toFixed(0) + ' ms per ' + TICKS + ' ticks (+' + ((med('withClass') - med('withoutClass')) / TICKS).toFixed(2) + ' ms per tick of ' + N + ' class changes); injection without class over bare page: +' + (med('withoutClass') - med('none')).toFixed(0) + ' ms');
