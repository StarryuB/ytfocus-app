// toggle-status: docs/toggle-status.md agrees with the code, row by row, and the toggle counts in both READMEs agree with Config.
// Static scan (Kotlin is not run). Pins:
//  1. the "(N)" in the doc intro == number of TOGGLE_FIELDS; the table has one row per toggle, same set, no duplicates, in TOGGLE_FIELDS order.
//  2. row Default == the Config default; row Class == the FLAGS class in injection.js, or "-" when the toggle is not a FLAGS entry.
//  3. a "not a class flag (read from CFG in JS)" row: injection.js really reads CFG.<name>. A "JS function" row: same.
//  4. a "-" row has some reader (CFG in JS, or a Kotlin runtime read); a row with a class names a FLAGS entry that has a CSS rule.
//  5. README.md "N toggles, M on by default" and README.vi.md "N công tắc, M bật sẵn" == Config (29 / 21).
//  6. Paths column == where the toggle acts: CSS (FLAGS class), JS (CFG.<name> read in injection.js), JSON (read by JsonFilter.kt, Http1.kt, PageInjector.kt or the needsJsonFilter gate).
//  7. a status that says "jsdom tests naming the class: A, B" lists exactly the test files (tools/ and tests/, *test*.js|mjs, not this file) whose text contains the class; "none found by grep" means that set is empty.
//  8. every status cell makes a claim in one of the known evidence forms (REAL, SYNTH, pre-existing ... not re-audited, not a class flag, jsdom ..., Titles checked, not verified): no empty status.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const K=rd('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt');
const cls=K.match(/data class Config\(([\s\S]*?)\n\) \{/);ck('scan: Config found',!!cls);
const fields=[...(cls?cls[1]:'').matchAll(/val (\w+): Boolean = (true|false)/g)].map(m=>[m[1],m[2]==='true']);
const def=Object.fromEntries(fields);
const tf=K.match(/val TOGGLE_FIELDS = listOf\(([\s\S]*?)\n        \)/);ck('scan: TOGGLE_FIELDS found',!!tf);
const TF=[...(tf?tf[1]:'').matchAll(/"(\w+)"/g)].map(m=>m[1]);
const J=rd('app/src/main/assets/injection.js'),CSS=rd('app/src/main/assets/injection.css');
const fm=J.match(/var FLAGS = \{([\s\S]*?)\};/);ck('scan: FLAGS found',!!fm);
const FL=Object.fromEntries([...(fm?fm[1]:'').matchAll(/(\w+):\s*'([\w-]+)'/g)].map(m=>[m[1],m[2]]));
const jsReads=new Set([...J.matchAll(/\bCFG\.(\w+)/g)].map(m=>m[1]));
const walk=d=>fs.readdirSync(path.join(R,d),{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(d+'/'+e.name):[d+'/'+e.name]);
const ktRead=n=>walk('app/src/main').filter(f=>f.endsWith('.kt')&&!/inject\/FilterConfig\.kt$/.test(f)).some(f=>new RegExp('\\b(cfg|current|config|c|FilterConfig\\.current)\\.'+n+'\\b').test(rd(f)));
const ktRt=['inject/JsonFilter.kt','proxy/Http1.kt','inject/PageInjector.kt'].map(f=>rd('app/src/main/java/com/ytfocus/app/'+f)).join('\n');
const gate=(K.match(/fun needsJsonFilter\(\): Boolean =([\s\S]*?)\n\n/)||[,''])[1];
const pathsOf=n=>[FL[n]?'CSS':'',jsReads.has(n)?'JS':'',(new RegExp('\\b(cfg|FilterConfig\\.current)\\.'+n+'\\b').test(ktRt)||new RegExp('\\b'+n+'\\b').test(gate))?'JSON':''].filter(Boolean).join('+')||'none';
const testFiles=walk('tools').concat(walk('tests')).filter(f=>/test/i.test(path.basename(f))&&/\.(js|mjs)$/.test(f)&&!/toggle-status-test\.js$/.test(f));
const testsNaming=c=>testFiles.filter(f=>rd(f).includes(c)).map(f=>path.basename(f)).sort();
if(process.argv[2]==='--print'){console.log(JSON.stringify(Object.fromEntries(TF.map(n=>[n,{paths:pathsOf(n),tests:FL[n]?testsNaming(FL[n]):null}]))));process.exit(0);}
const D=rd('docs/toggle-status.md');
const intro=D.match(/\((\d+)\)\. Evidence levels/);ck('doc intro states the toggle count',!!intro);
ck('doc intro count '+(intro&&intro[1])+' == TOGGLE_FIELDS '+TF.length,!!intro&&+intro[1]===TF.length);
const rows=D.split('\n').filter(l=>/^\| \w+ \| (true|false) \|/.test(l)).map(l=>{const c=l.split('|').map(s=>s.trim());return {n:c[1],d:c[2],cl:c[3],pa:c[4],ev:c[5],st:c.slice(6,-1).join('|')};});
ck('table rows ('+rows.length+') == TOGGLE_FIELDS ('+TF.length+'), same order: '+rows.map(r=>r.n).filter((n,i)=>n!==TF[i]).join(','),rows.length===TF.length&&rows.every((r,i)=>r.n===TF[i]));
ck('no duplicate rows',new Set(rows.map(r=>r.n)).size===rows.length);
for(const r of rows){
  ck(r.n+': Default '+r.d+' == Config '+def[r.n],String(def[r.n])===r.d);
  const fc=FL[r.n]||'-';
  ck(r.n+': Class '+r.cl+' == FLAGS '+fc,r.cl===fc);
  if(fc!=='-')ck(r.n+': FLAGS class has a CSS rule',CSS.includes(fc));
  if(fc==='-')ck(r.n+': "-" toggle has a reader (CFG in JS or Kotlin)',jsReads.has(r.n)||ktRead(r.n));
  if(/read from CFG in JS|JS function/.test(r.st))ck(r.n+': status says JS reads it; injection.js reads CFG.'+r.n,jsReads.has(r.n));
  if(/not a class flag/.test(r.st)&&fc!=='-')ck(r.n+': status says not a class flag but FLAGS has it',false);
  ck(r.n+': Paths '+r.pa+' == code '+pathsOf(r.n),r.pa===pathsOf(r.n));
  const tm=r.st.match(/jsdom tests naming the class: (none found by grep|[\w-]+\.m?js(?:, [\w-]+\.m?js)*)/);
  if(tm&&fc!=='-'){const want=testsNaming(fc);ck(r.n+': status lists tests ['+tm[1]+'] == found ['+want.join(', ')+']',(want.length?want.join(', '):'none found by grep')===tm[1]);}
  ck(r.n+': status is not empty',r.st.length>10);
  ck(r.n+': status does not start with SYNTH while Evidence is REAL ('+r.ev+')',!(/^REAL/.test(r.ev)&&/^SYNTH/.test(r.st)));
  ck(r.n+': status does not start with REAL while Evidence is SYNTH ('+r.ev+')',!(/^SYNTH/.test(r.ev)&&/^REAL/.test(r.st)));
}
{const nl=D.match(/No real element in the committed captures \((\d+)\): ([^\n]+?)\.\n/);const syn=rows.filter(r=>/^(SYNTH|NONE)/.test(r.ev)).map(r=>r.n);
 ck('notes line "No real element (N): names" exists',!!nl);
 if(nl){ck('notes count '+nl[1]+' == rows without a real element '+syn.length,+nl[1]===syn.length);ck('notes names == rows without a real element',nl[2].split(', ').sort().join()===syn.slice().sort().join());}
 ck('notes point to docs/CAPTURES_WANTED.md',D.includes('docs/CAPTURES_WANTED.md')&&fs.existsSync('docs/CAPTURES_WANTED.md'));}
const on=fields.filter(f=>f[1]).length;
const m1=rd('docs/GUIDE.md').match(/(\d+) toggles, (\d+) on by default/),m2=rd('docs/GUIDE.vi.md').match(/(\d+) công tắc, (\d+) bật sẵn/);
ck('README.md states "N toggles, M on by default"',!!m1);ck('README.vi.md states "N công tắc, M bật sẵn"',!!m2);
ck('README.md '+(m1&&m1.slice(1,3))+' == Config '+TF.length+'/'+on,!!m1&&+m1[1]===TF.length&&+m1[2]===on);
ck('README.vi.md '+(m2&&m2.slice(1,3))+' == Config '+TF.length+'/'+on,!!m2&&+m2[1]===TF.length&&+m2[2]===on);
ck('Config default-on count is 21 and toggles 29 (pinned; change README and this test together)',TF.length===29&&on===21);
console.log(fail?fail+' FAILED':'ALL GREEN ('+rows.length+' rows, '+TF.length+' toggles, '+on+' on by default)');process.exit(fail?1:0);
