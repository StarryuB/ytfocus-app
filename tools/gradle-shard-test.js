// tools/gradle-shard-classes.py: the JVM suite is split over shards, and every top-level test class must land in
// exactly one of them. This test pins that partition: the real tree covers itself, a fake tree is split without
// losing a class, a file whose @Test the split cannot see is loud, and a shard that produced no result is red.
const fs=require('fs'),os=require('os'),path=require('path'),cp=require('child_process');
const R=path.join(__dirname,'..');
const script=path.join(__dirname,'gradle-shard-classes.py');
let bad=0;const ok=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok   '+m)};
function py(args){const r=cp.spawnSync('python3',[script].concat(args),{encoding:'utf8'});return {rc:r.status,out:(r.stdout||'')+(r.stderr||'')}}
const lines=t=>t.split('\n').map(s=>s.trim()).filter(Boolean);
const dirs=[];
function tree(files){
  const r=fs.mkdtempSync(path.join(os.tmpdir(),'gsc-'));
  dirs.push(r);
  for(const [rel,body] of files){
    const p=path.join(r,'app/src/test/java',rel);
    fs.mkdirSync(path.dirname(p),{recursive:true});
    fs.writeFileSync(p,body);
  }
  return r;
}
try{
  // The real tree partitions cleanly.
  const real=py(['--root',R,'--verify','--of','4']);
  ok(real.rc===0&&/GRADLE SHARDS OK/.test(real.out),'the real tree partitions cleanly into 4 shards');
  const listed=lines(py(['--root',R,'--list','--of','4']).out);
  const shardCounts=[];
  for(let s=1;s<=4;s++){
    const a=path.join(os.tmpdir(),'gsc-real-'+s+'.txt');
    py(['--root',R,'--shard',String(s),'--of','4','--args-out',a]);
    shardCounts.push(lines(fs.readFileSync(a,'utf8')).length);
    fs.rmSync(a,{force:true});
  }
  const soloRealEarly=lines(py(['--root',R,'--solo']).out);
  ok(shardCounts.reduce((x,y)=>x+y,0)+soloRealEarly.length===listed.length,'the 4 shards plus the solo job hold every class exactly once');
  ok(shardCounts.every(c=>c>0),'no shard is empty');
  ok(Math.max(...shardCounts)-Math.min(...shardCounts)<=Math.ceil(listed.length/4),'the shards are within one class of even (spread '+shardCounts.join('/')+')');

  // The solo list takes classes out of the shards and runs them in their own job.
  const soloReal=lines(py(['--root',R,'--solo']).out);
  ok(soloReal.length>0&&soloReal.includes('com.ytfocus.app.vpn.TcpBridgeCoreTest'),'the real solo list names TcpBridgeCoreTest');
  const inShards=lines(py(['--root',R,'--list','--of','4']).out).filter(x=>soloReal.includes(x));
  ok(inShards.length===soloReal.length,'every solo class still appears in --list exactly once');
  for(let s2=1;s2<=4;s2++){
    const a=path.join(os.tmpdir(),'gsc-solo-'+s2+'.txt');
    py(['--root',R,'--shard',String(s2),'--of','4','--args-out',a]);
    const got=lines(fs.readFileSync(a,'utf8'));
    fs.rmSync(a,{force:true});
    if(got.some(x=>soloReal.includes(x))){ok(false,'shard '+s2+' must not run a solo class');}
  }
  ok(true,'no shard runs a solo class');

  // A fake tree: two test files and one support file.
  const fake=tree([
    ['com/x/ATest.kt','package com.x\nclass ATest {\n  @Test fun a() {}\n  @Test fun b() {}\n}\n'],
    ['com/x/BTest.kt','package com.x\nclass BTest {\n  @Test fun c() {}\n}\n'],
    ['com/x/Support.kt','package com.x\nobject Support { fun help() {} }\n'],
  ]);
  fs.mkdirSync(path.join(fake,'tools'),{recursive:true});
  fs.writeFileSync(path.join(fake,'tools','gradle-solo-classes.txt'),'# comment\ncom.x.BTest\n');
  const soloFake=lines(py(['--root',fake,'--solo']).out);
  ok(soloFake.length===1&&soloFake[0]==='com.x.BTest','--solo prints the fake solo class');
  const shardFake=lines(py(['--root',fake,'--shard','1','--of','1','--names-out',path.join(os.tmpdir(),'gsc-fs.names')]).out||'');
  const fsNames=lines(fs.readFileSync(path.join(os.tmpdir(),'gsc-fs.names'),'utf8'));
  fs.rmSync(path.join(os.tmpdir(),'gsc-fs.names'),{force:true});
  ok(!fsNames.includes('com.x.BTest')&&fsNames.includes('com.x.ATest'),'the shard list leaves the solo class out');
  // a solo entry the tree does not have is loud
  fs.writeFileSync(path.join(fake,'tools','gradle-solo-classes.txt'),'com.x.NotHere\n');
  const badSolo=py(['--root',fake,'--verify','--of','1']);
  ok(badSolo.rc===1&&/does not have/.test(badSolo.out),'a solo entry the tree does not have fails the split');
  fs.writeFileSync(path.join(fake,'tools','gradle-solo-classes.txt'),'# comment\ncom.x.BTest\n');
  const fl=lines(py(['--root',fake,'--list','--of','2']).out);
  ok(fl.length===3&&fl.includes('com.x.ATest')&&fl.includes('com.x.BTest')&&fl.includes('com.x.Support'),
     'every top-level class travels with its file, including one with no @Test');
  const fv=py(['--root',fake,'--verify','--of','2']);
  ok(fv.rc===0&&/GRADLE SHARDS OK/.test(fv.out),'the fake tree verifies');
  // A file whose @Test the split cannot see must be loud, not silently dropped.
  const blind=tree([['com/x/NoDeclTest.kt','package com.x\nfun helper() {}\n@Test fun orphan() {}\n']]);
  const bv=py(['--root',blind,'--verify','--of','2']);
  ok(bv.rc===1&&/no top-level class/.test(bv.out),'a file with @Test and no top-level class fails the split');
  // An empty tree is an error, not a green run.
  ok(py(['--root',tree([]),'--verify','--of','2']).rc===2,'a tree with no test sources exits 2');

  // Results check: a shard that ran nothing for a class it was given is red.
  const results=fs.mkdtempSync(path.join(os.tmpdir(),'gsc-xml-'));dirs.push(results);
  const xml=(n)=>'<testsuite name="'+n+'" tests="1"><testcase name="t"/></testsuite>';
  fs.writeFileSync(path.join(results,'TEST-A.xml'),xml('com.x.ATest'));
  fs.writeFileSync(path.join(results,'TEST-B.xml'),xml('com.x.BTest'));
  // a support object declared after the test class in the same file has no tests of its own: it must not be
  // required to produce a result (CaReplacedSetupTest.kt: internal object CaUpgradeLegacy)
  const mixed=tree([['com/x/MixedTest.kt','package com.x\nclass MixedTest {\n  @Test fun a() {}\n}\ninternal object Helper {\n  fun write() {}\n}\n']]);
  const mr=fs.mkdtempSync(path.join(os.tmpdir(),'gsc-xmlm-'));dirs.push(mr);
  fs.writeFileSync(path.join(mr,'TEST-M.xml'),xml('com.x.MixedTest'));
  const mn=path.join(os.tmpdir(),'gsc-mixed.names');
  py(['--root',mixed,'--shard','1','--of','1','--names-out',mn]);
  const mv=py(['--root',mixed,'--verify','--of','1','--names-glob',mn,'--results-dir',mr]);
  ok(mv.rc===0,'a support object in a test file is not required to have a result');
  fs.rmSync(mn,{force:true});
  // a @Test declared in a nested class reports Outer$Inner: the outer class counts as having run
  const nested=tree([['com/x/NTest.kt','package com.x\nclass NTest {\n  class Inner { @Test fun n() {} }\n}\n']]);
  const nr=fs.mkdtempSync(path.join(os.tmpdir(),'gsc-xmln-'));dirs.push(nr);
  fs.writeFileSync(path.join(nr,'TEST-N.xml'),xml('com.x.NTest$Inner'));
  const nn=path.join(os.tmpdir(),'gsc-nested.names');
  py(['--root',nested,'--shard','1','--of','1','--names-out',nn]);
  const nv=py(['--root',nested,'--verify','--of','1','--names-glob',nn,'--results-dir',nr]);
  ok(nv.rc===0,'a nested test class (Outer$Inner) satisfies the outer class');
  for(const q of [nn])fs.rmSync(q,{force:true});
  const namesA=path.join(os.tmpdir(),'gsc-n1.txt'),namesB=path.join(os.tmpdir(),'gsc-n2.txt'),namesSolo=path.join(os.tmpdir(),'gsc-nsolo.txt');
  py(['--root',fake,'--shard','1','--of','2','--names-out',namesA]);
  py(['--root',fake,'--shard','2','--of','2','--names-out',namesB]);
  fs.writeFileSync(namesSolo,py(['--root',fake,'--solo']).out);
  const good=py(['--root',fake,'--verify','--of','2','--names-glob',path.join(os.tmpdir(),'gsc-n*.txt'),'--results-dir',results]);
  ok(good.rc===0&&/executed: 2 test cases/.test(good.out),'every class with @Test produced a result: green');
  fs.rmSync(path.join(results,'TEST-B.xml'));
  const missing=py(['--root',fake,'--verify','--of','2','--names-glob',path.join(os.tmpdir(),'gsc-n*.txt'),'--results-dir',results]);
  ok(missing.rc===1&&/produced no result/.test(missing.out),'a class with no result is red');
  // A name file that skipped a class is red even when the results look complete.
  fs.writeFileSync(namesA,'com.x.ATest\n');
  fs.writeFileSync(namesB,'com.x.ATest\n');
  fs.writeFileSync(namesSolo,'com.x.Support\n');
  const dup=py(['--root',fake,'--verify','--of','2','--names-glob',path.join(os.tmpdir(),'gsc-n*.txt')]);
  ok(dup.rc===1&&/assigned more than once/.test(dup.out)&&/missing from every shard/.test(dup.out),'a class in two shards and one in none is red');
  for(const p of [namesA,namesB,namesSolo])fs.rmSync(p,{force:true});
}finally{
  for(const d of dirs)try{fs.rmSync(d,{recursive:true,force:true})}catch(e){}
}
console.log(bad?'FAILED '+bad:'ALL GREEN');process.exit(bad?1:0);
