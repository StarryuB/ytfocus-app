#!/usr/bin/env node
'use strict';
/* Whole-corpus over-hide / under-hide measurement. This is a measuring tool, not a test:
 * it never fails a build, it prints the numbers a report quotes.
 *
 * The oracle, stated so a reader can disagree with it (see ORACLE.md for the long form):
 *   real card  = an element matching selectors.containers in the rendered page that also
 *                carries a readable title or channel name (lib/harness cards()). A card
 *                built by a renderer that is not in containers is NOT counted.
 *   hidden     = the element carries .ytf-keyword-hidden, or an ancestor or descendant of
 *                it does (lib/harness cardHidden()).
 *   keyword    = one keyword that must match nothing ("zzq" + the page hash) plus the
 *                first card's own title, first 60 characters.
 *   should hide= the card's title or channel contains a keyword (substring, the way the
 *                matcher runs). Description and topics are NOT looked at.
 *   exception  = a /results page whose query contains a blocked word hides the whole
 *                result set on purpose (README, "How it works"); there the oracle flips.
 *
 * Usage (sharded, because a full corpus does not fit in one process):
 *   for i in $(seq 0 39); do node tests/dom-corpus/oracle-sweep.js --shard $i/40 > /tmp/or-$i.json; done
 *   node tests/dom-corpus/oracle-sweep.js --merge /tmp/or-*.json
 * One shard of 40 is about 29 pages / 8 s on a 1 vCPU box; the whole corpus is about 330 s.
 */
const C=require('./lib/corpus');
const H=require('./lib/harness');
const argv=process.argv.slice(2);
const val=(n,d)=>{const i=argv.indexOf('--'+n);return i>=0?argv[i+1]:d;};
const MERGE=val('merge',null);
if (MERGE) {
  const fs=require('fs');
  const files=argv.slice(argv.indexOf('--merge')+1).filter(a=>!a.startsWith('--'));
  const tot={pages:0,byType:{},violations:[],loadFailures:[],blockedPages:[],ms:0};
  for (const f of files){ const d=JSON.parse(fs.readFileSync(f,'utf8'));
    tot.pages+=d.pages; tot.ms+=d.ms; tot.violations.push(...d.violations); tot.loadFailures.push(...d.loadFailures); tot.blockedPages.push(...(d.blockedPages||[]));
    for (const [t,v] of Object.entries(d.byType)){ const b=tot.byType[t]||(tot.byType[t]={pages:0,cards:0,overHide:0,underHide:0});
      for (const k of Object.keys(b)) b[k]+=v[k]; } }
  const cards=Object.values(tot.byType).reduce((s,v)=>s+v.cards,0);
  const over=Object.values(tot.byType).reduce((s,v)=>s+v.overHide,0);
  const under=Object.values(tot.byType).reduce((s,v)=>s+v.underHide,0);
  for (const [t,v] of Object.entries(tot.byType).sort()) console.log(t.padEnd(16), 'pages',String(v.pages).padStart(4),'cards',String(v.cards).padStart(6),'over',String(v.overHide).padStart(3),'under',String(v.underHide).padStart(3));
  console.log('TOTAL pages '+tot.pages+', real cards '+cards+', over-hide '+over+' ('+(cards?(100*over/cards).toFixed(4):'0')+'%), under-hide '+under+' ('+(cards?(100*under/cards).toFixed(4):'0')+'%), blocked pages '+tot.blockedPages.length+', load failures '+tot.loadFailures.length+', scan '+Math.round(tot.ms/1000)+'s');
  process.exit(0);
}
const sh=val('shard','0/1').split('/').map(Number); /* The keyword for a page comes from its own first card title, but a title is not a keyword a
 * user typed: " !" (and "‼", which NFKC turns into "!!") is the exclusion operator, so a title
 * like "Best Of !! Part 2" would carry an exclusion and stop the card being hidden at all
 * (parseKw, injection.js). Cut the prefix at the first " !" after NFKC and refuse a prefix that
 * starts with "=" or "^", the other operators. */
