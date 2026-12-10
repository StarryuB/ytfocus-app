const fs=require('fs');
const src=fs.readFileSync(process.argv[2],'utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function anyKw');
const code=src.slice(a,b);
const f=new Function('var CFG={keywords:[]};'+code+'; return {norm,parseKw,kwMatches};')();
function m(kw,text){const k=f.parseKw(kw); return !!k && f.kwMatches(k,f.norm(text));}
const cases=[ // [kw, text, expected(Kotlin semantics)]
 ['nhac tre','Nhạc Trẻ Hay',true],
 ['nhac   tre','nhac tre hay',true],        // keyword with extra spaces
 ['nhac tre','nhac   tre',true],            // title with extra spaces
 ['nhac tre','nhac\u00a0tre',true],         // NBSP
 ['=nhac','nhac_remix',true],               // underscore is a boundary
 ['=nhac','nhac',true],
 ['=音','音楽',false],                       // CJK neighbours are letters
 ['=nhac','anhac',false],
 ['=điện','dien thoai',true],
 ['^nhac','  nhac vang',true],              // leading space collapsed/trimmed
 ['istanbul','İSTANBUL',true],
 ['=c++','learn c++ now',true],
];
let bad=0;
for(const [k,t,e] of cases){const g=m(k,t); if(g!==e){bad++;console.log('MISMATCH kw=%j text=%j expected=%s got=%s',k,t,e,g);}}
console.log(bad?`${bad} mismatches`:'ALL OK'); process.exit(bad?1:0);
