/* EN keyword box on the real EN titles: injection.js norm+match (real code) vs the independent oracle of vi-keyword-model.cjs, plus hand-labelled special characters.
   node tests/dom-regression/real-corpus-en-keywords-test.cjs   Exit 1 on any mismatch. Corpus: corpus/en-titles-20261207.tsv */
const fs=require('fs'),path=require('path');
const {build,oracle,ofold}=require(path.join(__dirname,'vi-keyword-model.cjs'));
const rows=fs.readFileSync(path.join(__dirname,'corpus','en-titles-20261207.tsv'),'utf8').split('\n').slice(1).filter(Boolean).map(l=>l.split('\t'));
const titles=[...new Set(rows.map(r=>r[4]))];
const KW=['game','nba','reaction','=reaction','shorts','review','tutorial','=vs','vs','=ai','ai','=tv','=pc','=ps5','playstation','minecraft','=fortnite','python','=c++','=c#','highlights','news','=news','^how to','how to !tutorial','=nba !=highlights','crypto','=us','us','iphone','=pro','ö','ß','straße','istanbul','İstanbul','ısı','café','cafe','naïve','blender™','=blender','r&b','=r&b','tom & jerry','--','🐍','python 🐍','=🐍'];
const strip=t=>t.normalize('NFD').replace(/\p{M}/gu,'');
let bad=0,total=0,sums=[];
function variants(t){return [['NFD',t.normalize('NFD')],['UPPER',t.toUpperCase()],['lower',t.toLowerCase()]]}
for(const k of KW){
  const M=build([k]); const kw=M.kws[0]; if(!kw){console.log('kw dropped by parse:',JSON.stringify(k));continue}
  let hit=0,miss=[],extra=[],inc=[];
  for(const t of titles){
    const exp=oracle(kw,t), got=M.decide(t); total++; if(exp)hit++;
    if(exp&&!got)miss.push(t); if(!exp&&got)extra.push(t);
    for(const [n,v] of variants(t)) if(M.decide(v)!==got) inc.push(n+': '+t);
  }
  sums.push(k.padEnd(18)+' hits='+String(hit).padStart(4)+' missing='+miss.length+' extra='+extra.length+' NFD/case-inconsistent='+inc.length);
  for(const m of miss.slice(0,3))console.log('MISSING  ['+k+']',m); for(const m of extra.slice(0,3))console.log('EXTRA    ['+k+']',m); for(const m of inc.slice(0,3))console.log('INCONSIST['+k+']',m);
  bad+=miss.length+extra.length+inc.length;
}
console.log(sums.join('\n'));
const H=[['ai','He said so',true],['ai','Main Event',true],['=ai','He said so',false],['=ai','Main Event',false],['=ai','AI Art explained',true],['=ai','A.I. Art',false],['=ai','AI-generated',true],['=ai','Ai',true],['=ai','FAIR',false],
 ['=tv','TV Show',true],['=tv','Smart-TV',true],['=tv','TVs',false],['=us','US vs UK',true],['=us','Bus tour',false],['us','Bus tour',true],
 ['=vs','Cats vs. Dogs',true],['=vs','VS Code tips',true],['=vs','Vsauce',false],['vs','Vsauce',true],
 ['=c++','Learn C++ in 1 hour',true],['=c++','Learn C in 1 hour',false],['=c#','C# tutorial',true],['=c#','C tutorial',false],
 ['blender','Blender™ 4.0',true],['blender','Blender(TM) 4.0',true],['=blender','Blender™ tutorial',true],['blender™','Blender 4.0',true],
 ['ß','Straße',true],['ss','Strasse',true],['strasse','STRASSE',true],['straße','STRASSE',true],['strasse','Straße',true],['straße','Strasse',true],
 ['istanbul','İstanbul',true],['i̇stanbul','ISTANBUL',true],['istanbul','ISTANBUL',true],['İstanbul','istanbul',true],['ısı','ISI',true],['isi','ısı',true],['=isi','ISI',true],
 ['cafe','Café',true],['café','CAFE',true],['naive','Naïve',true],['ö','Öl',true],['o','Öl',true],['oe','Öl',false],['ae','Ärger',false],['a','Ärger',true],
 ['r&b','Best R&B 2026',true],['=r&b','R&B hits',true],['rnb','R&B',false],['tom & jerry','Tom & Jerry',true],['tom & jerry','Tom and Jerry',false],
 ['—','a — b',true],['a-b','a — b',false],['don\'t','Don’t Stop',true],['don’t',"Don't Stop",true],['"quote"','“Quote” me',true],
 ['🐍','Python 🐍',true],['=python','Python🐍',true],['=🐍','Python 🐍',true],['python','Pyth\u200bon',true],['=nba','NBA\u200d',true],['👨‍👩‍👧','Family 👨‍👩‍👧 vlog',true],
 ['=ai','AI',true],['=ａｉ','AI',true],['ａｉ','said',true],['ⓟython','Python',true],['ﬁsh','Fish',true],['fish','ﬁsh',true],['³','3',true],['e','é',true],['=2','Top 2 picks',true],['=2','Top 20',false]];
for(const [k,t,e] of H){const M=build([k]);const kw=M.kws[0];const g=kw?M.decide(t):false;total++;if(g!==e){bad++;console.log('HAND  ['+k+'] on "'+t+'" expected '+e+' got '+g)}}
console.log('cases '+total+' problems '+bad); process.exit(bad?1:0);
