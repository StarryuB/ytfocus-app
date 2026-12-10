const fs=require('fs');const {conn,nav,ev,sleep}=require('./rig-cdp.js');
const css=fs.readFileSync('app/src/main/assets/injection.css','utf8');
const src=fs.readFileSync('app/src/main/assets/injection.js','utf8');
const norm=s=>String(s).normalize('NFKD').replace(/\p{M}+/gu,'').replace(/[đĐ]/g,'d').toLowerCase().replace(/\u00DF/g,'ss').replace(/\u03C2/g,'\u03C3').replace(/[\u2018\u2019\u201B\u2032]/g,"'").replace(/[\u201C\u201D\u201F]/g,'"').replace(/\s+/g,' ').trim();
const wordRe=w=>new RegExp('(^|[^\\p{L}\\p{N}])'+w.replace(/[.*+?^${}()|[\]\\]/g,'\\$&')+'([^\\p{L}\\p{N}]|$)','u');
function oracle(line,hay){const parts=line.split(' !');let raw=parts[0],mode='c';if(raw[0]==='='){mode='w';raw=raw.slice(1)}
  const t=norm(raw),ex=parts.slice(1).map(norm);const h=norm(hay);
  const base=mode==='w'?wordRe(t).test(h):h.includes(t);return base&&!ex.some(x=>h.includes(x))}
const tests=[
 ['basketball highlights','=game'],['basketball highlights','=game !nba'],['basketball highlights','=game !nba !espn'],
 ['bóng đá highlight','=highlights'],['bóng đá highlight','=highlights !viet nam'],['bóng đá highlight','=highlights !việt nam'],
 ['bóng đá highlight','=highlights !ho chi minh'],['bóng đá highlight','=highlights !hồ chí minh'],['bóng đá highlight','highlights !HỒ CHÍ MINH'],
];
(async()=>{const c=await conn();let bad=0;const sets={};
 for(const [q,kw] of tests){
  await c.send('Page.enable');await c.send('Page.bringToFront');await c.send('Page.navigate',{url:'https://m.youtube.com/results?search_query='+encodeURIComponent(q)});
  let n=0;for(let i=0;i<40;i++){await sleep(1000);n=await ev(c,"document.querySelectorAll('ytm-video-with-context-renderer').length")||0;if(n>=15)break}
  await ev(c,`(()=>{const st=document.createElement('style');st.textContent=${JSON.stringify(css)};document.head.appendChild(st)})()`);
  await ev(c,src.replace('__YTF_SELECTORS__',JSON.stringify(JSON.parse(require('fs').readFileSync(require('path').join(__dirname,'..','filters','filters.json'),'utf8')).selectors)).replace('__YTF_CONFIG__',JSON.stringify({keywords:[kw]})));
  await sleep(1500);
  const rows=JSON.parse(await ev(c,`JSON.stringify([...document.querySelectorAll('ytm-video-with-context-renderer')].map(e=>{const t=(e.querySelector('h3,.media-item-headline')||e);const ch=e.querySelector('ytm-badge-and-byline-renderer, .subhead, .ytm-badge-and-byline-item-byline');return {t:t.textContent.trim(),ch:ch?ch.textContent.trim():'',cls:e.classList.contains('ytf-keyword-hidden'),disp:getComputedStyle(e).display}}))`));
  
  let hid=0,mis=[];
  for(const r of rows){const exp=oracle(kw,r.t)||(r.ch&&oracle(kw,r.ch));if(r.cls)hid++;if(!!exp!==r.cls||(r.cls&&r.disp!=='none'))mis.push((exp?'EXP-HIDE ':'EXP-SHOW ')+'cls='+r.cls+' disp='+r.disp+' | '+r.t.slice(0,70)+' | ch='+r.ch.slice(0,40))}
  sets[q+'|'+kw]=rows.filter(r=>r.cls).map(r=>r.t).sort().join('#');
  console.log(`[${q}] kw=${JSON.stringify(kw)} cards=${rows.length} hidden=${hid} mismatches=${mis.length}`);mis.forEach(m=>console.log('   ',m));bad+=mis.length;
 }
 const eq0=(a,b)=>sets['bóng đá highlight|'+a]===sets['bóng đá highlight|'+b];
 //console.log('diacritics-equal viet nam:',eq('=highlights !viet nam','=highlights !việt nam'),'ho chi minh:',eq('=highlights !ho chi minh','=highlights !hồ chí minh'));
 console.log('TOTAL mismatches',bad);c.close();process.exit(0)})();
