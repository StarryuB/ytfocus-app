// A blocked video must show "Video unavailable", never a blank page, on a page that enforces Trusted Types.
// m.youtube.com enforces Trusted Types (verified 2026-12-12 on mobile YouTube: window.trustedTypes present, policy present).
// showUnavailable() built its icon with icon.innerHTML, which throws there:
//   "Failed to set the 'innerHTML' property on 'Element': This document requires 'TrustedHTML' assignment."
// The throw landed AFTER html.ytf-blocked was set (that class hides every body child except #ytf-unavailable) and BEFORE
// the overlay was appended, so the page went blank: body had 121 children, 0 visible, #ytf-unavailable absent.
// sweep() also ran unwrapped, so one throw skipped every stage after it and nothing was logged.
// Run: node tools/tt-overlay-test.js
const fs=require('fs'),path=require('path');
const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const root=path.join(__dirname,'..');
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const sel=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
const TT_MSG="Failed to set the 'innerHTML' property on 'Element': This document requires 'TrustedHTML' assignment.";

function page(opts){
  const o=opts||{};
  const dom=new JSDOM('<!doctype html><html><head><title>asmr rain sounds - YouTube</title></head><body><div id="page1">watch page</div><div id="page2">related</div></body></html>',
    {url:'https://m.youtube.com/watch?v=abc',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window,d=w.document;
  const errs=[];w.console.error=function(){errs.push([].slice.call(arguments).join(' '));};
  if(o.trustedTypes){ /* what Trusted Types does to a plain innerHTML write */
    const desc=Object.getOwnPropertyDescriptor(w.Element.prototype,'innerHTML');
    Object.defineProperty(w.Element.prototype,'innerHTML',{configurable:true,get:desc&&desc.get,
      set:function(){throw new TypeError(TT_MSG);}});
  }
  if(o.noSvg){ w.document.createElementNS=function(){throw new Error('createElementNS failed'); }; }
  let thrown=null;
  try{
    w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(sel)).replace('__YTF_CONFIG__',JSON.stringify({keywords:['asmr'],hideChannels:[],showKeywords:[],showChannels:[]})));
  }catch(e){thrown=String(e);}
  return {w,d,errs,thrown,dom};
}

(async()=>{
  /* 1. Trusted Types on, video blocked by keyword: overlay is there and the page is hidden behind it */
  const t=page({trustedTypes:true});
  await sleep(900);
  const ov=t.d.getElementById('ytf-unavailable');
  check('Trusted Types on: injection does not throw', !t.thrown, t.thrown||'');
  check('Trusted Types on: #ytf-unavailable exists', !!ov);
  check('Trusted Types on: page hidden behind the overlay', t.d.documentElement.classList.contains('ytf-blocked'));
  check('Trusted Types on: overlay has the icon svg', !!ov && !!ov.querySelector('svg') && ov.querySelectorAll('path').length===3,
    ov?('paths='+ov.querySelectorAll('path').length):'no overlay');
  check('Trusted Types on: overlay carries the title text', !!ov && /unavailable|khả dụng/i.test(ov.textContent||''),
    ov?(ov.textContent||'').slice(0,60):'');
  t.dom.window.close();

  /* 2. a failure while BUILDING the overlay must leave the page visible, not blank (class is set after the append) */
  const f=page({noSvg:true});
  await sleep(900);
  check('build failure: page is NOT hidden', !f.d.documentElement.classList.contains('ytf-blocked'));
  check('build failure: no half-built overlay left behind', !f.d.getElementById('ytf-unavailable'));
  check('build failure: the error is logged, not swallowed', f.errs.some(s=>s.indexOf('[ytf] sweep error')!==-1),
    f.errs.length?f.errs[0].slice(0,80):'nothing logged');
  f.dom.window.close();

  /* 3. source scan: YouTube enforces Trusted Types, so these APIs are a time bomb anywhere in the injected script */
  const noComments=src.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').map(l=>l.replace(/^\s*\/\/.*$/,'')).join('\n');
  const banned=[/\.innerHTML\s*=/,/\.outerHTML\s*=/,/\.insertAdjacentHTML\s*\(/,/document\.write(ln)?\s*\(/];
  const hits=noComments.split('\n').map((l,i)=>[i+1,l]).filter(([,l])=>banned.some(r=>r.test(l)));
  check('injection.js writes no HTML markup (innerHTML/outerHTML/insertAdjacentHTML/document.write)', hits.length===0,
    hits.length?hits.map(([n,l])=>n+': '+l.trim().slice(0,70)).join(' | '):'');
  /* the sweep itself must be wrapped and must log */
  check('sweep() is wrapped in try/catch that logs', /function sweep\(\) \{\s*try \{\s*sweepStages\(\);/.test(src) && /console\.error\('\[ytf\] sweep error/.test(src));

  console.log(fails?'FAIL '+fails:'OK');
  process.exit(fails?1:0);
})().catch(e=>{console.error('FAIL harness',e);process.exit(1);});
