// gate-failloud: the release-gate scripts (run-rc.sh, run-parity.sh, splice-diff-run.sh) must fail loudly. Each case builds a throw-away tree with stubs and runs copies of the real scripts. Prints ok/FAIL lines and ALL GREEN.
const fs=require('fs'),path=require('path'),os=require('os'),cp=require('child_process');
const R=path.join(__dirname,'..');
let fail=0;const ck=(n,ok,why)=>{if(!ok){fail++;console.log('FAIL',n,why?'| '+String(why).replace(/\s+/g,' ').slice(0,300):'');}else console.log('ok',n);};
const tmp=fs.mkdtempSync(path.join(os.tmpdir(),'gate-failloud-'));
const w=(p,s)=>{fs.mkdirSync(path.dirname(p),{recursive:true});fs.writeFileSync(p,s,{mode:0o755});};
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
// the caller's gate env (run-rc.sh exports PARITY_STRICT_SKIP=1, YTF_REQUIRE_REAL=1, a pinned PARITY_MIN_PASS) must not leak into the stub trees: each case sets what it needs
const CLEAN=Object.fromEntries(Object.entries(process.env).filter(([k])=>!/^(PARITY_|YTF_|RC_|STUB_|JSDOM_PATH$)/.test(k)));
const sh=(cwd,script,env)=>cp.spawnSync('bash',[script],{cwd,encoding:'utf8',timeout:90000,env:{...CLEAN,...env}});
const outOf=r=>(r.stdout||'')+(r.stderr||'');

// ---- run-parity.sh: stub python3 (exit 0, optional failing --list-probes) and stub node tests; no real tests are run
function parityTree(name,tests){
  const t=path.join(tmp,name);
  w(path.join(t,'tools/run-parity.sh'),rd('tools/run-parity.sh'));
  w(path.join(t,'bin/python3'),'#!/bin/sh\ncase " $* " in *" --list-probes "*) [ -n "$STUB_LISTPROBES_RC" ] && exit "$STUB_LISTPROBES_RC";; esac\nexit 0\n');
  w(path.join(t,'jsdom/package.json'),'{}');
  for(const [f,s] of Object.entries(tests||{}))w(path.join(t,f),s);
  return t;
}
const parity=(t,env)=>sh(t,'tools/run-parity.sh',{PATH:path.join(t,'bin')+':'+process.env.PATH,JSDOM_PATH:path.join(t,'jsdom'),PARITY_MIN_PASS:'0',PARITY_TIMEOUT:'30',...env});
{ // M1
  const t=parityTree('m1');
  let r=parity(t,{});
  ck('M1 control: python stub ok, --list-probes rc 0 => parity passes',r.status===0&&/PARITY ALL PASS/.test(r.stdout),outOf(r));
  r=parity(t,{STUB_LISTPROBES_RC:'5'});
  ck('M1 --list-probes failing makes run-parity fail (probes would count as passes)',r.status!==0&&/list-probes/.test(outOf(r)),'status '+r.status+' '+outOf(r).slice(-200));
}
{ // M4
  const t=parityTree('m4',{'tools/x-test.js':'console.log("  SKIPPED: no clone here");\n'});
  let r=parity(t,{});
  ck('M4 indented SKIPPED: is counted as skipped (normal mode)',r.status===0&&/^SKIPPED tools\/x-test\.js/m.test(r.stdout)&&/skipped=1/.test(r.stdout)&&!/PASS tools\/x-test\.js/.test(r.stdout),outOf(r));
  r=parity(t,{PARITY_STRICT_SKIP:'1'});
  ck('M4 indented SKIPPED: fails in strict mode',r.status!==0&&/skipped \(PARITY_STRICT_SKIP\)/.test(r.stdout),'status '+r.status+' '+outOf(r));
  const t2=parityTree('m4b',{'tools/y-test.js':'console.log("SKIPPED: no clone here");\n'});
  r=parity(t2,{PARITY_STRICT_SKIP:'1'});
  ck('M4 control: unindented SKIPPED: still fails in strict mode',r.status!==0&&/skipped \(PARITY_STRICT_SKIP\)/.test(r.stdout),outOf(r));
}

