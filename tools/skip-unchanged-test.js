/* skip-unchanged pins (jsdom stand-in). Usage: NODE_PATH=<jsdom> node tools/skip-unchanged-test.js [repo dir=..]
   Prints one line per scenario: "<name> hidden=<sha> scanCard=<n>". Differential: the hidden-set sha of every pin must be the same on base and patched (compare outputs of two trees); P6 also asserts the count.
   P1 retitle in place in the same tick as the sweep. P2 navigate to library and back (ownCtx flips). P4 recycle: same tag retitled and retagged (card swapped for another tag). P5 nested wrapper/child: child retitled, wrapper must be re-judged.
   P6 continuation: 200 cards appended (4 x 50) to 1000, then a global sweep: scanCard must be <= 300 (RED on base: 1200+). */
const fs=require('fs'),path=require('path'),crypto=require('crypto');const {JSDOM}=require('jsdom');
const root=path.resolve(process.argv[2]||path.join(__dirname,'..'));
let src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters/filters.json'),'utf8')).selectors);
const a='function scanCard(el) {';if(src.split(a).length!==2){console.log('FAIL anchor');process.exit(2)}src=src.replace(a,a+' window.__sc=(window.__sc||0)+1;');
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const card=(i,t)=>'<ytm-video-with-context-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a><ytm-badge-and-byline-renderer><span>Channel '+(i%40)+'</span></ytm-badge-and-byline-renderer></ytm-video-with-context-renderer>';
const nested=(i,t)=>'<ytm-rich-item-renderer><ytm-compact-video-renderer><a href="/watch?v=v'+i+'"><h3>'+t+' '+i+'</h3></a></ytm-compact-video-renderer></ytm-rich-item-renderer>';
async function mk(html,cfg,url,S){S=S||src;const w=new JSDOM('<!doctype html><html lang="en"><body><div id="c">'+html+'</div></body></html>',{url:url||'https://m.youtube.com/',runScripts:'outside-only',pretendToBeVisual:true}).window;w.__sc=0;
 w.eval(S.replace('__YTF_SELECTORS__',()=>sel).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({keywords:['skibidi'],hideChannels:[],showKeywords:[],showChannels:[]},cfg))));await sleep(2000);return w}
const hid=w=>{const p=e=>{const r=[];for(;e&&e.parentElement;e=e.parentElement)r.push(e.tagName+Array.prototype.indexOf.call(e.parentElement.children,e));return r.join('<')};return crypto.createHash('sha1').update([...w.document.querySelectorAll('.ytf-keyword-hidden')].map(p).sort().join('|')).digest('hex').slice(0,10)+'/'+w.document.querySelectorAll('.ytf-keyword-hidden').length};
const sweep=w=>w.dispatchEvent(new w.Event('yt-page-data-updated'));
const out=[];const line=(n,w,x)=>{const s=n+' hidden='+hid(w)+' scanCard='+w.__sc+(x?' '+x:'');console.log(s);out.push(s)};
(async()=>{
 const base=Array.from({length:50},(_,i)=>card(i,i%5==0?'skibidi toilet':'calm piano')).join('');
 let w=await mk(base,{});w.__sc=0;const h=w.document.querySelectorAll('h3');
 h[1].firstChild.data='skibidi again 1';sweep(w);h[0].firstChild.data='calm now 0';sweep(w);await sleep(1200);line('P1 retitle same tick as sweep',w);w.close();
 w=await mk(base,{hidePlaylist:true});const hrefs=w.document.querySelectorAll('a');w.__sc=0;
 w.history.pushState({},'','/feed/library');w.dispatchEvent(new w.Event('yt-navigate-finish'));await sleep(1200);const l1=hid(w);w.history.pushState({},'','/');w.dispatchEvent(new w.Event('yt-navigate-finish'));await sleep(1200);line('P2 library and back',w,'lib='+l1);w.close();
 w=await mk(base,{});w.__sc=0;const cs=w.document.querySelectorAll('ytm-video-with-context-renderer');
 cs[1].querySelector('h3').firstChild.data='skibidi recycled';sweep(w);const rep=w.document.createElement('ytm-compact-video-renderer');rep.innerHTML='<a href="/watch?v=zz"><h3>skibidi swapped tag</h3></a>';cs[2].replaceWith(rep);sweep(w);await sleep(1200);line('P4 recycle same tag + retag',w);w.close();
 w=await mk(Array.from({length:20},(_,i)=>nested(i,'calm piano')).join(''),{});w.__sc=0;w.document.querySelectorAll('h3')[3].firstChild.data='skibidi in child';sweep(w);await sleep(1200);line('P5 nested child retitled',w);w.close();
 w=await mk(Array.from({length:1000},(_,i)=>card(i,i%10==0?'skibidi toilet':'calm piano')).join(''),{});w.__sc=0;
 for(let k=0;k<4;k++){w.document.getElementById('c').insertAdjacentHTML('beforeend',Array.from({length:50},(_,i)=>card(5000+k*50+i,i%10==0?'skibidi toilet':'calm piano')).join(''));await sleep(150)}
 sweep(w);await sleep(2500);line('P6 continuation 4x50 onto 1000',w);const n6=w.__sc;w.close();
 w=await mk(Array.from({length:1000},(_,i)=>card(i,i%10==0?'skibidi toilet':'calm piano')).join(''),{});w.__sc=0;
 w.document.getElementById('c').insertAdjacentHTML('beforeend',Array.from({length:200},(_,i)=>card(5000+i,i%10==0?'skibidi toilet':'calm piano')).join(''));sweep(w);await sleep(2500);line('P6b continuation 1x200 (observer >150 branch rescans the parent: not this lane)',w);w.close();
 /* P7: the observer flush is switched off (a dropped flush), so ONLY the sweep can catch an in-place retitle: invalidation (voidMarks / takeRecords at sweep start) is what makes it right. A mutant without it must go red here. */
 w=await mk(base,{},null,src.replace('function flushDirty() {','function flushDirty() { return;'));const h7=w.document.querySelectorAll('h3');h7[1].firstChild.data='skibidi 1';h7[3].firstChild.data='skibidi 3';sweep(w);await sleep(800);line('P7 sweep-only retitle x2',w);const n7=w.document.querySelectorAll('.ytf-keyword-hidden').length;w.close();
 const ok7=n7===12;console.log((ok7?'PASS':'RED')+' P7 hidden '+n7+' (want 12)');
 const ok=n6<=300&&ok7;console.log((ok?'PASS':'RED')+' P6 scanCard '+n6+' (want <= 300)');process.exit(ok?0:1)})();
