// Pins strings.xml EN/VI consistency: same keys, same kind, same placeholders (kind+order), positional when >1, no unused keys, no straight apostrophes unescaped, no "...", no stray spaces.
// Run from repo root: node tools/strings-audit-test.js. Text only; not the Android resource compiler.
const fs=require('fs');const R='app/src/main/res/';
function load(p){const t=fs.readFileSync(p,'utf8'),d={};for(const m of t.matchAll(/<string name="([^"]+)"[^>]*>([\s\S]*?)<\/string>/g))d[m[1]]=['s',m[2]];
 for(const m of t.matchAll(/<plurals name="([^"]+)"[^>]*>([\s\S]*?)<\/plurals>/g)){const q={};for(const i of m[2].matchAll(/<item quantity="(\w+)">([\s\S]*?)<\/item>/g))q[i[1]]=i[2];d[m[1]]=['p',q];}return d;}
const en=load(R+'values/strings.xml'),vi=load(R+'values-vi/strings.xml');
let f=0,ok=0;const chk=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const ph=s=>s.match(/%(?:\d\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z%]/g)||[];
const all=(d,k)=>d[k][0]==='p'?Object.values(d[k][1]):[d[k][1]];
chk('same key set',JSON.stringify(Object.keys(en).sort())===JSON.stringify(Object.keys(vi).sort()),[...Object.keys(en)].filter(k=>!vi[k]).concat([...Object.keys(vi)].filter(k=>!en[k])).join(','));
for(const k of Object.keys(en)){if(!vi[k])continue;chk(k+' same kind',en[k][0]===vi[k][0]);
 if(en[k][0]==='s')chk(k+' placeholders',JSON.stringify(ph(en[k][1]))===JSON.stringify(ph(vi[k][1])),ph(en[k][1])+' vs '+ph(vi[k][1]));
 else{chk(k+' EN has one+other',!!en[k][1].one&&!!en[k][1].other);chk(k+' VI has other',!!vi[k][1].other);
  for(const q in vi[k][1])if(en[k][1][q]!==undefined)chk(k+'/'+q+' placeholders',JSON.stringify(ph(en[k][1][q]))===JSON.stringify(ph(vi[k][1][q])));}}
for(const [n,d] of [['EN',en],['VI',vi]])for(const k in d)for(const s of all(d,k)){
 chk(n+':'+k+' no unescaped apostrophe',!/(^|[^\\])'/.test(s)||(s.startsWith('"')&&s.endsWith('"')));
 chk(n+':'+k+' no three dots',!s.includes('...'));
 chk(n+':'+k+' no stray/odd spaces',!/[\u200b\u00a0\u2028\ufeff]|  |^\s|\s$/.test(s));
 chk(n+':'+k+' positional when >1 placeholder',ph(s).length<2||ph(s).every(p=>p.includes('$')));}
let src='';(function w(d){for(const e of fs.readdirSync(d,{withFileTypes:true})){const p=d+'/'+e.name;if(e.isDirectory())w(p);else if(/\.(kt|java|xml)$/.test(e.name)&&e.name!=='strings.xml')src+=fs.readFileSync(p,'utf8')+'\n';}})('app/src/main');
for(const k of Object.keys(en))chk(k+' is used',new RegExp('R\\.(string|plurals)\\.'+k+'\\b|@(string|plurals)/'+k+'\\b').test(src));
console.log((f?'FAILED ':'PASSED ')+ok+' ok, '+f+' fail');process.exit(f?1:0);
