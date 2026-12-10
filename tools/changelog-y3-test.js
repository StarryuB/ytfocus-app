// The CHANGELOG says ux-review Y3 (SetupFlow.setupDone: the wizard counts as done when notifications, certificate and battery are all in place) is not in this build.
// That stays true only while the code has no such rule: when Y3 lands the line must go, and this test fails until it does.
const fs=require('fs');
function check(cl,flow){
  const out=[];
  const line=(cl.split('\n').find(l=>l.startsWith('Not in this build:'))||'');
  const has=/fun setupDone\s*\(/.test(flow);
  if(has){ if(/ux-review Y3/.test(line)) out.push('Y3 is in the code (SetupFlow.setupDone) but CHANGELOG still says it is not in this build'); }
  else{
    if(!/ux-review Y3/.test(line)) out.push('Y3 is not in the code but CHANGELOG no longer lists it under "Not in this build"');
    if(!/lane\/ux-y3/.test(line)) out.push('the Y3 line must name its lane (lane/ux-y3) and say what it is');
    if(!/notifications, certificate and battery/.test(line)) out.push('the Y3 line must say the rule: done when notifications, certificate and battery are all in place');
    if(/25e93798|221d17a9/.test(line.replace(/not the Y3 rule[^.]*/,''))) out.push('25e93798 / 221d17a9 are apply() and IO changes, not Y3: they may only be named as "not the Y3 rule"');
  }
  return out;
}
const cl=fs.readFileSync('CHANGELOG.md','utf8'), flow=fs.readFileSync('app/src/main/java/com/ytfocus/app/ui/SetupFlow.kt','utf8');
let fail=0; for(const m of check(cl,flow)){fail++;console.log('FAIL',m)}
// mutations
const muts=[
 ['code gains setupDone', cl, flow+'\n fun setupDone(flag: Boolean) = flag'],
 ['line dropped', cl.replace(/ux-review Y3/g,'ux-review Z9'), flow],
 ['rule missing', cl.replace('notifications, certificate and battery','something'), flow],
 ['lane missing', cl.replace('lane/ux-y3','lane/other'), flow],
 ['wrongly credits setup-done commits', cl.replace('Not in this build:','Not in this build: (25e93798 fixed it)'), flow]];
for(const [n,c,f] of muts){ if(check(c,f).length===0){fail++;console.log('FAIL mutation survived:',n)} }
console.log(fail?'FAIL':'ALL GREEN'); process.exit(fail?1:0);
