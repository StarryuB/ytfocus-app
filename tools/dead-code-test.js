// dead-code: alwaysOnNote() and the strings nobody uses are gone; README quotes the text the app really shows; every string is referenced from main (or is on the known-unused list).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const A=path.join(R,'app/src');
const kt=walk(path.join(A,'main/java')).filter(f=>/\.(kt|java)$/.test(f)).map(f=>fs.readFileSync(f,'utf8')).join('\n');
const resx=walk(path.join(A,'main/res')).filter(f=>f.endsWith('.xml')&&!/values[^/]*\/strings\.xml$/.test(f)).map(f=>fs.readFileSync(f,'utf8')).join('\n')+rd('app/src/main/AndroidManifest.xml');
ck('HomeScreen.kt has no alwaysOnNote',!/alwaysOnNote/.test(rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt')));
ck('StuckPointsTest has no alwaysOnNote',!/alwaysOnNote/.test(rd('app/src/test/java/com/ytfocus/app/ui/StuckPointsTest.kt')));
const tests=walk(path.join(A,'test/java')).filter(f=>f.endsWith('.kt'));
for(const k of ['always_on_lockdown_stopped','home_cert_unknown','bg_battery_note','bg_data_saver_note','status_n_notes']){
  for(const v of ['values','values-vi'])ck(v+' has no string '+k,!rd('app/src/main/res/'+v+'/strings.xml').includes('name="'+k+'"'));
  ck(k+' not used in main or tests',!kt.includes(k)&&!resx.includes(k)&&!tests.some(f=>fs.readFileSync(f,'utf8').split('\n').filter(l=>!l.includes('!t.contains(')&&!l.includes('!en.containsKey(')).join('\n').includes(k)));
}
const att=(v)=>(rd('app/src/main/res/'+v+'/strings.xml').match(/name="attn_lockdown">([^<]*)</)||[])[1];
const item6=t=>{const i=t.search(/^6\. \*\*/m);return t.slice(i,t.indexOf('\n7.',i));};
ck('README.md item 6 quotes the text the app shows ('+att('values')+')',item6(rd('docs/GUIDE.md')).includes('"'+att('values')+'"'));
ck('README.vi.md item 6 quotes the text the app shows ('+att('values-vi')+')',item6(rd('docs/GUIDE.vi.md')).includes('"'+att('values-vi')+'"'));
// every string and plural is referenced from main (no allow-list)
const known=new Set([]);
let checked=0;
for(const v of ['values','values-vi']){const x=rd('app/src/main/res/'+v+'/strings.xml');
  for(const [kind,tag] of [['string','string'],['plurals','plurals']]){for(const m of x.matchAll(new RegExp('<'+tag+' name="([^"]+)"','g'))){checked++;const n=m[1];
    const re=new RegExp('R\\.'+kind+'\\.'+n+'\\b|@'+kind+'/'+n+'\\b');
    if(!re.test(kt)&&!re.test(resx)&&!known.has(n))ck(v+' '+kind+' '+n+' is not referenced from main',false);}}}
ck('scanned strings ('+checked+')',checked>300);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
