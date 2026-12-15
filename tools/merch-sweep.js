/* merch-sweep: hideMerch on a real watch page that carries a tickets shelf (jsdom; Kotlin not run).
   Class under test: ytf-hide-merch.
   Real capture watch-tickets-desktop.html.gz: https://www.youtube.com/watch?v=dQw4w9WgXcQ, signed out, 2026-12-14,
   desktop. The page carries a filled ytd-ticket-shelf-renderer ("Rick Astley - Event Tickets", nearest event in
   Warrington). No ytd-merch-shelf-renderer exists on it (merch shelves are not served to a signed-out viewer), and
   #offer-module is an empty container, so the ticket shelf is the only real merch-family element to measure here.
   Exports run() for tools/merch-sweep-test.js. */
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const fl=JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8'));
const FX=path.join(root,'tests/dom-regression/fixtures/watch-tickets-desktop.html.gz');
function measure(on){
  const html=zlib.gunzipSync(fs.readFileSync(FX)).toString();
  const dom=new JSDOM(html,{url:'https://www.youtube.com/watch?v=dQw4w9WgXcQ',runScripts:'outside-only',pretendToBeVisual:true});
  const d=dom.window.document;
  const st=d.createElement('style');st.textContent=fl.css;d.head.appendChild(st);
  if(on)d.documentElement.classList.add('ytf-hide-merch');
  const q=s=>{const e=[...d.querySelectorAll(s)];return {n:e.length,h:e.filter(x=>dom.window.getComputedStyle(x).display==='none').length}};
  const t=d.querySelector('ytd-ticket-shelf-renderer');
  return {ticket:q('ytd-ticket-shelf-renderer'),ticketEvent:q('ytd-ticket-event-renderer'),merch:q('ytd-merch-shelf-renderer'),
    offer:q('#offer-module'),player:q('#player'),meta:q('ytd-watch-metadata'),
    ticketText:t?(t.textContent||'').replace(/\s+/g,' ').trim().slice(0,60):null};
}
function run(){return {on:measure(true),off:measure(false)}}
module.exports={run};
if(require.main===module){const r=run();console.log('ON ',JSON.stringify(r.on));console.log('OFF',JSON.stringify(r.off))}
