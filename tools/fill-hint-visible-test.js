// "Filtering..." hint must be VISIBLE: inside the viewport, above the fixed bottom nav (not under it), and readable (contrast >= 4.5:1 on light and dark pages).
// Rig measurement (Cromite, 504px viewport): spacer is appended last, hint sat at y=469 under the nav (y 448-505), then at y=688 off screen; #777 on #0f0f0f = 4.28, #909090 on #fff = 3.19.
// jsdom has no layout: nav rect is stubbed (top 448, height 57). Usage: node tools/fill-hint-visible-test.js [injection.js]
const fs=require('fs'),path=require('path');const {JSDOM}=require('jsdom');
const src=fs.readFileSync(process.argv[2]||path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(path.join(__dirname,'..','filters','filters.json'),'utf8')).selectors);
const code=src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({keywords:['zzqx']}));
const VH=504,NAVTOP=448;
function lum(c){const m=c.match(/#([0-9a-f]{6})|#([0-9a-f]{3})\b|rgb\((\d+),\s*(\d+),\s*(\d+)\)/i);let r,g,b;if(m[1]){r=parseInt(m[1].slice(0,2),16);g=parseInt(m[1].slice(2,4),16);b=parseInt(m[1].slice(4),16)}else if(m[2]){r=parseInt(m[2][0]+m[2][0],16);g=parseInt(m[2][1]+m[2][1],16);b=parseInt(m[2][2]+m[2][2],16)}else{r=+m[3];g=+m[4];b=+m[5]}
  const f=v=>{v/=255;return v<=0.03928?v/12.92:Math.pow((v+0.055)/1.055,2.4)};return 0.2126*f(r)+0.7152*f(g)+0.0722*f(b)}
const contrast=(a,b)=>{const x=lum(a),y=lum(b);return (Math.max(x,y)+0.05)/(Math.min(x,y)+0.05)};
async function mk(bg){
  const dom=new JSDOM('<!doctype html><html lang="en"><body style="background-color:'+bg+'"><div id="c"></div><ytm-pivot-bar-renderer></ytm-pivot-bar-renderer></body></html>',{url:'https://m.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
  const w=dom.window;let now=0,seq=0;const q=[];
  w.setTimeout=(f,ms)=>{const id=++seq;q.push({id,t:now+(ms||0),f});return id};w.requestAnimationFrame=fn=>w.setTimeout(()=>fn(now),16);w.clearTimeout=id=>{const i=q.findIndex(x=>x.id===id);if(i>=0)q.splice(i,1)};
  Object.defineProperty(w,'innerHeight',{value:VH});
  w.document.querySelector('ytm-pivot-bar-renderer').getBoundingClientRect=()=>({top:NAVTOP,bottom:NAVTOP+57,height:57,left:0,right:360,width:360});
  let cards=0;const add=t=>{const e=w.document.createElement('ytm-video-with-context-renderer');e.innerHTML='<h3>'+t+' '+(++cards)+'</h3>';w.document.getElementById('c').appendChild(e)};
  for(let i=0;i<3;i++)add('zzqx video');
  w.eval(code);
  const end=1000;for(;;){q.sort((a,b)=>a.t-b.t);const n=q[0];if(!n||n.t>end)break;now=n.t;q.shift();try{n.f()}catch(e){}await new Promise(r=>setImmediate(r))}
  return w;
}
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
(async()=>{
 for(const [name,bg] of [['dark','#0f0f0f'],['light','#ffffff']]){
  const w=await mk(bg);const h=w.document.getElementById('ytf-filtering');ok(!!h,name+': hint exists');if(!h)continue;
  const cs=h.style;
  ok(cs.position==='fixed',name+': hint is position:fixed (spacer sits below the fold), got '+cs.position);
  const bottom=parseFloat(cs.bottom);ok(bottom>=VH-NAVTOP,name+': hint bottom edge ('+(VH-bottom)+') is at or above the nav top ('+NAVTOP+'), bottom='+cs.bottom);
  ok(parseFloat(cs.top||'NaN')!==0 && !/top:\s*0/.test(cs.cssText),name+': not pinned to the spacer top');
  const hintTop=VH-bottom-40;ok(hintTop>=0,name+': hint stays inside the viewport (top edge ~'+hintTop+')');
  const c=contrast(cs.color,bg);ok(c>=4.5,name+': contrast '+cs.color+' on '+bg+' = '+c.toFixed(2)+' (need >= 4.5)');
  ok(h.textContent==='Filtering…',name+': text unchanged');
 }
 console.log(fail?'FAILED '+fail:'PASS hint visible');process.exit(fail?1:0)})();
