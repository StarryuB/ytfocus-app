// run-node-checks.sh must fail loud on a missing fixture unless the name is in tools/node-checks-fixture-allowlist.txt.
// Runs the real script on a throwaway root that holds only fake checks, so it cannot recurse into the real suite.
const fs=require('fs'),os=require('os'),path=require('path'),cp=require('child_process');
const script=path.join(__dirname,'run-node-checks.sh');
let bad=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)bad++};
// the suite may itself be running inside a CI shard: a sub-run must not inherit the shard it is inside
const childEnv=()=>{const e=Object.assign({},process.env);
  for(const k of ['NODE_CHECKS_MIN','NODE_CHECKS_SHARD','NODE_CHECKS_SHARDS','NODE_CHECKS_NAMES','NODE_CHECKS_TIMING'])delete e[k];return e;};
function run(check,allow){
  const root=fs.mkdtempSync(path.join(os.tmpdir(),'rnc-'));fs.mkdirSync(path.join(root,'tools'));
  fs.writeFileSync(path.join(root,'tools','fake-test.js'),check);
  if(allow!==null)fs.writeFileSync(path.join(root,'tools','node-checks-fixture-allowlist.txt'),allow);
  const r=cp.spawnSync('sh',[script,root],{encoding:'utf8',env:childEnv()});
  fs.rmSync(root,{recursive:true,force:true});return {rc:r.status,out:r.stdout+r.stderr};
}
const enoent="console.error(\"Error: ENOENT: no such file or directory, open 'tests/fixtures/optional-thing.json'\");process.exit(1)";
const mod="console.error(\"Error: Cannot find module 'jsdom'\");process.exit(1)";
let r;
r=run("process.exit(0)",'');                       ok(r.rc===0&&/^OK 1$/m.test(r.out),'passing check, empty allowlist: exit 0');
r=run("console.log('x');process.exit(1)",'');      ok(r.rc!==0&&/^FAIL 1$/m.test(r.out),'plain failing check: exit nonzero');
r=run(enoent,'');                                  ok(r.rc!==0&&/^FAIL 1$/m.test(r.out),'ENOENT, empty allowlist: exit nonzero');
r=run(enoent,null);                                ok(r.rc!==0,'ENOENT, no allowlist file: exit nonzero');
r=run(mod,'');                                     ok(r.rc!==0,'Cannot find module, empty allowlist: exit nonzero');
r=run(enoent,'# comment only\n\n');                ok(r.rc!==0,'comments and blank lines allow nothing');
r=run(enoent,'other-fixture.json\n');              ok(r.rc!==0,'ENOENT for a name not in the allowlist: exit nonzero');
r=run(enoent,'# optional because the capture is not committed\ntests/fixtures/optional-thing.json\n');
                                                   ok(r.rc===0&&/SKIP-FIXTURE/.test(r.out)&&/^OK 1$/m.test(r.out),'ENOENT for an allowlisted name: exit 0, still printed as SKIP-FIXTURE');
r=run(mod,"jsdom\n");                              ok(r.rc===0,'allowlisted module name passes');
const runEmpty=()=>{const root=fs.mkdtempSync(path.join(os.tmpdir(),'rnc-'));fs.mkdirSync(path.join(root,'tools'));
  const r=cp.spawnSync('sh',[script,root],{encoding:'utf8',env:childEnv()});fs.rmSync(root,{recursive:true,force:true});return {rc:r.status,out:r.stdout+r.stderr}};
r=runEmpty();                                             ok(r.rc!==0&&/NODE-CHECKS FAILED: only 0/.test(r.out),'empty root: exit nonzero, no vacuous OK 0');
// NODE_CHECKS_MIN pin (tools/NODE_CHECKS_MIN.pin): floor from env, else pin; a pin that exists but is unreadable fails loud; no pin keeps floor 1.
function runPin(pin,env){const root=fs.mkdtempSync(path.join(os.tmpdir(),'rnc-'));fs.mkdirSync(path.join(root,'tools'));
  fs.writeFileSync(path.join(root,'tools','fake-test.js'),'process.exit(0)');
  if(pin!==null)fs.writeFileSync(path.join(root,'tools','NODE_CHECKS_MIN.pin'),pin);
  const e=Object.assign({},process.env);
  // the suite may itself be running inside a CI shard: a sub-run must not inherit the shard it is inside
  for(const k of ['NODE_CHECKS_MIN','NODE_CHECKS_SHARD','NODE_CHECKS_SHARDS','NODE_CHECKS_NAMES','NODE_CHECKS_TIMING'])delete e[k];
  Object.assign(e,env||{});
  const r=cp.spawnSync('sh',[script,root],{encoding:'utf8',env:e});fs.rmSync(root,{recursive:true,force:true});return {rc:r.status,out:r.stdout+r.stderr}};
r=runPin('# c\n99999\n');                              ok(r.rc!==0&&/at least 99999/.test(r.out),'pin 99999 above the 1 check run: exit nonzero, floor read from the pin');
r=runPin('# c\n1\n');                                 ok(r.rc===0&&/^OK 1$/m.test(r.out),'pin 1 with 1 check: exit 0');
r=runPin(' 5 \n');                                     ok(r.rc!==0&&/at least 5/.test(r.out),'pin with surrounding whitespace is read as 5');
r=runPin('99999\n',{NODE_CHECKS_MIN:'1'});             ok(r.rc===0,'env NODE_CHECKS_MIN=1 overrides a pin of 99999');
r=runPin('1\n',{NODE_CHECKS_MIN:'99999'});             ok(r.rc!==0&&/at least 99999/.test(r.out),'env NODE_CHECKS_MIN=99999 overrides a pin of 1');
r=runPin('abc\n');                                     ok(r.rc!==0&&/not a number/.test(r.out),'garbage pin: fail loud, not floor 1');
r=runPin('# only comments\n\n');                      ok(r.rc!==0&&/not a number/.test(r.out),'comment-only pin: fail loud, not floor 1');
r=runPin('');                                           ok(r.rc!==0&&/not a number/.test(r.out),'empty pin: fail loud, not floor 1');
r=runPin('abc\n',{NODE_CHECKS_MIN:'1'});               ok(r.rc===0,'garbage pin does not matter when env sets the floor');
r=runPin(null);                                         ok(r.rc===0&&/^OK 1$/m.test(r.out),'no pin file: floor 1 as before (local dev)');
console.log(bad?'FAILED '+bad:'ALL GREEN');process.exit(bad?1:0);
