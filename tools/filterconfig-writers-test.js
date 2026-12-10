// filterconfig-writers: FilterConfig.current has ONE writer that may loosen nothing: the service (a one-shot lenient read at start, then the STRICT follower that keeps the last good Config on a read error).
// A screen that pushes its own Config into it is wrong: collectAsState(initial = Config()) emits the defaults (no keywords, no toggles) first, and the lenient configFlow emits the defaults again on a failed read, while the strict follower applies nothing, so the filter stays loosened.
// Scan of app/src/main (Kotlin is not run): FilterConfig.update( may be called only from YtVpnService.kt, the Settings.kt default argument of followConfig, and FilterConfig.kt itself.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const walk=d=>fs.readdirSync(path.join(R,d),{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(d+'/'+e.name):[d+'/'+e.name]);
const kt=walk('app/src/main').filter(f=>f.endsWith('.kt'));
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
ck('scan: found Kotlin files',kt.length>20);
const ALLOWED=['vpn/YtVpnService.kt','data/Settings.kt','inject/FilterConfig.kt'];
const bad=[];let seen=0;
for(const f of kt){const s=fs.readFileSync(path.join(R,f),'utf8');const n=(s.match(/FilterConfig\.update\(/g)||[]).length;if(!n)continue;seen+=n;
  if(!ALLOWED.some(a=>f.endsWith('/'+a)))bad.push(f.split('/').pop()+' x'+n);}
ck('scan: the service still applies the config (YtVpnService.kt)',/FilterConfig\.update\(/.test(fs.readFileSync(path.join(R,'app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt'),'utf8')));
ck('no screen or other file writes FilterConfig: '+bad.join(', '),bad.length===0);
console.log(fail?fail+' FAILED':'ALL GREEN ('+seen+' update call sites, all allowed)');process.exit(fail?1:0);
