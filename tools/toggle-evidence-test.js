// toggle-evidence-test: the Evidence column of docs/toggle-status.md == what tools/toggle-evidence.js counts in the committed real captures,
// and the "No real element" list in the doc == the toggles whose evidence is not REAL. Static + jsdom; Kotlin is not run.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const {compute}=require('./toggle-evidence.js');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const ev=compute(R);const D=fs.readFileSync(path.join(R,'docs/toggle-status.md'),'utf8');
const hdr=D.split('\n').find(l=>l.startsWith('| Toggle |'))||'';
const cols=hdr.split('|').map(s=>s.trim()).filter(Boolean);const ei=cols.indexOf('Evidence');
ck('table has an Evidence column',ei>=0);
const rows=D.split('\n').filter(l=>/^\| \w+ \| (true|false) \|/.test(l)).map(l=>{const c=l.split('|').map(s=>s.trim()).filter((s,i)=>i>0);return {n:c[0],ev:c[ei]};});
ck('one Evidence cell per toggle ('+rows.length+' rows vs '+Object.keys(ev).length+')',rows.length===Object.keys(ev).length);
for(const r of rows){ck(r.n+': Evidence "'+r.ev+'" == counted "'+(ev[r.n]&&ev[r.n].cell)+'"',!!ev[r.n]&&r.ev===ev[r.n].cell);}
const none=Object.keys(ev).filter(k=>ev[k].evidence!=='REAL');
const m=D.match(/^- No real element in the committed captures \(\d+\): (.*)\.$/m);
ck('doc lists the toggles with no real element',!!m);
ck('listed toggles == computed ('+none.join(', ')+')',!!m&&m[1]===none.join(', ')&&D.includes('('+none.length+'): '));
ck('no toggle is evidence NONE (a toggle with neither a real element nor a test naming it): '+Object.keys(ev).filter(k=>ev[k].evidence==='NONE').join(','),Object.keys(ev).every(k=>ev[k].evidence!=='NONE'));
console.log(fail?fail+' FAILED':'ALL GREEN ('+rows.length+' rows, '+(rows.length-none.length)+' REAL, '+none.length+' without a real element)');process.exit(fail?1:0);
