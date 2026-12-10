/* RED test (jsdom stand-in): mutation that cannot add a card must not rescan the whole feed. Usage: NODE_PATH=<jsdom> node tools/observer-rescan-test.js <git-rev>
   A: feed of 400 cards, append one text node + one comment node -> scanCard calls after settle must be 0.
   B: feed of 1000 cards, add 200 new cards in one insertAdjacentHTML (>150 branch) -> scanCard calls must be <= 2*200 (new cards, with slack for ancestors), not 1200. */
const path=require('path'),cp=require('child_process');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..'),rev=process.argv[2]||'HEAD';   /* no argument (run-parity, run-node-tests --all): judge the checked-out tree */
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
(async()=>{let bad=0;
 {const [w,c]=await feed(400);c.appendChild(w.document.createTextNode('x'));c.appendChild(w.document.createComment('y'));await sleep(1500);
  const n=w.__sc;console.log('A text+comment appended to 400-card feed: scanCard calls',n,n===0?'OK':'RED (want 0)');if(n!==0)bad++;w.close()}
 {const [w,c]=await feed(1000);c.insertAdjacentHTML('beforeend',Array.from({length:200},(_,i)=>card(5000+i,'calm piano')).join(''));await sleep(2500);
  const n=w.__sc;console.log('B 200 new cards in one insert into 1000-card feed: scanCard calls',n,n<=400?'OK':'RED (want <=400)');if(n>400)bad++;w.close()}
 console.log('tree '+sha+(bad?' RED':' GREEN'));process.exit(bad?1:0)})();
