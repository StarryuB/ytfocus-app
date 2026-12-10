// Seeded: injection.js anyOf (Aho-Corasick index) vs list.some(kwMatches) on the same corpus. node tools/fuzz/anyof-fuzz.js <repo> [seed] [trials] [lines.json]
const fs=require('fs'), path=require('path');
const root=process.argv[2]||'.', seed0=+(process.argv[3]||1), trials=+(process.argv[4]||3000), linesFile=process.argv[5];
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function onChannelPage');
const E=new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}'+src.slice(a,b)+'; return {parseKw,kwMatches,norm,anyOf};')();
let s=seed0>>>0||1; const rnd=n=>{ s^=s<<13; s>>>=0; s^=s>>>17; s^=s<<5; s>>>=0; return s%n; };
const AT=['a','b','ab','xyz','viet','Việt','Vie\u0323\u0302\u0302t','tie\u0302\u0301ng','đồng','ß','ς','Σ','\u05d0\u05d1','\u0627\u0644','😀','👨‍👩‍👧','🇻🇳','\u200b','\u0301','\u3042\u3099','한국','ก็',' ',' ','  ','\t','!','=','^','-','.',',','1','2','é','e\u0301','ＡＢ','ǆ','ﬁ','\ud800','\udc00','\u2018','"','kw'];
const pick=()=>AT[rnd(AT.length)]; const gen=n=>{let r='';for(let i=0;i<n;i++)r+=pick();return r;};
let lines=[]; if(linesFile) lines=JSON.parse(fs.readFileSync(linesFile,'utf8'));
let fail=0, cmp=0, hits=0; const bad=m=>{ if(++fail<=10) console.log('FAIL '+m); };
for(let t=0;t<trials;t++){
  const nk=1+rnd(rnd(8)===0?200:12), kws=[], raws=[];
  for(let i=0;i<nk;i++){
    let raw; const r=rnd(6);
    if(r===0&&lines.length) raw=lines[rnd(lines.length)]; else if(r===1) raw=['=','^',''][rnd(3)]+gen(1+rnd(4))+(rnd(3)===0?' !'+(rnd(2)?'=':'')+gen(1+rnd(2)):''); else raw=['','','=','^'][rnd(4)]+gen(1+rnd(3));
    const kw=E.parseKw(raw); if(kw){ kws.push(kw); raws.push(raw); } }
  const nt=1+rnd(15);
  for(let j=0;j<nt;j++){
    let title=gen(rnd(12)); if(raws.length&&rnd(2)){ const r=raws[rnd(raws.length)].replace(/^[=^]/,'').split(/\s!/)[0]; title=gen(rnd(3))+r+gen(rnd(3)); if(rnd(3)===0) title=title.normalize('NFD'); }
    const hay=E.norm(title); const exp=kws.some(k=>E.kwMatches(k,hay)); let got;
    try{ got=E.anyOf(kws,hay); }catch(e){ bad('anyOf threw '+e+' '+JSON.stringify(title).slice(0,80)); continue; }
    cmp++; if(exp) hits++;
    if(!!got!==exp) bad('anyOf='+got+' some(kwMatches)='+exp+' title='+JSON.stringify(title).slice(0,100)+' hay='+JSON.stringify(hay).slice(0,100)+' kws='+JSON.stringify(kws.slice(0,6)).slice(0,300)+' n='+kws.length);
    if(kws.length&&rnd(20)===0){ kws.push(kws[rnd(kws.length)]); }   // list grows: the cached index must be rebuilt (n check)
  }
}
console.log('anyof-fuzz seed='+seed0+' compared '+cmp+' (matches '+hits+') fail '+fail);
process.exitCode=fail?1:0;