{ // M6: the PARITY_MIN_PASS floor (a glob that matched nothing must not read green). One stub test passes; the 20 stubbed python checks pass too.
  const t=parityTree('m6',{'tools/ok-test.js':'console.log("ok 1 pass");\n'});
  let r=parity(t,{PARITY_MIN_PASS:'5'});
  ck('M6 control: floor below the pass count => parity passes',r.status===0&&/PARITY ALL PASS/.test(r.stdout),outOf(r));
  r=parity(t,{PARITY_MIN_PASS:'9999'});
  ck('M6 floor above the pass count => parity fails with "expected at least"',r.status!==0&&/expected at least 9999/.test(r.stdout)&&!/PARITY ALL PASS/.test(r.stdout),'status '+r.status+' '+outOf(r).slice(-200));
  r=parity(t,{PARITY_MIN_PASS:''});
  ck('M6 default floor (no override) fails a tree with only a handful of gates',r.status!==0&&/expected at least/.test(r.stdout),'status '+r.status+' '+outOf(r).slice(-200));
}

{ // tail of a failing test's output
  const t=parityTree('tail',{'tools/red-test.js':'for(let i=1;i<=20;i++)console.log("out line "+i);console.log("FAIL boom");process.exit(1);\n','tools/green-test.js':'console.log("green-marker-77");console.log("ran 1 cases");\n'});
  const r=parity(t,{});
  ck('TAIL a failing test prints the last 15 lines of its output',r.status!==0&&/FAIL tools\/red-test\.js/.test(r.stdout)&&/out line 20$/m.test(r.stdout)&&/FAIL boom/.test(r.stdout)&&/out line 7$/m.test(r.stdout)&&!/out line 6$/m.test(r.stdout),'status '+r.status+' '+outOf(r).slice(-400));
  ck('TAIL a passing test prints none of its output',/PASS tools\/green-test\.js/.test(r.stdout)&&!/green-marker-77/.test(r.stdout),outOf(r).slice(-300));
}

