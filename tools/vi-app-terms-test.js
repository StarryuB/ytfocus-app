// Pin: the app's Vietnamese strings keep the glossary terms (no bấm/nhấn/nhấp, app, relay, giết; no ASCII ellipsis or straight quotes),
// and docs/vi-proposals.md section W carries the current counts printed by tools/vi-app-terms.py --table.
const {spawnSync}=require('child_process'),fs=require('fs');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL',m);fail++}};
const w=spawnSync('python3',['tools/vi-app-terms.py','--wrong']);ok(w.status===0,'hard rules:\n'+w.stdout);
const doc=fs.readFileSync('docs/vi-proposals.md','utf8'),i=doc.indexOf('## W.');ok(i>=0,'section W exists');
if(i>=0)spawnSync('python3',['tools/vi-app-terms.py','--table']).stdout.toString().trim().split('\n').forEach(l=>ok(doc.slice(i).includes(l),'doc row: '+l.slice(0,50)));
console.log(fail?'RED '+fail:'green: vi-app-terms pin');process.exit(fail?1:0);
