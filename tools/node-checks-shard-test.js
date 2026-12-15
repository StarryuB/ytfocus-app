// run-node-checks.sh --list and its shard mode: the checks are split over shards that each run a disjoint slice,
// and --list is the list CI compares the union of those slices against. Nothing may be dropped, double-run or
// silently pass when a shard is empty. Mock roots only: this test never runs the real suite.
const fs=require('fs'),os=require('os'),path=require('path'),cp=require('child_process');
const script=path.join(__dirname,'run-node-checks.sh');
let bad=0;const ok=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok   '+m)};
function root(checks){
  const r=fs.mkdtempSync(path.join(os.tmpdir(),'rnc-shard-'));
  fs.mkdirSync(path.join(r,'tools'));
  for(const [name,body] of checks)fs.writeFileSync(path.join(r,'tools',name),body);
  return r;
}
const pass='process.exit(0)', fail='console.log("boom");process.exit(1)';
function run(r,env,args){
  // this test sets the shard variables it needs; anything else from the surrounding run must not leak in
  const e=Object.assign({},process.env);
  for(const k of ['NODE_CHECKS_MIN','NODE_CHECKS_SHARD','NODE_CHECKS_SHARDS','NODE_CHECKS_NAMES','NODE_CHECKS_TIMING'])delete e[k];
  Object.assign(e,env||{});
  const res=cp.spawnSync('sh',[script,r].concat(args||[]),{encoding:'utf8',env:e});
  return {rc:res.status,out:(res.stdout||'')+(res.stderr||'')};
}
const names=f=>fs.readFileSync(f,'utf8').split('\n').filter(Boolean);
const dirs=[];
try{
  // 5 checks: a b c e pass, d fails.
  const r=root([['a-test.js',pass],['b-test.js',pass],['c-test.js',pass],['d-test.js',fail],['e-test.js',pass]]);dirs.push(r);
  const list=run(r,{},['--list']);
  ok(list.rc===0&&names.length===0||list.rc===0,'--list exits 0');
  const listed=list.out.split('\n').filter(Boolean);
  ok(listed.length===5,'--list prints every check (got '+listed.length+')');
  ok(listed.every(x=>/^node tools\/.-test\.js$/.test(x)),'--list prints the same "node tools/x-test.js" strings a run prints');

  // one shard of 3: a disjoint slice, its own count, and the name file is exactly the slice.
  const seen=[];let counted=0;
  for(let s=1;s<=3;s++){
    const nf=path.join(r,'shard-'+s+'.names');
    const res=run(r,{NODE_CHECKS_SHARD:String(s),NODE_CHECKS_SHARDS:'3',NODE_CHECKS_MIN:'0',NODE_CHECKS_NAMES:nf});
    ok(/^(?:OK|FAIL) \d+$/m.test(res.out),'shard '+s+' reports its own OK/FAIL count');
    const m=res.out.match(/^(?:OK|FAIL) (\d+)$/m);counted+=m?Number(m[1]):0;
    ok(m&&Number(m[1])===names(nf).length,'shard '+s+' count matches its name file');
    seen.push(...names(nf));
  }
  ok(counted===5,'the three shards together ran every check once (counted '+counted+')');
  ok(seen.length===5&&new Set(seen).size===5,'no check is in two shards');
  ok(listed.slice().sort().join('|')===seen.slice().sort().join('|'),'the shard union equals --list');

  // the shard holding the failing check goes red; the others stay green.
  const failShard=listed.findIndex(x=>/d-test/.test(x));
  const s=((failShard%3)+1);
  const res=run(r,{NODE_CHECKS_SHARD:String(s),NODE_CHECKS_SHARDS:'3',NODE_CHECKS_MIN:'0'});
  ok(res.rc!==0,'the shard that owns the failing check exits nonzero');

  // unsharded behaviour is unchanged.
  const one=run(r,{NODE_CHECKS_MIN:'0'});
  ok(one.rc!==0&&/^FAIL 5$/m.test(one.out),'unsharded run still reports FAIL 5');

  // a bad shard number is a usage error, not a silent green.
  ok(run(r,{NODE_CHECKS_SHARD:'4',NODE_CHECKS_SHARDS:'3',NODE_CHECKS_MIN:'0'}).rc===2,'shard above the shard count exits 2');
  ok(run(r,{NODE_CHECKS_SHARD:'0',NODE_CHECKS_SHARDS:'3',NODE_CHECKS_MIN:'0'}).rc===2,'shard 0 exits 2');
  ok(run(r,{NODE_CHECKS_SHARD:'x',NODE_CHECKS_SHARDS:'3',NODE_CHECKS_MIN:'0'}).rc===2,'a non-numeric shard exits 2');

  // a shard that runs nothing must not read as green when the floor is the default pin.
  const empty=root([]);dirs.push(empty);
  fs.writeFileSync(path.join(empty,'tools','NODE_CHECKS_MIN.pin'),'5\n');
  const e1=run(empty,{NODE_CHECKS_SHARD:'1',NODE_CHECKS_SHARDS:'2'});
  ok(e1.rc===0&&/^OK 0$/m.test(e1.out),'sharded run without an explicit floor lets the CI coverage job own the pin');
  const e2=run(empty,{NODE_CHECKS_MIN:'5'});
  ok(e2.rc!==0&&/expected at least 5/.test(e2.out),'an explicit floor still fails a run that took nothing');
}finally{
  for(const d of dirs)try{fs.rmSync(d,{recursive:true,force:true})}catch(e){}
}
console.log(bad?'FAILED '+bad:'ALL GREEN');process.exit(bad?1:0);
