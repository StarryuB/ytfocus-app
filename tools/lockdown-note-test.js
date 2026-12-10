// lockdown-one: the lockdown message is shown once (Attention row LOCKDOWN_OFF). No inline note under the Always-on row, no always_on_lockdown_* strings, no AlwaysOn.warnsLockdown.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const main=walk(path.join(R,'app/src/main/java')).filter(f=>f.endsWith('.kt')).map(f=>fs.readFileSync(f,'utf8')).join('\n');
ck('scan broken',main.length>100000);
for(const n of ['always_on_lockdown_note','always_on_lockdown_stopped','warnsLockdown'])ck(n+' not in main',!main.includes(n));
for(const v of ['values','values-vi']){const x=rd('app/src/main/res/'+v+'/strings.xml');
  for(const k of ['always_on_lockdown_note','always_on_lockdown_stopped'])ck(v+' has no '+k,!x.includes('name="'+k+'"'));
  ck(v+' keeps attn_lockdown',x.includes('name="attn_lockdown"'));}
const tests=walk(path.join(R,'app/src/test')).filter(f=>f.endsWith('.kt'));
for(const f of tests){const t=fs.readFileSync(f,'utf8').split('\n').filter(l=>!l.includes('!t.contains(')&&!l.includes('!en.containsKey('));
  for(const n of ['always_on_lockdown_note','always_on_lockdown_stopped','warnsLockdown'])if(t.join('\n').includes(n))ck(path.basename(f)+' still mentions '+n,false);}
ck('HomeAttentionTest asserts the note absent',/!t\.contains\("R\.string\.always_on_lockdown_note"\)/.test(rd('app/src/test/java/com/ytfocus/app/ui/HomeAttentionTest.kt')));
ck('Attention row LOCKDOWN_OFF still in HomeScreen/HomeAttention',/LOCKDOWN_OFF/.test(main));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
