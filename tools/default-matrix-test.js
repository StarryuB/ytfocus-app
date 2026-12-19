/* (helpers copied from toggle-effect-test.js) Effect pins for the toggles: config -> <html> class (injection.js) -> display:none (injection.css), and the JS-only toggles.
   SYNTH DOM: the element for each CSS toggle is built from the toggle's own first simple selector, so this pins the path
   (flag name -> class -> rule), not that YouTube still ships that element (see docs/SELECTOR-AUDIT.md). */
const fs=require('fs'),path=require('path');const {JSDOM,VirtualConsole}=require('jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors);
const FLAGS={};for(const m of src.match(/var FLAGS = \{([\s\S]*?)\};/)[1].matchAll(/(\w+): '([\w-]+)'/g))FLAGS[m[1]]=m[2];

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

/* default-matrix: the DEFAULT Config (parsed from FilterConfig.kt, not hand-typed) drives every default-on toggle: with no field set, the element is hidden / the action happens; with only that toggle switched off, it is not.
   toggle-effect-test.js sets each field explicitly; this one proves the shipped default itself does the work. SYNTH DOM built from each toggle's own CSS rule (the path default -> class -> rule), not proof that YouTube still ships the element. */
const K=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt'),'utf8');
const DEF={};for(const m of K.match(/data class Config\(([\s\S]*?)\n\) \{/)[1].matchAll(/val (\w+): Boolean = (true|false)/g))DEF[m[1]]=m[2]==='true';
DEF.keywords=[];DEF.hideChannels=[];DEF.showKeywords=[];DEF.showChannels=[];
const ON=Object.keys(DEF).filter(k=>DEF[k]===true);
function mk2(body,cfg,url){const dom=new JSDOM('<body>'+body+'</body>',{url:'https://m.youtube.com'+(url||'/'),runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
 const s=dom.window.document.createElement('style');s.textContent=css;dom.window.document.head.appendChild(s);
 dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));return dom}
let bad=0,n=0;const t=(name,v)=>{n++;console.log((v?'PASS ':'FAIL ')+name);if(!v)bad++};
(async()=>{
 t('scan: 22 toggles default on ('+ON.length+')',ON.length===22);
 const covered=[];
 for(const field of ON){
  if(FLAGS[field]){const cls=FLAGS[field];const rules=ruleSelectors(cls);let built=null;for(const r of rules){built=build(r);if(built)break}
   if(!built){t(field+': a simple CSS rule to build the element from exists',false);continue}
   const pg=(built.htmlAttrs.find(a=>a[0]==='data-ytf-page')||[0,'other'])[1];const url=URLS[pg]||'/';
   const d1=mk2(built.html,DEF,url),d2=mk2(built.html,Object.assign({},DEF,{[field]:false}),url);await wait(150);
   const sty=d=>{const el=d.window.document.querySelector(built.tail.id?'#'+built.tail.id:built.tail.tag);return d.window.getComputedStyle(el).display};
   t(field+': default config hides the element ('+cls+')',sty(d1)==='none');t(field+': only this toggle off, the element is shown',sty(d2)!=='none');covered.push(field)}
 }
 {const mkA=on=>{let c=0;const dom=new JSDOM('<body><button class="ytp-autonav-toggle-button" aria-checked="true"></button></body>',{url:'https://m.youtube.com/watch?v=abcdefghijk',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
    dom.window.document.querySelector('button').addEventListener('click',()=>{c++});
    dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(Object.assign({},DEF,{disableAutoplay:on}))));return ()=>c};
  const a=mkA(true),b=mkA(false);await wait(1500);t('disableAutoplay: default config clicks the autonav switch',a()>=1);t('disableAutoplay: only this toggle off, not clicked',b()===0);covered.push('disableAutoplay')}
 {const body='<ytd-guide-section-renderer id="g"><div id="guide-section-title">More from YouTube</div></ytd-guide-section-renderer>';
  const on=mk2(body,DEF,'/'),off=mk2(body,Object.assign({},DEF,{hideMoreFromYouTube:false}),'/');await wait(400);
  const hid=d=>d.window.document.getElementById('g').style.display==='none'||d.window.getComputedStyle(d.window.document.getElementById('g')).display==='none';
  t('hideMoreFromYouTube: default config hides the guide section (JS, desktop DOM)',hid(on));t('hideMoreFromYouTube: only this toggle off, shown',!hid(off));covered.push('hideMoreFromYouTube')}
 {const zlib=require('zlib');
  const chHtml=zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/channel-videos.html.gz'))).toString();
  const CARDS='ytd-rich-item-renderer, ytd-grid-video-renderer, ytm-rich-item-renderer, ytd-video-renderer, ytm-video-with-context-renderer';
  const chRun=async cfg=>{const dom=new JSDOM(chHtml,{url:'https://www.youtube.com/@BlenderOfficial/videos',runScripts:'outside-only',pretendToBeVisual:true,virtualConsole:new VirtualConsole()});
   dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify(cfg)));
   dom.window.dispatchEvent(new dom.window.Event('yt-page-data-updated'));
   dom.window.document.body.appendChild(dom.window.document.createElement('div'));
   await wait(1500);
   const cards=[...dom.window.document.querySelectorAll(CARDS)];
   return {n:cards.length,hidden:cards.filter(c=>c.classList.contains('ytf-keyword-hidden')).length}};
  const showOnly=Object.assign({},DEF,{showKeywords:['zzzzznotathing']});
  const chOn=await chRun(showOnly),chOff=await chRun(Object.assign({},showOnly,{showOnChannels:false}));
  t('showOnChannels: default config hides the channel page ('+chOn.hidden+'/'+chOn.n+')',chOn.n>0&&chOn.hidden===chOn.n);
  t('showOnChannels: only this toggle off, the channel page is untouched ('+chOff.hidden+'/'+chOff.n+')',chOff.n>0&&chOff.hidden===0);covered.push('showOnChannels')}
 const missing=ON.filter(f=>!covered.includes(f));t('every default-on toggle is covered ('+covered.length+'/'+ON.length+'); missing: '+missing.join(','),missing.length===0);
 console.log(bad?`FAIL default-matrix ${bad}/${n}`:`PASS default-matrix ${n}`);process.exit(bad?1:0);})();
