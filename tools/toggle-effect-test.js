/* Effect pins for the toggles: config -> <html> class (injection.js) -> display:none (injection.css), and the JS-only toggles.
   SYNTH DOM: the element for each CSS toggle is built from the toggle's own first simple selector, so this pins the path
   (flag name -> class -> rule), not that YouTube still ships that element (see docs/SELECTOR-AUDIT.md). */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const FLAGS={};for(const m of src.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+): '([\w-]+)'/g))FLAGS[m[1]]=m[2];
const base={hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[],showKeywords:[],showOnChannels:true};
const URLS={home:'/',subscriptions:'/feed/subscriptions',explore:'/feed/explore',other:'/watch?v=abcdefghijk'};
const wait=ms=>new Promise(r=>setTimeout(r,ms));
function splitSel(s){const out=[];let cur='',d=0;for(const ch of s.trim()){if(ch==='['||ch==='(')d++;if(ch===']'||ch===')')d--;if(/\s/.test(ch)&&d===0){if(cur)out.push(cur);cur=''}else cur+=ch}if(cur)out.push(cur);return out}
function parseCompound(c){const r={tag:'div',id:null,cls:[],attrs:[]};let m=c.match(/^[a-z][\w-]*/i);if(m){r.tag=m[0];c=c.slice(m[0].length)}
 while(c){let x;if((x=c.match(/^#([\w-]+)/))){r.id=x[1]}else if((x=c.match(/^\.([\w-]+)/))){r.cls.push(x[1])}else if((x=c.match(/^\[([\w-]+)(?:([*^$]?=)"([^"]*)")?\]/))){r.attrs.push([x[1],x[3]===undefined?'':x[3]])}else return null;c=c.slice(x[0].length)}return r}
function ruleSelectors(cls){const out=[];const body=css.replace(/\/\*[\s\S]*?\*\//g,'');const re=/([^{}]+)\{[^{}]*\}/g;let m;while((m=re.exec(body))){for(const s of m[1].split(',')){const t=s.trim();if(t.startsWith('html.'+cls)&&!/[>+~:]/.test(t.replace(/\[[^\]]*\]/g,'')))out.push(t)}}return out}
function build(selector){const parts=splitSel(selector);const h=parseCompound(parts[0].replace(/^html/,''));if(!h)return null;const chain=parts.slice(1).map(parseCompound);if(chain.some(x=>!x))return null;if(!chain.length)return null;
 let html='',close='';for(const c of chain){html+='<'+c.tag+(c.id?' id="'+c.id+'"':'')+(c.cls.length?' class="'+c.cls.join(' ')+'"':'')+c.attrs.map(a=>' '+a[0]+'="'+a[1]+'"').join('')+'>';close='</'+c.tag+'>'+close}
 return {html:html+'x'+close,tail:chain[chain.length-1],htmlAttrs:h.attrs}}
function mk(body,cfg,url){const dom=new JSDOM('<body>'+body+'</body>',{url:'https://m.youtube.com'+(url||'/'),runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 const s=dom.window.document.createElement('style');s.textContent=css;dom.window.document.head.appendChild(s);
 dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({},base,cfg))));return dom}
let bad=0,n=0;const t=(name,v)=>{n++;console.log((v?'PASS ':'FAIL ')+name);if(!v)bad++};
(async()=>{
 for(const [field,cls] of Object.entries(FLAGS)){
  const rules=ruleSelectors(cls);let built=null;for(const r of rules){built=build(r);if(built)break}
  if(!built){console.log('JS-ONLY '+field+' ('+cls+'): no simple CSS rule (JS-only toggle, pinned below)');continue}
  const pg=(built.htmlAttrs.find(a=>a[0]==='data-ytf-page')||[0,'other'])[1];const url=URLS[pg]||'/';
  const on=mk(built.html,{[field]:true},url),off=mk(built.html,{[field]:false},url);await wait(150);
  const sty=(d)=>{const el=d.window.document.querySelector(built.tail.id?'#'+built.tail.id:built.tail.tag);return d.window.getComputedStyle(el).display};
  t(field+' on: element built from its own rule is display:none',sty(on)==='none');t(field+' off: same element is shown',sty(off)!=='none')}
 /* JS-only toggles */
 {const body='<ytm-comment-thread-renderer id="c1"><div class="comment-text">zzbad comment</div></ytm-comment-thread-renderer><ytm-comment-thread-renderer id="c2"><div class="comment-text">fine</div></ytm-comment-thread-renderer>';
  const on=mk(body,{filterComments:true,keywords:['zzbad']},'/watch?v=abcdefghijk'),off=mk(body,{filterComments:false,keywords:['zzbad']},'/watch?v=abcdefghijk');await wait(400);
  const h=(d,i)=>d.window.document.getElementById(i).classList.contains('ytf-keyword-hidden');
  t('filterComments on: matching comment hidden, other stays',h(on,'c1')&&!h(on,'c2'));t('filterComments off: nothing hidden',!h(off,'c1'))}
 {const body='<ytd-guide-section-renderer id="g"><div id="guide-section-title">More from YouTube</div></ytd-guide-section-renderer>';
  const on=mk(body,{hideMoreFromYouTube:true},'/'),off=mk(body,{hideMoreFromYouTube:false},'/');await wait(400);
  t('hideMoreFromYouTube on: the guide section is hidden',on.window.document.getElementById('g').style.display==='none'||on.window.getComputedStyle(on.window.document.getElementById('g')).display==='none');
  t('hideMoreFromYouTube off: shown',off.window.getComputedStyle(off.window.document.getElementById('g')).display!=='none')}
 {const mkA=(on)=>{const dom=new JSDOM('<body><button class="ytp-autonav-toggle-button" aria-checked="true"></button></body>',{url:'https://m.youtube.com/watch?v=abcdefghijk',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});let c=0;dom.window.document.querySelector('button').addEventListener('click',()=>{c++;});
    dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({},base,{disableAutoplay:on}))));return {dom,get c(){return c}}};
  const a=mkA(true),b=mkA(false);await wait(1500);t('disableAutoplay on: autonav switch clicked',a.c>=1);t('disableAutoplay off: not clicked',b.c===0)}
 console.log(bad?`FAIL toggle-effect ${bad}/${n}`:`PASS toggle-effect ${n}`);process.exit(bad?1:0);})();
