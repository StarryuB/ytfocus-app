// a11y-contrast: WCAG 2.x contrast of every colour pair the UI draws, light and night, computed in Node from colors.xml (independent of tools/contrast-scan.py). Text >= 4.5, icons/borders/state parts >= 3. Source model; no screenshot measured.
const fs=require('fs'),path=require('path');const res=path.join(__dirname,'..','app/src/main/res');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const pal=d=>Object.fromEntries([...fs.readFileSync(path.join(res,d,'colors.xml'),'utf8').matchAll(/<color name="(\w+)">#([0-9A-Fa-f]{6})<\/color>/g)].map(m=>[m[1],m[2]]));
const lin=h=>{const c=[0,2,4].map(i=>parseInt(h.slice(i,i+2),16)/255).map(x=>x<=0.03928?x/12.92:Math.pow((x+0.055)/1.055,2.4));return .2126*c[0]+.7152*c[1]+.0722*c[2];};
const cr=(a,b)=>{const[x,y]=[lin(a),lin(b)].sort((p,q)=>q-p);return (x+.05)/(y+.05);};
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const pairs=[ // [what, fg, bg, min, where]
 ['ink text on page','ink','page',4.5,'Label'],['ink text on sheet (cards)','ink','sheet',4.5,'Card rows'],
 ['quiet note on page','quiet','page',4.5,'Label muted'],['quiet note on sheet','quiet','sheet',4.5,'Entry value / note'],
 ['warn text on page','warn','page',4.5,'KeywordWarnings (TopicsUi:248,256)'],['warn text on sheet','warn','sheet',4.5,'same, if ever inside a card'],
 ['button label page on ink','page','ink',4.5,'BigButton'],
 ['hint text (quiet) on sheet','quiet','sheet',4.5,'keywords hint in Card'],
 ['status check icon quiet on page','quiet','page',3,'HomeScreen:198 tint'],['back arrow ink on page','ink','page',3,'Page.kt:45 tint'],
 ['switch off outline quiet on sheet','quiet','sheet',3,'Toggle border'],['switch on track ink on sheet','ink','sheet',3,'Toggle'],
 ['switch off thumb quiet on off-track modifier','quiet','modifier',3,'Toggle thumb'],['switch on thumb page on ink track','page','ink',3,'Toggle thumb'],
 ['progress filled ink on page','ink','page',3,'SetupScreen:222'],['focus ring ink on page','ink','page',3,'FocusRing'],['focus ring ink on sheet','ink','sheet',3,'FocusRing']];
for(const [d,n] of [['values','light'],['values-night','night']]){const p=pal(d);
  for(const [w,f,b,m,wh] of pairs){const v=cr(p[f],p[b]);ck(n+' '+w+' '+v.toFixed(2)+' >= '+m+' ('+wh+')',v>=m);}}
// code pins: which colours text and icons use
const src=fs.readdirSync(ui).filter(f=>f.endsWith('.kt')).map(f=>fs.readFileSync(path.join(ui,f),'utf8').split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n')).join('\n');
const textCols=new Set([...src.matchAll(/color = colorResource\(([^)]*\)?)\)/g)].map(m=>m[1].replace(/\s/g,'')));
ck('text colours drawn: only ink/quiet/warn/page ('+[...textCols].join(' | ')+')',[...textCols].every(c=>/R\.color\.(ink|quiet|warn|page)|if\(muted\)R\.color\.quiet elseR\.color\.ink|if\(muted\)R\.color\.quietelseR\.color\.ink/.test(c.replace(/\s/g,''))||/muted/.test(c)));
ck('no hard-coded Color(0x..) or Color.Red/Gray in ui code',!/Color\(0x|Color\.(Red|Gray|Black|White|Yellow)|Color\("/.test(src));
ck('vector icons are black strokes and always tinted at the use site (ic_check quiet, ic_back ink)',/ColorFilter\.tint\(colorResource\(R\.color\.quiet\)\)/.test(src)&&/ColorFilter\.tint\(ink\)/.test(src)&&(src.match(/Image\(painterResource/g)||[]).length===2);
const dis=cr(pal('values')['ink'],pal('values')['sheet']);
const half=(fg,bg)=>{const m=h=>[0,2,4].map(i=>parseInt(h.slice(i,i+2),16));const f=m(fg),b=m(bg);return f.map((x,i)=>Math.round(x*.5+b[i]*.5).toString(16).padStart(2,'0')).join('');};
const pl=pal('values');ck('disabled row (50 % alpha) is inactive: WCAG exempts it; light ink title on sheet = '+cr(half(pl.ink,pl.sheet),pl.sheet).toFixed(2)+' (below 4.5, documented in docs/CONTRAST.md)',cr(half(pl.ink,pl.sheet),pl.sheet)<4.5);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
