// In-page text colours (injection.js): WCAG 2.x contrast on the YouTube page backgrounds, light (#fff), dark (#0f0f0f) and Android force-dark.
// Force-dark model (an estimate, fitted to ONE Rig reading: text #909090 was drawn as #777777, 4.28:1 on #0f0f0f): the text lightness is inverted, 255 - v, plus 0..16.
// The filtering hint picks its colour from the page theme (hintColor reads the computed background luminance): #606060 light, #aaaaaa dark.
// Every text colour is pinned, inline "color:#hex" styles AND colours returned as strings (the old scan read only inline styles, so the hint colours slipped in unseen).
const fs=require('fs'),path=require('path');
const src=fs.readFileSync(path.join(__dirname,'..','app/src/main/assets/injection.js'),'utf8');
const lin=h=>{const c=[0,2,4].map(i=>parseInt(h.slice(i,i+2),16)/255).map(x=>x<=0.03928?x/12.92:Math.pow((x+0.055)/1.055,2.4));return .2126*c[0]+.7152*c[1]+.0722*c[2];};
const cr=(a,b)=>{const[x,y]=[lin(a),lin(b)].sort((p,q)=>q-p);return (x+.05)/(y+.05);};
const fd=(c,off)=>{const v=parseInt(c.slice(0,2),16);const w=Math.max(0,Math.min(255,255-v+off));const h=w.toString(16).padStart(2,'0');return h+h+h;};
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const W='ffffff',D='0f0f0f';
// every text colour the script draws: inline style form (color:#rrggbb) plus string-literal form ('#rrggbb' in a return), not background, not fill
const inline=[...src.matchAll(/[;'"]color:\s*#([0-9a-fA-F]{6})\b/g)].map(m=>m[1].toLowerCase());
const returned=[...src.matchAll(/return[^;]*?'#([0-9a-fA-F]{6})'/g)].map(m=>m[1].toLowerCase());
const used=[...new Set([...inline,...returned])].sort();
ck('text colours drawn by injection.js: exactly 0f0f0f, 606060, aaaaaa ('+used.join(' ')+'); a new colour needs a row here',JSON.stringify(used)==JSON.stringify(['0f0f0f','606060','aaaaaa']));
// the filtering hint picks by theme, on the create path (cssText) and on the update path (style.color), so a theme flip while the hint is up recolours it
ck('the filtering hint is theme-aware: dark page #aaaaaa, light page #606060',/return dark \? '#aaaaaa' : '#606060'/.test(src));
const hintFn=/function filteringHint[\s\S]*?\n  \}/.exec(src);
ck('the hint calls hintColor() when created and when updated',!!hintFn&&/color:' \+ hintColor\(\) \+ ';/.test(hintFn[0])&&/h\.style\.color = hintColor\(\);/.test(hintFn[0]));
const r=(c,b)=>cr(c,b);
ck('#606060 on white = '+r('606060',W).toFixed(2)+' >= 4.5 (hint on a light page; notice detail line on the notice white)',r('606060',W)>=4.5);
ck('#aaaaaa on #0f0f0f = '+r('aaaaaa',D).toFixed(2)+' >= 4.5 (hint on a dark page)',r('aaaaaa',D)>=4.5);
const fdr=[0,8,16].map(o=>r(fd('606060',o),D));
ck('#606060 under force-dark (model, offsets 0/8/16): '+fdr.map(x=>x.toFixed(2)).join(' / ')+' >= 4.5 (a light page force-darkened keeps the light pick readable)',fdr.every(x=>x>=4.5));
ck('#0f0f0f on white = '+r('0f0f0f',W).toFixed(2)+' >= 4.5 (notice title on the notice white)',r('0f0f0f',W)>=4.5);
ck('the blocked notice has its own white background (#606060 and #0f0f0f text on it pass)',/ytf-blocked-notice[\s\S]{0,400}?background:#fff/.test(src));
// no single grey reaches 4.5 on both #fff and #0f0f0f, which is why the hint picks by theme
let best=0,bv=0;for(let v=0;v<256;v++){const h=v.toString(16).padStart(2,'0').repeat(3);const m=Math.min(r(h,W),r(h,D));if(m>best){best=m;bv=v;}}
ck('no single grey passes on both light and dark: best #'+bv.toString(16)+' gives '+best.toFixed(2)+' < 4.5',best<4.5);
// the blocked-video icon (SVG): fill and stroke are non-text parts, minimum 3:1. The play triangle at 45% opacity over the same fill is decorative.
const fills=[...new Set([...src.matchAll(/fill="#([0-9a-fA-F]{6})"/g)].map(m=>m[1].toLowerCase()))].sort();
ck('icon fill colours: exactly 909090 ('+fills.join(' ')+')',JSON.stringify(fills)===JSON.stringify(['909090']));
ck('icon fill #909090 on white '+r('909090',W).toFixed(2)+' >= 3 (icon, non-text)',r('909090',W)>=3);
ck('icon fill #909090 on #0f0f0f '+r('909090',D).toFixed(2)+' >= 3',r('909090',D)>=3);
const fdi=[0,8,16].map(o=>r(fd('909090',o),D));
ck('icon fill under force-dark (model, offsets 0/8/16): '+fdi.map(x=>x.toFixed(2)).join(' / ')+' >= 3',fdi.every(x=>x>=3));
const strokes=[...new Set([...src.matchAll(/stroke="#([0-9a-fA-F]{3,6})"/g)].map(m=>m[1].toLowerCase()))].sort();
ck('icon stroke colours: exactly fff ('+strokes.join(' ')+')',JSON.stringify(strokes)===JSON.stringify(['fff']));
ck('icon stroke #fff on the #909090 fill '+r('ffffff','909090').toFixed(2)+' >= 3',r('ffffff','909090')>=3);
ck('checks can fail',!/return dark \? '#aaaaaa' : '#606060'/.test("return '#606060';")&&JSON.stringify(['0f0f0f','606060'])!==JSON.stringify(['0f0f0f','606060','aaaaaa']));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
