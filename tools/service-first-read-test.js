// service-first-read: order and strictness of the service's first config apply (Kotlin is not run: scan of YtVpnService.kt).
// 1. onCreate applies the stored config (bounded 2 s read) BEFORE the follower starts, and both come before onStartCommand builds the proxy (ensureProxy), so the proxy never starts without having tried the store.
// 2. The first read is STRICT (configFlowStrict): a failed read throws, runCatching logs it, and FilterConfig keeps what it had. The lenient configFlow emits the defaults on a failed read, and update(defaults) then overwrites the last good Config when the service restarts inside a surviving process (watchdog restart after the service died).
// 3. The read is bounded (withTimeoutOrNull) so the main thread is never held by a read that does not answer.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const s=fs.readFileSync(path.join(R,'app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt'),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const iFirst=s.indexOf('runBlocking { kotlinx.coroutines.withTimeoutOrNull(2_000L)'),iFollow=s.indexOf('SettingsStore.followConfig('),iOnStart=s.indexOf('override fun onStartCommand'),iEnsure=s.indexOf('val proxyOk = ensureProxy()');
ck('scan: markers found',iFirst>0&&iFollow>0&&iOnStart>0&&iEnsure>0);
ck('order: first apply < follower < onStartCommand < ensureProxy',iFirst<iFollow&&iFollow<iOnStart&&iOnStart<iEnsure);
const line=s.slice(s.lastIndexOf('\n',iFirst)+1,s.indexOf('\n',iFirst));
ck('first read is bounded (withTimeoutOrNull 2000)',/withTimeoutOrNull\(2_000L\)/.test(line));
ck('first read applies through FilterConfig.update',/FilterConfig\.update\(it\)/.test(line));
ck('first read is STRICT (configFlowStrict), not the lenient configFlow: '+line.trim().slice(0,150),/Settings\.configFlowStrict\(/.test(line)&&!/Settings\.configFlow\(/.test(line));
ck('the follower uses the strict flow',/followConfig\(sc, Settings\.configFlowStrict\(/.test(s));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
