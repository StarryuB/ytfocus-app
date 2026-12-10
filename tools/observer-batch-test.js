/* Guard + RED for the observer batch fix. Usage: NODE_PATH=<jsdom> node tools/observer-batch-test.js <git-rev>
   C: YouTube replaces the title TEXT NODE of a recycled card (removeChild + appendChild, no characterData): the card must be re-judged (hidden / un-hidden). MUST stay green (this is the path that a naive "ignore non-element records" would break).
   D: a COMMENT node appended inside a card: no scanCard call (want 0).
   E: 40 cards appended one by one (40 records, one callback) in a 1000-card feed: scanCard calls <= 2*40+slack, new cards judged. */
const path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..'),rev=process.argv[2]||'HEAD';
const sha=cp.execFileSync('git',['rev-parse',rev],{cwd:root,encoding:'utf8'}).trim();
const get=p=>cp.execFileSync('git',['show',rev+':'+p],{cwd:root,encoding:'utf8',maxBuffer:1<<28});
let src=get('app/src/main/assets/injection.js');const sel=JSON.stringify(JSON.parse(get('filters/filters.json')).selectors);
const a='function scanCard(el) {';if(src.split(a).length!==2){console.log('FAIL anchor');process.exit(2)}
src=src.replace(a,a+' window.__sc++;');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a></ytm-video-with-context-renderer>';
async function feed(N){const w=new JSDOM('<!doctype html><html lang="en"><body><div id="c"></div></body></html>',{url:'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true}).window;w.__sc=0;
 w.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['skibidi'],showKeywords:[],showOnChannels:true})));await sleep(100);
 const c=w.document.getElementById('c');c.innerHTML=Array.from({length:N},(_,i)=>card(i,i%10==0?'skibidi toilet':'calm piano')).join('');await sleep(2500);w.__sc=0;return [w,c]}
const H='ytf-keyword-hidden';
(async()=>{let bad=0;const chk=(name,ok,det)=>{console.log((ok?'OK  ':'RED ')+name+' '+det);if(!ok)bad++};
 {const [w,c]=await feed(20);const d=w.document,cs=[...c.children];const vis=cs[1],hid=cs[0];
  const swap=(card,txt)=>{const h3=card.querySelector('h3');const old=h3.firstChild;h3.removeChild(old);h3.appendChild(d.createTextNode(txt))};
  swap(vis,'skibidi new');swap(hid,'calm again');await sleep(1200);
  chk('C1 text node REPLACED with blocked word -> hidden',vis.classList.contains(H),'hidden='+vis.classList.contains(H));
  chk('C2 text node REPLACED with clean text -> shown',!hid.classList.contains(H),'hidden='+hid.classList.contains(H));w.close()}
 {const [w,c]=await feed(400);const card0=c.children[3];card0.appendChild(w.document.createComment('x'));await sleep(1200);
  chk('D comment appended inside a card: scanCard calls',w.__sc===0,w.__sc+' (want 0)');w.close()}
 {const [w,c]=await feed(1000);const d=w.document;for(let i=0;i<40;i++){const t=d.createElement('template');t.innerHTML=card(7000+i,i%2?'skibidi x':'calm y');c.appendChild(t.content.firstElementChild)}await sleep(2500);
  const nh=[...c.children].slice(1000).filter(e=>e.classList.contains(H)).length;
  chk('E 40 single appends into 1000 feed: scanCard calls',w.__sc<=100,w.__sc+' (want <=100); new blocked hidden '+nh+'/20');if(nh!==20)bad++;w.close()}
 console.log('tree '+sha+(bad?' RED '+bad:' GREEN'));process.exit(bad?1:0)})();
