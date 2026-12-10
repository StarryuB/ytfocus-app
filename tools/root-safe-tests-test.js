// Permission-based tests must skip cleanly as root and must not let a probe throw on a normal user; the stale good copy must not leak between cases.
const fs=require('fs'),path=require('path');
const T='app/src/test/java/com/ytfocus/app/';
function flat(s){return s.replace(/\/\*[\s\S]*?\*\//g,'').replace(/^\s*\/\/.*$/mg,'').replace(/\s+/g,'')}
const rd=f=>flat(fs.readFileSync(path.join(T,f),'utf8'));
function walk(d,o=[]){for(const e of fs.readdirSync(d,{withFileTypes:true})){const p=path.join(d,e.name);if(e.isDirectory())walk(p,o);else if(/Test\.kt$/.test(e.name))o.push(p)}return o}
function checks(r){
  const out=[];
  out.push(['helper reads effective uid',/\/proc\/self\/status/.test(r.perms)&&/Uid:/.test(r.perms)&&/\[2\]=="0"/.test(r.perms)]);
  out.push(['helper skips as root and catches IOException',/if\(isRoot\(\)\)returnfalse/.test(r.perms)&&/catch\(_:java\.io\.IOException\)\{false\}/.test(r.perms)]);
  out.push(['FilterResetFailure uses Perms.createBlocked twice',(r.frf.match(/assumeTrue\("[^"]*",Perms\.createBlocked\(/g)||[]).length===2]);
  out.push(['FilterResetFailure has no raw createNewFile',!/createNewFile/.test(r.frf)]);
  out.push(['SettingsStoreHostile deletes the good copy per case',/file\.delete\(\);File\(dir,"ytfocus_prefs\.bak"\)\.delete\(\);backups\(\)/.test(r.ssh)]);
  out.push(['SettingsStoreHostile probe goes through Perms',/readOnlyDirIsEnforced\(\):Boolean\{dir\.setWritable\(false\);returncom\.ytfocus\.app\.Perms\.createBlocked\(dir\)\}/.test(r.ssh)]);
  out.push(['FileWritersHostile isRoot is euid based',/valisRoot=com\.ytfocus\.app\.Perms\.isRoot\(\)/.test(r.fw)]);
  const bad=[];
  for(const f of walk('app/src/test')){const s=fs.readFileSync(f,'utf8');const fl=flat(s);
    if(/createNewFile\(\)/.test(s)&&/assumeTrue\([^)]*createNewFile/.test(fl)) bad.push(f+': raw createNewFile inside assume');
    if(/setWritable\(false\)|setReadable\(false\)/.test(s)&&!/Perms\.|assume/.test(fl)&&!/Perms\.kt$/.test(f)) bad.push(f+': permission test without root guard');
  }
  out.push(['no test probes with raw createNewFile in assume / unguarded chmod: '+bad.join(';'),bad.length===0]);
  return out;
}
const real={perms:rd('Perms.kt'),frf:rd('inject/FilterResetFailureTest.kt'),ssh:rd('data/SettingsStoreHostileTest.kt'),fw:rd('inject/FileWritersHostileTest.kt')};
let fail=0;
for(const [n,ok] of checks(real)){if(!ok){fail++;console.log('FAIL',n)}}
// mutations must each be caught
const muts=[
 ['perms',x=>x.replace('[2]','[1]')],['perms',x=>x.replace(/if\(isRoot\(\)\)returnfalse/,'')],['perms',x=>x.replace('catch(_:java.io.IOException){false}','catch(_:IllegalStateException){false}')],
 ['frf',x=>x.replace('Perms.createBlocked(dir)','!File(dir,"probe").createNewFile()')],['frf',x=>x.replace('Perms.createBlocked(ro)','true')],
 ['ssh',x=>x.replace('File(dir,"ytfocus_prefs.bak").delete();','')],['ssh',x=>x.replace('com.ytfocus.app.Perms.createBlocked(dir)','true')],
 ['fw',x=>x.replace('com.ytfocus.app.Perms.isRoot()','System.getProperty("user.name")=="root"')]];
for(const [k,m] of muts){const r={...real};r[k]=m(real[k]);if(r[k]===real[k]){fail++;console.log('FAIL mutation did not change',k);continue}
  if(checks(r).every(c=>c[1])){fail++;console.log('FAIL mutation survived',k,m.toString())}}
console.log(fail?'FAIL':'ALL GREEN');process.exit(fail?1:0);
