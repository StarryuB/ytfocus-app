// anyOf timing at 20 000 corpus-word keywords. Node (V8) on the build box, NOT a phone. Budgets: dom-perf-test.js (500 cards x 20 000 keywords, first pass incl. index build < 60 ms)
// scaled per card for the 6 MiB page case; the long-text cases report the growth (a quadratic anyOf would show as ~4x per doubling). Usage: node tools/anyof-perf-test.js
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function anyKw');
const f=new Function('var CFG={keywords:[],hideChannels:[],showKeywords:[],showChannels:[]};function arr(x){return Array.isArray(x)?x:[]}var location={pathname:"/"};'+src.slice(a,b)+';return {norm,parseKw,kwMatches,anyOf,stats:(typeof ytfStats!=="undefined"?ytfStats:null)};')();
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
let seed=11;const rnd=()=>{seed^=seed<<13;seed>>>=0;seed^=seed>>>17;seed^=seed<<5;seed>>>=0;return seed/4294967296;};
const pick=a=>a[Math.floor(rnd()*a.length)];
const C=require(path.join(root,'tools/corpus/corpus.js')).map(x=>x[0]);
const words=[...new Set(C.join(' ').toLowerCase().split(/[^\p{L}\p{N}]+/u).filter(w=>w.length>1))];
const ms=(fn)=>{const t=process.hrtime.bigint();const r=fn();return [Number(process.hrtime.bigint()-t)/1e6,r];};
/* The compiled list is capped at 256 K chars (len+3 per line, Topics.MAX_COMPILED_CHARS) and 20 000 lines: real keywords of 25 chars fit ~9 000 times, 20 000 only when they average <= 10 chars.
   Two lists, both what the app really gives the page: (a) real phrases until the char cap, (b) 20 000 short real words (word + number) */
const CAP=256*1024;const capList=(ls)=>{let used=0,n=0;for(const l of ls){used+=l.length+3;if(used>CAP)break;n++;}return ls.slice(0,n);};
const phr=new Set();while(phr.size<40000){let w=pick(words);for(let i=0,n=Math.floor(rnd()*3);i<n;i++)w+=' '+pick(words);
  const pre=pick(['','','','=','^']);const ex=rnd()<.2?' !'+pick(['','='])+pick(words):'';phr.add(pre+w+ex);}
const short=new Set();while(short.size<20000){short.add(pick(['','','=','^'])+pick(words).slice(0,5)+Math.floor(rnd()*3000));}
const lines=capList([...phr]);
const big=lines.map(f.parseKw).filter(Boolean);
const lines20=capList([...short]);const big20=lines20.map(f.parseKw).filter(Boolean);
console.log('list (a) phrases: '+big.length+' keywords, avg '+(lines.join('').length/lines.length).toFixed(1)+' chars; list (b) short: '+big20.length+' keywords');
const title=()=>{let t=pick(C);if(rnd()<.5)t+=' '+pick(C);return t;};
/* 1. 500 cards, first pass with index build (dom-perf budget 60 ms) */
let cards=[];for(let i=0;i<500;i++)cards.push(f.norm(title()));
/* machine speed, measured in this run: the plain loop over 20 000 short keywords x 500 cards (dom-perf-test.js ref loop: 128 ms on an idle rig-a). The absolute budgets below scale by calib/128 (never below 1), so a loaded box moves the budget with it; a regression in anyOf moves only the anyOf side. */
const calibMs=(()=>{const L=lines20.map(f.parseKw).filter(Boolean);const [t]=ms(()=>{let h=0;for(const c of cards)if(L.some(k=>f.kwMatches(k,c)))h++;return h;});return t;})();
const slow=Math.max(1,calibMs/128);console.log('  machine calibration: plain loop '+calibMs.toFixed(0)+' ms (idle 128), budgets x'+slow.toFixed(2));
const med=a=>a.slice().sort((x,y)=>x-y)[a.length>>1];
for(const [nm,ls] of [['(a) phrases',lines],['(b) 20000 short words',lines20]]){const runs=[];let h1=0;
  for(let r=0;r<5;r++){const L=ls.map(f.parseKw).filter(Boolean);const [t1,h]=ms(()=>{let h=0;for(const c of cards)if(f.anyOf(L,c))h++;return h;});runs.push(t1);h1=h;}
  const t1=Math.min(...runs);console.log('  '+nm+' x 500 cards: best '+t1.toFixed(0)+' ms of 5, median '+med(runs).toFixed(0)+' ('+runs.map(x=>x.toFixed(0)).join(', ')+'), hits='+h1+' (the first runs include JIT warm-up; a loaded box adds more)');
  check(nm+': 500 cards, first pass incl. index build under 60 ms x'+slow.toFixed(2)+' (dom-perf budget, scaled by this run\'s plain-loop speed)',t1<60*slow,t1.toFixed(0)+' ms');}
/* 2. 6 MiB page of cards: 20 000 distinct card texts of ~300 chars (6 MiB), budget = dom-perf rate 60 ms / 500 cards per card */
const n2=20000;const page=[];let bytes=0;while(page.length<n2){let t=title();while(t.length<300)t+=' '+title();t=t.slice(0,300)+' '+page.length;page.push(f.norm(t));bytes+=t.length;}
const big2=lines.map(f.parseKw).filter(Boolean);
let [t2,h2]=ms(()=>{let h=0;for(const c of page)if(f.anyOf(big2,c))h++;return h;});
const bud2=n2*60/500;
console.log('  20000 cards x ~300 chars ('+(bytes/1048576).toFixed(1)+' MiB of text): '+t2.toFixed(0)+' ms, hits='+h2+', budget '+bud2+' ms (0.12 ms/card)');
check('6 MiB page of cards within the dom-perf rate x'+slow.toFixed(2),t2<bud2*slow,t2.toFixed(0)+' ms');
/* 3. one huge text (a comment or a card with a 6 MiB body): norm + anyOf, and growth when the text doubles */
const unit=C.join(' ').replace(/[\p{L}\p{N}]/gu,'_');   /* text no keyword can hit: anyOf must scan all of it */const text=n=>{let s='';while(s.length<n)s+=unit+' ';return s.slice(0,n);};
let prev=0;for(const n of [1<<20,2<<20,6<<20]){const raw=text(n);const [tn,hay]=ms(()=>f.norm(raw));const [ta]=ms(()=>f.anyOf(big,hay));
  console.log('  text '+(n/1048576)+' MiB: norm '+tn.toFixed(0)+' ms, anyOf '+ta.toFixed(0)+' ms');if(n===(6<<20))check('one 6 MiB text: anyOf under 2000 ms x'+slow.toFixed(2),ta<2000*slow,ta.toFixed(0)+' ms');}
/* 4. verification storm: a keyword that matches at every position but is vetoed by an exclusion at the far end (each hit rescans the text) */
const storm=[f.parseKw('a !b')];let last=0,first=0;
for(const n of [20000,40000,80000,160000]){const hay='a'.repeat(n)+'b';const [t]=ms(()=>f.anyOf(storm,hay));console.log('  storm "a !b" on a x'+n+' + b: '+t.toFixed(1)+' ms'+(last?' (x'+(t/last).toFixed(1)+')':''));if(!first)first=t;last=t;
  if(n===160000)check('storm: linear (160 000 chars at most 20x the 20 000-char time, floor 2 ms)',t<Math.max(2,first)*20,t.toFixed(0)+' ms vs '+first.toFixed(1)+' ms');}
console.log(fails?'FAIL anyof-perf':'PASS anyof-perf');process.exit(fails?1:0);
