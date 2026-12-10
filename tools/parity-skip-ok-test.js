// parity-skip-ok: a test that cannot run on this machine says "SKIPPED:" and the runner counts it as skipped (not pass, not fail); run-rc.sh makes it a failure.
const fs=require('fs'),path=require('path'),cp=require('child_process');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const flat=s=>s.replace(/\s+/g,'');
const rp=flat(rd('tools/run-parity.sh')),rc=flat(rd('tools/run-rc.sh'));
ck('runner: only SKIP as a word fails, SKIPPED: is its own case',rp.includes(flat("^\\s*SKIP([^P]|$)"))&&rp.includes(flat("grep -qE '^\\s*SKIPPED:'")));
ck('runner: skipped test is counted, not passed',rp.includes(flat('echo "SKIPPED $x')) && rp.includes(flat('skipped=$((skipped+1))')));
ck('runner: PARITY_STRICT_SKIP turns it into a failure',rp.includes('PARITY_STRICT_SKIP'));
ck('run-rc.sh sets PARITY_STRICT_SKIP=1',rc.includes('exportPARITY_STRICT_SKIP=1'));
ck('dry-run test prints SKIPPED: when there is no clone',/console\.log\("SKIPPED: /.test(rd('tools/dry-run-release-test.js')));
const env={...process.env,YTF_FILTERS_REPO:path.join(R,'no-such-clone-dir')};
const r=cp.spawnSync('node',[path.join(R,'tools/dry-run-release-test.js')],{env,encoding:'utf8',timeout:120000});
ck('dry-run test without a clone: exit 0',r.status===0);
ck('dry-run test without a clone: a line starts with SKIPPED:',/^SKIPPED:/m.test(r.stdout));
ck('dry-run test without a clone: no line starts with SKIP and a space',!/^\s*SKIP[ :]/mi.test(r.stdout.replace(/^SKIPPED:.*$/mg,'')));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
