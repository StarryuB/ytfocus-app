// privacy-sweep: what leaves the app or its private storage. Pins found by reading the source (no hole was found, so these pass at once). Source-text test (gradle paused).
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const src=walk(path.join(root,'app/src/main/java')).filter(f=>f.endsWith('.kt')).map(f=>({f:path.relative(root,f),t:fs.readFileSync(f,'utf8')}));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
ok(src.length>50,'scanned '+src.length+' source files');
const man=read('app/src/main/AndroidManifest.xml');
// exports: only the launcher activity is reachable from other apps; no provider, so no file is shared by URI
const exported=[...man.matchAll(/<(activity|service|receiver|provider)\b[^>]*?android:name="([^"]+)"[^>]*?>/g)].filter(m=>/android:exported="true"/.test(m[0])).map(m=>m[2]);
ok(exported.length===1&&exported[0]==='.MainActivity','only MainActivity is exported, found: '+exported.join(','));
ok(!/<provider/.test(man)&&!src.some(s=>/FileProvider/.test(s.t)),'no ContentProvider or FileProvider');
// clipboard and share: the app never copies or sends user data out
ok(!src.some(s=>/ClipboardManager|ClipData|ACTION_SEND\b|ACTION_SEND_MULTIPLE|EXTRA_TEXT|EXTRA_STREAM/.test(s.t)),'no clipboard write and no share intent');
// intent extras: only the public CA cert and our two own extras go out
const extras=src.flatMap(s=>s.t.split('\n').filter(l=>/putExtra\(/.test(l)).map(l=>s.f+': '+l.trim()));
const okx=l=>/KeyChain\.EXTRA_(CERTIFICATE|NAME)|EXTRA_SCREEN|EXTRA_ACTION|EXTRA_FROM_WATCHDOG|EXTRA_FROM_BOOT|Settings\.EXTRA_APP_PACKAGE|Settings\.EXTRA/.test(l);
ok(extras.length>=6&&extras.every(okx),'putExtra carries only the cert, our screen/action flags or a settings package, offenders: '+extras.filter(l=>!okx(l)).join(' | '));
// CA private key: written only to filesDir/ca (excluded from backup); never to external storage, cache or MediaStore
const keyW=src.filter(s=>/kp\.private\.encoded|\.private\.encoded|key\.encoded/.test(s.t)).map(s=>s.f);
ok(keyW.length===1&&/proxy\/Certs\.kt$/.test(keyW[0]),'the CA private key bytes are read in Certs.kt only, found: '+keyW.join(','));
ok(/File\(ctx\.applicationContext\.filesDir, "ca"\)/.test(read('app/src/main/java/com/ytfocus/app/proxy/Certs.kt')),'the CA lives in filesDir/ca');
const ce=read('app/src/main/java/com/ytfocus/app/ui/CaExport.kt');
ok(/CaInstall\.pem\(cert\)/.test(ce)&&!/private|key\.der|\.key\b/.test(ce.replace(/\/\*[\s\S]*?\*\//g,'')),'the file exported to Downloads is the public certificate only');
ok(!src.some(s=>/getExternalFilesDir|externalCacheDir|Environment\.getExternalStorage/.test(s.t)),'no app-specific external storage use');
// release logs: ProxyLog/TtfbLog/SwallowLog write only through Dbg
for(const n of ['proxy/ProxyLog.kt','proxy/TtfbLog.kt','proxy/SwallowLog.kt']){const t=read('app/src/main/java/com/ytfocus/app/'+n);ok(/Dbg\.[iwd]\(/.test(t)&&!/\bLog\.[a-z]\(/.test(t),n+' writes only through Dbg');}
ok(/FLAG_DEBUGGABLE/.test(read('app/src/main/java/com/ytfocus/app/Dbg.kt'))&&/@Volatile var on = false/.test(read('app/src/main/java/com/ytfocus/app/Dbg.kt')),'Dbg is off by default and turns on only for a debuggable app');
// no crash handler, no analytics: the system crash and ANR dialogs are the only reports
ok(!src.some(s=>/setDefaultUncaughtExceptionHandler|ApplicationExitInfo/.test(s.t)),'no crash handler and no exit-info reader');
// notification text is fixed strings; the running notice is secret on the lock screen
const svc=read('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt');
ok(/VISIBILITY_SECRET/.test(svc),'running notice is VISIBILITY_SECRET');
const nt=src.flatMap(s=>s.t.split('\n').filter(l=>/setContentText\(|setContentTitle\(|bigText\(/.test(l)).map(l=>s.f+': '+l.trim()));
ok(nt.length>=5&&nt.every(l=>/getString\(/.test(l)),'every notification title/text comes from a string resource, offenders: '+nt.filter(l=>!/getString\(/.test(l)).join(' | '));

// a direct Log call in a release build must not print an exception's text ("$e", "${e.message}", "+ e"): the text can carry a path or an address. Class name only, or the throwable as the last argument is not covered here.
const dl=src.filter(s=>!/\/Dbg\.kt$/.test(s.f)).flatMap(s=>s.t.split('\n').map((l,i)=>s.f+':'+(i+1)+': '+l.trim()).filter(l=>/\bLog\.[a-z]\(/.test(l)));
const leak=dl.filter(l=>/\$\{?e(\.message|\.toString\(\)|\.localizedMessage)?\}?[^\w]|\+\s*e(\.message)?\s*\)/.test(l));
ok(dl.length>30,'scanned '+dl.length+' direct Log calls');
ok(leak.length===0,'no direct Log call prints the exception text, offenders: '+leak.join(' | '));
// backup: every domain of the rules file is excluded, in both sections
const dx=read('app/src/main/res/xml/data_extraction_rules.xml');
for(const sec of ['cloud-backup','device-transfer']){const b=(dx.match(new RegExp('<'+sec+'>([\\s\\S]*?)</'+sec+'>'))||[])[1]||'';
 ok(['external','device_root','device_file'].every(d=>b.includes('<exclude domain="'+d+'"/>')),sec+' excludes external, device_root, device_file');}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
