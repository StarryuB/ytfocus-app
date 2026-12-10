// run-parity-skips: the runner says how many gates it skipped, finds the repo's own jsdom for plain require('jsdom') tests, and no test hard-codes a machine path.
const fs=require('fs'),path=require('path'),cp=require('child_process');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const flat=s=>s.replace(/\s+/g,'');
const rp=flat(rd('tools/run-parity.sh'));
ck('live skip is counted',rp.includes(flat('echo "SKIP $x (live, use --live)"; skipped=$((skipped+1)); continue;')));
ck('skipped starts at 0',rp.includes('skipped=0'));
ck('TOTAL line prints skipped=N',rp.includes(flat('echo "PARITY TOTAL pass=$pass fail=$fail probes=$probes skipped=$skipped (')));
ck('TOTAL line names the skipped list',rp.includes('PARITYSKIPPED'));
ck('NODE_PATH gets the repo jsdom dir',rp.includes(flat('tests/dom-regression/node_modules/jsdom ] && case ":$NODE_PATH:" in *":$PWD/tests/dom-regression/node_modules:"*) ;; *) export NODE_PATH="$PWD/tests/dom-regression/node_modules${NODE_PATH:+:$NODE_PATH}" ;; esac')));
ck('missing jsdom warns with a count and says FAIL, not skipped',rp.includes('jsdomtestswillFAIL(notskipped)')&&/JSDOM_TESTS=\$\(grep-l/.test(rp));
for(const f of fs.readdirSync(path.join(R,'tools')).filter(f=>/-test\.js$/.test(f)))
  ck('no machine path in tools/'+f,!/\/data\/ytfocus-build/.test(rd('tools/'+f)));
const have=fs.existsSync(path.join(R,'tests/dom-regression/node_modules/jsdom'));
for(const t of ['hero-card','channel-card-show']){
  if(!have){ck('SKIPPED (no repo jsdom) '+t,true);continue;}
  const env={...process.env};delete env.NODE_PATH;delete env.JSDOM_PATH;
  const r=cp.spawnSync('node',[path.join(R,'tools',t+'-test.js')],{env,encoding:'utf8',timeout:120000});
  ck(t+' runs without NODE_PATH (exit 0)',r.status===0);
}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