function safeKeyword(title){
  let t=String(title||'').normalize('NFKC');
  const cut=t.search(/\s+[!\u203C]/);
  if(cut>=0) t=t.slice(0,cut);
  t=t.trim();
  if(/^[=^]/.test(t)) return '';
  return t.slice(0,60);
}
const [si,sn]=sh;
const all=[]; for(const t of C.types()) all.push(...C.byType(t));
const pages=all.filter((_,i)=>i%sn===si);
const out={shard:si+'/'+sn,pages:pages.length,byType:{},violations:[],loadFailures:[],blockedPages:[],ms:0};
const t0=Date.now();
(async()=>{
for(const row of pages){
  const bt=out.byType[row.type]||(out.byType[row.type]={pages:0,cards:0,overHide:0,underHide:0});
  bt.pages++;
  let dom;
  try{ dom=C.makeDom(row); }catch(e){ out.loadFailures.push(row.file+': '+e.message); continue; }
  let cards;
  try{ cards=H.cards(dom.window.document); }catch(e){ out.loadFailures.push(row.file+': cards '+e.message); dom.window.close(); continue; }
  if(!cards.length){ dom.window.close(); continue; }
  bt.cards+=cards.length;
  const withTitle=cards.find(c=>H.cardText(c).title.length>12);
  const kws=['zzq'+row.sha256.slice(0,6)];
  const kw=safeKeyword(withTitle?H.cardText(withTitle).title:'');
  if(kw) kws.push(kw);
  let run;
  try{ run=await H.runInjection(row,{keywords:kws},{settle:200,dom}); }catch(e){ out.loadFailures.push(row.file+': injection '+e.message); dom.window.close(); continue; }
  /* A blocked page hides everything with CSS (html.ytf-blocked + #ytf-unavailable) and no card
   * carries the hide class, so scoring it by card class would read as "hid nothing". It is not
   * scored at all: the watched video matched the keyword, every related card is hidden by the
   * rule, so those cards are neither "real cards showing" nor an over-hide. */
  const blockedPage = (run.doc.documentElement && run.doc.documentElement.classList.contains('ytf-blocked')) || !!run.doc.getElementById('ytf-unavailable');
  if (blockedPage) { out.blockedPages.push(row.file); bt.blocked=(bt.blocked||0)+1; run.window.close(); continue; }
  const now=H.cards(run.doc);
  const got=new Set([...run.doc.querySelectorAll('.ytf-keyword-hidden')]);
  const hidden=now.filter(c=>H.cardHidden(c,got));
  const kwn=kws.map(H.norm).filter(Boolean);
  const want=new Set(now.filter(c=>{const t=H.cardText(c); const a=H.norm(t.title),b=H.norm(t.channel); return kwn.some(k=>(a&&a.indexOf(k)>=0)||(b&&b.indexOf(k)>=0));}));
  const query=(()=>{try{return new URL(row.url).searchParams.get('search_query')||'';}catch(e){return '';}})();
  const blocked=/\/results/.test(row.url)&&kwn.some(k=>query&&H.norm(query).indexOf(H.norm(k))>=0);
  const wrong=blocked?[]:hidden.filter(c=>!want.has(c));
  const missed=blocked?now.filter(c=>!hidden.includes(c)):now.filter(c=>want.has(c)&&!hidden.includes(c));
  bt.overHide+=wrong.length; bt.underHide+=missed.length;
  if(wrong.length||missed.length) out.violations.push({page:row.file,type:row.type,cards:now.length,over:wrong.length,under:missed.length,blocked,
    sample:wrong.length?H.cardText(wrong[0]).title.slice(0,70):(missed.length?H.cardText(missed[0]).title.slice(0,70):'')});
  if(run.errors.length) out.violations.push({page:row.file,type:row.type,jsError:run.errors[0].slice(0,120)});
  run.window.close();
}
out.ms=Date.now()-t0;
console.log(JSON.stringify(out));
})();
