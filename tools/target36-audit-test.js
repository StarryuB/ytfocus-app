// target36-behavior-audit: source-text pins for the Android 14/15/16 behavior changes that matter to this VPN app (targetSdk 36). No device, gradle paused. Run: node tools/target36-audit-test.js
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const src=walk(path.join(root,'app/src/main/java')).filter(f=>f.endsWith('.kt')).map(f=>({f:path.relative(root,f),t:fs.readFileSync(f,'utf8')}));
const all=src.map(s=>s.t).join('\n');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const man=read('app/src/main/AndroidManifest.xml'),gr=read('app/build.gradle.kts');
ok(src.length>50,'scanned '+src.length+' source files');
ok(/targetSdk = 36/.test(gr)&&/compileSdk = 36/.test(gr),'targetSdk and compileSdk are 36');
// edge-to-edge (enforced at 35, opt-out removed at 36): no opt-out; every screen goes through PageScaffold, which pads by safeDrawing
const res=walk(path.join(root,'app/src/main/res')).filter(f=>/themes\.xml$/.test(f)).map(f=>fs.readFileSync(f,'utf8')).join('\n');
ok(!/windowOptOutEdgeToEdgeEnforcement/.test(res+man),'no edge-to-edge opt-out attribute');
ok(/safeDrawingPadding\(\)/.test(read('app/src/main/java/com/ytfocus/app/ui/Page.kt')),'PageScaffold pads by safeDrawing (status bar, navigation bar, cutout, keyboard)');
const main=read('app/src/main/java/com/ytfocus/app/MainActivity.kt');
const screens=[...main.matchAll(/"(\w+)" -> (\w+)\(/g)].map(m=>m[2]);
const ui=walk(path.join(root,'app/src/main/java/com/ytfocus/app/ui')).filter(f=>f.endsWith('.kt')).map(f=>fs.readFileSync(f,'utf8')).join('\n');
ok(screens.length>=9&&screens.every(n=>new RegExp('fun '+n+'\\(').test(ui)),'every screen composable named in MainActivity is in ui/: '+screens.join(','));
ok(!/\b(AlertDialog|ModalBottomSheet|Popup|Dialog)\(/.test(all),'no dialog or sheet window that would need its own insets');
ok(!/windowSoftInputMode/.test(man),'no windowSoftInputMode (the keyboard is handled by safeDrawing/imePadding)');
// predictive back (default on at 36): BackHandler only; no onBackPressed override, no KEYCODE_BACK, no opt-out
ok(!/enableOnBackInvokedCallback="false"/.test(man),'no opt-out of predictive back');
ok(!/override fun onBackPressed|KEYCODE_BACK|OnBackPressedCallback\(/.test(all)&&/BackHandler\(/.test(all),'back is handled with Compose BackHandler only');
// large screens (36 ignores orientation and resizability limits at >= 600 dp)
ok(!/screenOrientation|resizeableActivity|maxAspectRatio|minAspectRatio|setRequestedOrientation/.test(man+all),'no orientation/resizability/aspect-ratio restriction to be ignored');
// foreground service: type, permission, special-use property
const svc=(man.match(/<service[\s\S]*?<\/service>/)||[''])[0];
const types=((svc.match(/foregroundServiceType="([^"]+)"/)||[])[1]||'').split('|');
ok(types.length===2&&types.includes('systemExempted')&&types.includes('specialUse'),'service types are systemExempted|specialUse, found '+types.join('|'));
ok(/FOREGROUND_SERVICE_SYSTEM_EXEMPTED/.test(man)&&/FOREGROUND_SERVICE_SPECIAL_USE/.test(man)&&/uses-permission android:name="android\.permission\.FOREGROUND_SERVICE"/.test(man),'a FOREGROUND_SERVICE_* permission is declared for each type');
ok(/PROPERTY_SPECIAL_USE_FGS_SUBTYPE/.test(svc),'specialUse has its PROPERTY_SPECIAL_USE_FGS_SUBTYPE explanation');
const used=[...all.matchAll(/FOREGROUND_SERVICE_TYPE_(\w+)/g)].map(m=>m[1]);
ok(used.length>=2&&used.every(u=>u==='SYSTEM_EXEMPTED'||u==='SPECIAL_USE'),'startForeground passes only types declared in the manifest, found '+used.join(','));
ok(!/dataSync|mediaPlayback|phoneCall|mediaProjection|microphone|camera"|mediaProcessing/.test(svc+man.replace(/<queries>[\s\S]*?<\/queries>/,''))&&!/onTimeout\(/.test(all),'no dataSync/mediaProcessing type: no 6-hour FGS timeout, and no type refused from a boot receiver');
ok(/foregroundServiceType="systemExempted\|specialUse"/.test(man)&&/startForegroundCompat/.test(all)&&/if \(android\.os\.Build\.VERSION\.SDK_INT < 34\)/.test(all),'API 34+ passes a type, older API uses the manifest type');
// boot and package replaced: receivers, not exported, start the service through the guarded helper
for(const r of ['BootReceiver','ReplaceReceiver']){const m=man.match(new RegExp('<receiver android:name="\\.vpn\\.'+r+'"[^>]*>'));ok(m&&/android:exported="false"/.test(m[0]),r+' is declared and not exported');}
ok(/BootStart\.run\(/.test(all),'boot and update starts go through BootStart.run (failure falls back to an alarm and an alert)');
// intents and components
const comps=[...man.matchAll(/<(activity|service|receiver)\b[\s\S]*?(?:\/>|<\/\1>)/g)].map(m=>m[0]);
ok(comps.length===6&&comps.every(c=>/android:exported="(true|false)"/.test(c)),'every component declares android:exported, found '+comps.length);
ok(comps.filter(c=>/android:exported="true"/.test(c)).length===1,'one exported component (the launcher activity)');
const pis=[];for(const s of src){const re=/PendingIntent\.get(Activity|Service|Broadcast|ForegroundService)\(/g;let m;while((m=re.exec(s.t))){let d=1,i=m.index+m[0].length;while(i<s.t.length&&d>0){if(s.t[i]==='(')d++;else if(s.t[i]===')')d--;i++;}pis.push(s.f+': '+s.t.slice(m.index,i).replace(/\s+/g,' '));}}
ok(pis.length>=5&&pis.every(p=>/FLAG_IMMUTABLE/.test(p)&&!/FLAG_MUTABLE/.test(p)),'all '+pis.length+' PendingIntents are immutable, offenders: '+pis.filter(p=>!/FLAG_IMMUTABLE/.test(p)).join(' | '));
for(const s of src)for(const m of s.t.matchAll(/^.*(?<![\w])registerReceiver\(.*$/gm))ok(/RECEIVER_NOT_EXPORTED|else registerReceiver/.test(m[0]),'registerReceiver in '+s.f+' passes RECEIVER_NOT_EXPORTED on API 33+');
// notifications and alarms
ok(/uses-permission android:name="android\.permission\.POST_NOTIFICATIONS"/.test(man)&&/ActivityResultContracts\.RequestPermission/.test(all)&&/POST_NOTIFICATIONS/.test(read('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt')),'POST_NOTIFICATIONS declared and asked (setup step and app start after setup)');
ok(/USE_EXACT_ALARM/.test(man)&&/SCHEDULE_EXACT_ALARM" android:maxSdkVersion="32"/.test(man),'exact alarm: USE_EXACT_ALARM (auto-granted) plus SCHEDULE_EXACT_ALARM up to API 32');
// cleartext: platform default (blocked) stays; no override
ok(!/usesCleartextTraffic|networkSecurityConfig|cleartextTrafficPermitted/.test(man+res)&&!walk(path.join(root,'app/src/main/res')).some(f=>/network_security/.test(f)),'cleartext stays blocked (no usesCleartextTraffic, no network security config)');
/* A "http://" literal is a cleartext call-out unless it is only the argument of startsWith(...): PlainRelay.kt reads the absolute-form request line a client sends through the proxy ("GET http://host/ HTTP/1.1") and never opens that URL itself. Any other use of the literal (URL(), Request, a constant, a string template) is still caught. */
const outgoingHttp=t=>t.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').filter(l=>!/^\s*\/\//.test(l)).join('\n').match(/(?<!startsWith\()"http:\/\//g)||[];
ok(outgoingHttp('if (abs.startsWith("http://", true)) {').length===0,'self-check: startsWith("http://") is a parse, not a call-out');
ok(outgoingHttp('val u = URL("http://example.com/x")').length===1&&outgoingHttp('val C = "http://a.test"').length===1&&outgoingHttp('Request.Builder().url("http://a.test")').length===1,'self-check: a real http:// URL used to call out is still caught');
ok(outgoingHttp(all).length===0,'no http:// URL in code (other than the startsWith parse in PlainRelay)');
// the one allowed literal is the scheme check in PlainRelay's request-line parser (a proxy request line "GET http://host/ HTTP/1.1"); it opens no connection by itself
const httpLines=all.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').filter(l=>/"http:\/\//.test(l)).map(l=>l.trim());
ok(httpLines.length===1&&httpLines[0]==='if (abs.startsWith("http://", true)) {','no http:// URL in code (only the PlainRelay request-line scheme check), found: '+httpLines.join(' | '));
// native code: none of our own (the APK's .so files come from AndroidX, 16 KB aligned in the last release APK)
ok(!walk(path.join(root,'app')).some(f=>/\.(so|c|cc|cpp)$|CMakeLists\.txt|Android\.mk|jniLibs/.test(f)&&!/build[\\/]/.test(f)),'no own native code, jniLibs or CMake');
ok(!/externalNativeBuild|ndkVersion|abiFilters|useLegacyPackaging/.test(gr),'no NDK/abi/packaging override in build.gradle.kts');
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