{ // TMO: PARITY_TIMEOUT_STRINGS_QUOTES (default 300) applies to strings-quotes-test.js only; every other test keeps PARITY_TIMEOUT. Stub tests take 3 s, PARITY_TIMEOUT=1.
  const slow='setTimeout(()=>console.log("ok 1 pass"),3000);\n';
  const t=parityTree('tmo',{'tools/strings-quotes-test.js':slow,'tools/slow-test.js':slow});
  let r=parity(t,{PARITY_TIMEOUT:'1'});
  ck('TMO default: strings-quotes-test outlives PARITY_TIMEOUT=1 (own default 300) and passes',/^PASS tools\/strings-quotes-test\.js/m.test(r.stdout),outOf(r).slice(-300));
  ck('TMO default: another test is cut at PARITY_TIMEOUT=1 (rc=124)',/^FAIL tools\/slow-test\.js \(rc=124/m.test(r.stdout),outOf(r).slice(-300));
  r=parity(t,{PARITY_TIMEOUT:'1',PARITY_TIMEOUT_STRINGS_QUOTES:'1'});
  ck('TMO PARITY_TIMEOUT_STRINGS_QUOTES=1 cuts strings-quotes-test (rc=124)',/^FAIL tools\/strings-quotes-test\.js \(rc=124/m.test(r.stdout),outOf(r).slice(-300));
  r=parity(t,{PARITY_TIMEOUT:'1',PARITY_TIMEOUT_STRINGS_QUOTES:'10'});
  ck('TMO PARITY_TIMEOUT_STRINGS_QUOTES=10 does not rescue another test',/^PASS tools\/strings-quotes-test\.js/m.test(r.stdout)&&/^FAIL tools\/slow-test\.js \(rc=124/m.test(r.stdout),outOf(r).slice(-300));
}

// ---- splice-diff-run.sh: stub node; the aggregator (agg.mjs) exits with STUB_AGG_RC
{ // H1
  const t=path.join(tmp,'h1');
  const s=rd('tests/dom-regression/splice-diff-run.sh').split('/tmp/splice-diff').join(path.join(t,'sd'));
  w(path.join(t,'tests/dom-regression/splice-diff-run.sh'),s);
  w(path.join(t,'tests/dom-regression/splice-diff-test.mjs'),'//stub\n');
  w(path.join(t,'tests/dom-regression/splice-diff-agg.mjs'),'//stub\n');
  w(path.join(t,'bin/node'),'#!/bin/sh\ncase "$1" in *agg.mjs) echo "agg crashed (stub)" >&2; exit "${STUB_AGG_RC:-0}";; esac\nexit 0\n');
  const go=env=>sh(t,'tests/dom-regression/splice-diff-run.sh',{PATH:path.join(t,'bin')+':'+process.env.PATH,...env});
  let r=go({});
  ck('H1 control: chunks and aggregator ok => exit 0',r.status===0,outOf(r));
  r=go({STUB_AGG_RC:'3'});
  ck('H1 an aggregator crash (exit 3) fails the splice run',r.status!==0,'status '+r.status+' '+outOf(r));
}

// ---- run-rc.sh: stub run-parity.sh (prints the PARITY_MIN_PASS it received) and a stub dom-perf test
function rcTree(name,domPerf){
  const t=path.join(tmp,name);
  w(path.join(t,'tools/run-rc.sh'),rd('tools/run-rc.sh'));
  w(path.join(t,'tools/run-parity.sh'),'#!/bin/bash\necho "STUB-PARITY MINP=${PARITY_MIN_PASS-unset} STRICT=$(printenv PARITY_STRICT_SK'+'IP || echo unset)"\nexit 0\n');
  w(path.join(t,'tools/dom-perf-test.js'),domPerf);
  w(path.join(t,'real/real1/f.txt'),'x\n');
  w(path.join(t,'load'),'0.10 0.10 0.10 1/100 1\n');
  return t;
}
const rc=(t,env)=>sh(t,'tools/run-rc.sh',{YTF_REAL_DIR:path.join(t,'real'),RC_LOADAVG_FILE:path.join(t,'load'),PARITY_TIMEOUT:'30',...env});
{ // M2 + M3
  let t=rcTree('rc-ok','console.log("PASS dom-perf (stub)");console.log("ran 3 cases");\n');
  let r=rc(t,{});
  ck('M3 control: a clean dom-perf run => RC ALL PASS',r.status===0&&/RC ALL PASS/.test(r.stdout),outOf(r));
  r=rc(t,{PARITY_MIN_PASS:'0'});
  const m=/MINP=(\d+)/.exec(r.stdout);
  ck('M2 run-rc does not honor a PARITY_MIN_PASS override (pinned value is passed on)',!!m&&+m[1]>=100&&r.status===0,outOf(r));
  // M5: the release gate must turn the strict flag on itself, whatever the caller exported (a test that cannot run must fail the RC gate)
  r=rc(t,{});
  ck('M5 run-rc turns strict mode on for run-parity',/STRICT=1\b/.test(r.stdout)&&r.status===0,outOf(r));
  r=rc(t,{PARITY_STRICT_SKIP:'0'});
  ck('M5 run-rc overrides a caller strict=0 (strict stays on)',/STRICT=1\b/.test(r.stdout)&&r.status===0,outOf(r));
  const bad={'empty output':'','SKIPPED line':'console.log("SKIPPED: no browser");\n','indented SKIPPED line':'console.log("  SKIPPED: no browser");\n','zero-cases line':'console.log("ran 0 cases");\n','zero-pass line':'console.log("0 pass");\n'};
  for(const [k,src] of Object.entries(bad)){
    t=rcTree('rc-'+k.replace(/\W/g,'_'),src);
    r=rc(t,{});
    ck('M3 dom-perf with '+k+' fails the RC gate',r.status!==0&&/RC FAILED: tools\/dom-perf-test\.js/.test(r.stdout)&&!/RC ALL PASS/.test(r.stdout),'status '+r.status+' '+outOf(r));
  }
}
try{fs.rmSync(tmp,{recursive:true,force:true});}catch(e){}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
