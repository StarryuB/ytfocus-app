// The repo must carry tools/NODE_CHECKS_MIN.pin with a positive number: run-node-checks.sh reads its floor from there, and without the file the floor is 1.
// Deleting or emptying the pin turns this check, and so the CI node-checks step, red. Run: node tools/node-checks-pin-test.js
const fs=require('fs'),path=require('path');
const f=path.join(__dirname,'NODE_CHECKS_MIN.pin');
let bad=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)bad++};
const has=fs.existsSync(f);
ok(has,'tools/NODE_CHECKS_MIN.pin exists');
const line=has?fs.readFileSync(f,'utf8').split('\n').map(x=>x.trim()).find(x=>x&&x[0]!=='#'):'';
ok(/^[0-9]+$/.test(line||'')&&parseInt(line,10)>0,'first non-comment line is a positive number');
console.log(bad?'FAILED '+bad:'ALL GREEN');process.exit(bad?1:0);
