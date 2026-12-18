const fs=require('fs');
const src=fs.readFileSync(process.argv[2]||require('path').join(__dirname,'..','app','src','main','assets','injection.js'),'utf8');
const a=src.indexOf('function norm(s)'), b=src.indexOf('function anyKw');
const f=new Function('var CFG={keywords:[]};function arr(x){return Array.isArray(x)?x:[];}'+src.slice(a,b)+'; return {norm,normExact,parseKw,kwMatches};')();
const m=(k,t)=>{const p=f.parseKw(k);return !!p&&f.kwMatches(p,f.norm(t),f.normExact(t));};
const C=[
['=game !nba','NBA 2K game highlights',false],
['=game !nba','Game of Thrones recap',true],
['=game !=nba','Game Show Shenanigans (Wnba fans)',true],
['=game !=nba','NBA-Finals game 7',false],
['=game !=a','Game on',true],
['=game !=a','a game',false],
['=game \uFF01nba','Game nba',false],
['=game \uFF01nba','Game dev',true],
['=game !\uFF1Dnba','Game wnba',true],
['!nba','NBA',false],
['b\u00f3ng \u0111\u00e1','b\u00f3\u200bng \u0111\u00e1',true],
['b\u00f3ng \u0111\u00e1','B\u00f3ng \u00d0\u00e1',false],   /* eth (U+00D0) is not d-stroke: an accented keyword is exact (owner rule 2026-12-17) */
['=hoc !viện','Hoc vien cong nghe',true],   /* the exclusion carries an accent, the text does not: nothing to exclude */
['=game !nba !nfl','game dev diary',true],
['=game !nba !nfl','NFL game recap',false],
];
let bad=0;for(const[k,t,e] of C){const g=m(k,t);if(g!==e){bad++;console.log('MISMATCH',JSON.stringify(k),JSON.stringify(t),e,g)}}
console.log(bad?bad+' mismatches':'ALL OK ('+C.length+')');process.exit(bad?1:0);
