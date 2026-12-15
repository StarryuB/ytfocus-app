// Pin: no certain EN/VI meaning break in the app strings (number, swapped object, reversed button verb, step count, missing quoted name),
// docs/vi-en-parity-pairs.md is the script's pair table, and docs/vi-proposals.md section X carries the script's count table.
const {spawnSync}=require('child_process'),fs=require('fs');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL',m);fail++}};
const py=a=>spawnSync('python3',['tools/vi-en-parity.py',a],{maxBuffer:1<<26});
const w=py('--wrong');ok(w.status===0,'meaning breaks:\n'+w.stdout);
const pairs=py('--pairs').stdout.toString();ok(fs.readFileSync('docs/vi-en-parity-pairs.md','utf8')===pairs,'docs/vi-en-parity-pairs.md is not the script output');
ok((pairs.match(/^\| \d+ \|/gm)||[]).length===199,'199 pairs (2026-12-14: setup_browser_restart_note and setup_skip_battery_note added)');
const doc=fs.readFileSync('docs/vi-proposals.md','utf8'),i=doc.indexOf('## X.');ok(i>=0,'section X exists');
if(i>=0)py('--table').stdout.toString().trim().split('\n').forEach(l=>ok(doc.slice(i).includes(l),'doc row: '+l.slice(0,50)));
console.log(fail?'RED '+fail:'green: vi-en-parity pin');process.exit(fail?1:0);
