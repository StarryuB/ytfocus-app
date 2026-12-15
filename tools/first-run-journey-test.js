// Pin: every string key of the first-run journey exists in values and values-vi and is used in the code,
// docs/en-proposals.md section Y carries the script's table. (The Vietnamese proposal doc was removed with the
// other Vietnamese documents, so only the English table is pinned.)
const {spawnSync}=require('child_process'),fs=require('fs');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL',m);fail++}};
const py=a=>spawnSync('python3',['tools/first-run-journey.py',a],{maxBuffer:1<<26});
const c=py('--check');ok(c.status===0,'journey keys:\n'+c.stdout);
for(const [f,a] of [['docs/en-proposals.md','--table-en']]){
  const d=fs.readFileSync(f,'utf8'),i=d.indexOf('## Y.');ok(i>=0,f+' section Y exists');
  if(i>=0)py(a).stdout.toString().trim().split('\n').forEach(l=>ok(d.slice(i).includes(l),f+' row: '+l.slice(0,40)));
}
console.log(fail?'RED '+fail:'green: first-run-journey pin');process.exit(fail?1:0);
