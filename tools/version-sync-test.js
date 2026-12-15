// versionName/versionCode in app/build.gradle.kts must agree with every place that states the current build: CHANGELOG newest versioned heading,
// RELEASE_NOTES_<ver>(.vi).md title, STATUS.md "Current RC", RC_CHECKLIST (EN, VI) and RC_STATUS. Historical rig-run records and the 1.0 release target are not touched.
const fs=require('fs');
const rd=f=>fs.readFileSync(f,'utf8');
function tuple(v){return v.split('.').map(Number)}
function gt(a,b){const x=tuple(a),y=tuple(b);for(let i=0;i<Math.max(x.length,y.length);i++){if((x[i]||0)!==(y[i]||0))return (x[i]||0)>(y[i]||0)}return false}
function check(f){
  const out=[]; const g=f.gradle;
  const vc=(g.match(/versionCode\s*=\s*(\d+)/)||[])[1], vn=(g.match(/versionName\s*=\s*"([^"]+)"/)||[])[1];
  if(!vc||!vn) return ['build.gradle.kts: versionCode or versionName not found'];
  const heads=[...f.changelog.matchAll(/^## (\d+\.\d+) \(versionCode (\d+)/mg)].map(m=>[m[1],m[2]]);
  if(!heads.length) out.push('CHANGELOG has no "## N.NN (versionCode N" heading');
  else{
    const top=heads[0]; // the newest release is the first section in the file: 1.0 is the launch build after the 1.67 line
    if(top[0]!==vn||top[1]!==vc) out.push(`CHANGELOG newest heading is ${top[0]} (versionCode ${top[1]}), build.gradle.kts says ${vn} / ${vc}`);
    const maxvc=Math.max(...heads.map(h=>+h[1])); if(maxvc!==+vc) out.push(`CHANGELOG highest versionCode ${maxvc} != ${vc}`);
  }
  if(!(f.rn.split('\n')[0]||'').includes('YTFocus '+vn+' ')) out.push(`RELEASE_NOTES_${vn}.md title does not name ${vn}`);
  if(f.rnvi && !(f.rnvi.split('\n')[0]||'').includes('YTFocus '+vn+' ')) out.push(`RELEASE_NOTES_${vn}.vi.md title does not name ${vn}`);
  let m=f.status.match(/Current RC: (\d+\.\d+) vc(\d+)/); if(!m) out.push('STATUS.md has no "Current RC: N.NN vcN"'); else if(m[1]!==vn||m[2]!==vc) out.push(`STATUS.md says ${m[1]} vc${m[2]}, build says ${vn} vc${vc}`);
  m=f.rc.match(/it is (\d+) at (\d+\.\d+)/); if(!m) out.push('RC_CHECKLIST.md has no "it is N at V"'); else if(m[1]!==vc||m[2]!==vn) out.push(`RC_CHECKLIST.md says versionCode ${m[1]} at ${m[2]}, build says ${vc} at ${vn}`);
  m=f.rcvi.match(/\((\d+\.\d+) là (\d+)\)/); if(!m) out.push('RC_CHECKLIST.vi.md has no "(V là N)"'); else if(m[1]!==vn||m[2]!==vc) out.push(`RC_CHECKLIST.vi.md says ${m[1]} là ${m[2]}, build says ${vn} / ${vc}`);
  m=f.rcs.match(/hiện versionCode (\d+), versionName ([\d.]+)/); if(!m) out.push('RC_STATUS.md has no "hiện versionCode N, versionName V"'); else if(m[1]!==vc||m[2]!==vn) out.push(`RC_STATUS.md says versionCode ${m[1]} / ${m[2]}, build says ${vc} / ${vn}`);
  return out;
}
const gradle=rd('app/build.gradle.kts'); const vn0=(gradle.match(/versionName\s*=\s*"([^"]+)"/)||[])[1];
const real={gradle,changelog:rd('CHANGELOG.md'),rn:rd(`docs/RELEASE_NOTES_${vn0}.md`),rnvi:(fs.existsSync(`docs/RELEASE_NOTES_${vn0}.vi.md`)?rd(`docs/RELEASE_NOTES_${vn0}.vi.md`):''),status:rd('STATUS.md'),rc:rd('docs/RC_CHECKLIST.md'),rcvi:rd('docs/RC_CHECKLIST.vi.md'),rcs:rd('docs/RC_STATUS.md')};
let fail=0; for(const m of check(real)){fail++;console.log('FAIL',m)}
const mut=(k,fn)=>{const r={...real};r[k]=fn(real[k]);if(r[k]===real[k]){fail++;console.log('FAIL mutation did not change',k);return}
  if(check(r).length===0){fail++;console.log('FAIL mutation survived',k,fn.toString().slice(0,60))}};
// The mutations take their values from the tree, so a release bump does not turn this gate red
// for the wrong reason (the literals used to be the version of the day).
const vnNext=v=>{const p=v.split('.').map(Number);p[p.length-1]+=1;return p.join('.')};
const vnPrev=v=>{const p=v.split('.').map(Number);p[p.length-1]-=1;return p.join('.')};
const vc0=(gradle.match(/versionCode\s*=\s*(\d+)/)||[])[1];
mut('gradle',x=>x.replace(`versionCode = ${vc0}`,`versionCode = ${vc0-1}`));
mut('gradle',x=>x.replace(`versionName = "${vn0}"`,`versionName = "${vnNext(vn0)}"`));
mut('changelog',x=>x.replace(`## ${vn0} (versionCode ${vc0}`,`## ${vn0} (versionCode ${vc0-1}`));
mut('changelog',x=>x+`\n## ${vnNext(vn0)} (versionCode ${vc0+1})\n`);
mut('rn',x=>x.replace(`YTFocus ${vn0} `,`YTFocus ${vnPrev(vn0)} `));
if(real.rnvi) mut('rnvi',x=>x.replace(`YTFocus ${vn0} `,`YTFocus ${vnPrev(vn0)} `));  // a tree with no .vi notes has nothing to mutate
mut('status',x=>x.replace(`Current RC: ${vn0} vc${vc0}`,`Current RC: ${vn0} vc${vc0-1}`));
mut('rc',x=>x.replace(`it is ${vc0} at ${vn0}`,`it is ${vc0-1} at ${vn0}`));
mut('rcvi',x=>x.replace(`(${vn0} là ${vc0})`,`(${vn0} là ${vc0-1})`));
mut('rcs',x=>x.replace(`hiện versionCode ${vc0}, versionName ${vn0}`,`hiện versionCode ${vc0-1}, versionName ${vn0}`));
console.log(fail?'FAIL':'ALL GREEN'); process.exit(fail?1:0);
