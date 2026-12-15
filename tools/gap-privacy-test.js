// gap-privacy: no network host other than the known ones, no analytics/crash libs, backup off, logs free of keywords, README "Privacy" in EN and VI.
// Source-text test (gradle paused on rig-a). Scans app/src/main.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const kt=walk(path.join(root,'app/src/main/java')).filter(f=>f.endsWith('.kt'));
const src=kt.map(f=>({f:path.relative(root,f),lines:fs.readFileSync(f,'utf8').split('\n')}));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const code=l=>!/^\s*(\/\/|\*|\/\*)/.test(l);
const all=(re)=>src.flatMap(s=>s.lines.map((l,i)=>({f:s.f,i:i+1,l})).filter(x=>code(x.l)&&re.test(x.l)));
// 1. hosts in URL literals
const HOSTS=['raw.githubusercontent.com','cdn.jsdelivr.net','api.github.com','play.google.com'];
const hosts=new Set();for(const x of all(/https?:\/\//))for(const m of x.l.matchAll(/https?:\/\/([a-zA-Z0-9.-]+)/g))hosts.add(m[1]);
const extra=[...hosts].filter(h=>!HOSTS.includes(h)&&!/^github\.com$/.test(h)&&!/anomalyco/.test(h));
ok(extra.length===0,'URL literals in code only name known hosts, unknown: '+extra.join(','));
const net=all(/HttpURLConnection|\bURL\(/).map(x=>x.f);
ok([...new Set(net)].every(f=>/inject\/FilterList\.kt$/.test(f)),'HTTP client only in FilterList.kt, found in: '+[...new Set(net)].join(','));
ok(all(/play\.google\.com/).every(x=>/ui\/(HomeScreen|SetupScreen)\.kt$/.test(x.f)&&/ACTION_VIEW/.test(x.l)),'play.google.com only as a browser intent (Get Chrome), no app socket');
// 2. IP literals
const IPS=['127.0.0.1','8.8.8.8','1.1.1.1','10.10.0.2','0.0.0.0'];
const ips=new Set();for(const x of all(/"\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3}"/))for(const m of x.l.matchAll(/"(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})"/g))ips.add(m[1]);
ok([...ips].every(i=>IPS.includes(i)||i==='2.5.29.30'),'IPv4 literals are loopback, tun address or the two DNS upstreams, found: '+[...ips].join(','));
// 3. manifest + backup
const man=read('app/src/main/AndroidManifest.xml');
const perms=[...man.matchAll(/uses-permission android:name="android\.permission\.(\w+)"/g)].map(m=>m[1]);
const known=['INTERNET','ACCESS_NETWORK_STATE','FOREGROUND_SERVICE','FOREGROUND_SERVICE_SYSTEM_EXEMPTED','FOREGROUND_SERVICE_SPECIAL_USE','POST_NOTIFICATIONS','USE_EXACT_ALARM','SCHEDULE_EXACT_ALARM','RECEIVE_BOOT_COMPLETED'];
ok(perms.every(p=>known.includes(p)),'no permission beyond the documented set, extra: '+perms.filter(p=>!known.includes(p)).join(','));
ok(!perms.some(p=>/LOCATION|CONTACTS|SMS|PHONE|CAMERA|RECORD_AUDIO|STORAGE|ACCOUNTS|QUERY_ALL_PACKAGES/.test(p)),'no sensitive-data permissions');
ok(/android:allowBackup="false"/.test(man),'allowBackup=false');
const dx=read('app/src/main/res/xml/data_extraction_rules.xml');
for(const sec of ['cloud-backup','device-transfer']){const b=(dx.match(new RegExp('<'+sec+'>([\\s\\S]*?)</'+sec+'>'))||[])[1]||'';
 ok(['root','file','database','sharedpref'].every(d=>b.includes('<exclude domain="'+d+'"/>')),sec+' excludes root, file, database, sharedpref');}
// 4. no analytics / crash
const gr=read('app/build.gradle.kts')+read('gradle/libs.versions.toml');
ok(!/firebase|crashlytics|sentry|acra|analytics|admob|play-services|appcenter|bugsnag|datadog/i.test(gr),'no analytics or crash-reporting dependency');
ok(all(/UncaughtExceptionHandler|setDefaultUncaught/).length===0,'no uncaught-exception handler (no crash report is built or sent)');
ok(all(/Timber\.plant/).length===0,'no Timber tree planted: Timber lines produce no output');
ok(/Dbg\.w\("YTF-PROXY"/.test(require('fs').readFileSync(require('path').join(__dirname,'..','app/src/main/java/com/ytfocus/app/proxy/ProxyLog.kt'),'utf8')),'ProxyLog writes only through Dbg');
// 5. logs never carry keywords, topics or channel lists
const logRe=/(Timber\.\w\(|Log\.[diwev]\(|TtfbLog\.i\(|SwallowLog\.w\(|logI\(|logD\()/;
const bad=all(logRe).filter(x=>/keyword|topic|channelList|channels|blocklist|Config\./i.test(x.l));
ok(bad.length===0,'no log call references keywords, topics or channels, offenders: '+bad.map(b=>b.f+':'+b.i).join(','));
// 5b. gap-privacy2: host / SNI / IP / package-name log lines only through the Dbg gate (debug builds), never raw android.util.Log in release
const dbgFile=fs.existsSync(path.join(root,'app/src/main/java/com/ytfocus/app/Dbg.kt'))?read('app/src/main/java/com/ytfocus/app/Dbg.kt'):'';
ok(/object Dbg/.test(dbgFile)&&/FLAG_DEBUGGABLE/.test(dbgFile)&&/if \(on\)/.test(dbgFile),'Dbg gate exists, off unless the app is debuggable');
const raw=f=>all(/\b(android\.util\.)?Log\.[diwev]\(/).filter(x=>x.f.endsWith(f));
ok(raw('vpn/TcpBridge.kt').filter(x=>!/^import/.test(x.l)).length===0,'TcpBridge has no direct Log call (SYN ip:port, SNI go through Dbg), found: '+raw('vpn/TcpBridge.kt').map(x=>x.i));
ok(raw('proxy/TtfbLog.kt').length===0,'TtfbLog has no direct Log call (host and path go through Dbg)');
const pkgLogs=all(/Log\.[diwev]\(TAG, "[^"]*\$pkg/).filter(x=>x.f.endsWith('vpn/YtVpnService.kt'));
ok(pkgLogs.length===0,'browser package name is not logged through raw Log in YtVpnService');
ok(/Dbg\.init\(/.test(read('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt'))&&/Dbg\.init\(/.test(read('app/src/main/java/com/ytfocus/app/MainActivity.kt')),'Dbg.init is called from the service and the activity');
// 6. README Privacy
const R={en:read('docs/GUIDE.md'),vi:read('docs/GUIDE.vi.md')};
const sec=(t,h)=>{const i=t.indexOf(h);if(i<0)return '';const rest=t.slice(i+h.length);const j=rest.search(/^## /m);return j<0?rest:rest.slice(0,j)};
const P={en:sec(R.en,'## Privacy'),vi:sec(R.vi,'## Quyền riêng tư')};
// 5c. gap-privacy3: SwallowLog and the DNS relay failure line go through Dbg; no raw Log line names a host, sni, url or ip
ok(raw('proxy/SwallowLog.kt').length===0,'SwallowLog has no direct Log call (exception text can hold a host)');
ok(all(/dns relay failed/).every(x=>/Dbg\./.test(x.l)),'"dns relay failed" line goes through Dbg');
const hostRaw=all(/\b(android\.util\.)?Log\.[diwev]\(/).filter(x=>/\bhost\b|\bsni\b|\burl\b|hostAddress|\$ipStr|\$dst/i.test(x.l));
ok(hostRaw.length===0,'no raw Log call names a host, sni, url or ip, offenders: '+hostRaw.map(b=>b.f+':'+b.i).join(','));
for(const L of ['en','vi'])ok(!/that I found|mà tôi tìm thấy/.test(P[L]),'['+L+'] Privacy has no hedge "that I found"');

for(const L of ['en','vi']){const p=P[L],tag='['+L+'] ';
 ok(p.length>200,tag+'Privacy section present');
 for(const h of HOSTS.slice(0,3))ok(p.includes(h),tag+'Privacy names '+h);
 ok(/8\.8\.8\.8/.test(p)&&/1\.1\.1\.1/.test(p),tag+'Privacy names the two DNS upstreams');
 ok(/allowBackup/.test(p),tag+'Privacy states backup setting');
 ok(/logcat/.test(p),tag+'Privacy states logging goes to logcat');
 ok(/Each time you open the app|Mỗi lần bạn mở (app|ứng dụng)/.test(p),tag+'Privacy says the list is also checked on app open (MainActivity refresh(force = true))');
 ok(/one logger|một bộ ghi duy nhất/.test(p)&&!/Timber/.test(p),tag+'Privacy says proxy messages go through one debug-only logger and does not name the removed Timber');
 ok(!/Release builds keep these lines|Bản phát hành vẫn giữ các dòng này/.test(p),tag+'Privacy no longer says release builds keep host lines');
 ok(/debug|gỡ lỗi/i.test(p),tag+'Privacy says host lines are debug builds only');
}
const cnt=(t,re)=>(t.match(re)||[]).length;
ok(cnt(P.en,/^- /gm)===cnt(P.vi,/^- /gm)&&cnt(P.en,/^- /gm)>=6,'Privacy EN and VI same bullet count: '+cnt(P.en,/^- /gm)+' vs '+cnt(P.vi,/^- /gm));
ok(/(network's own|your current network|mạng hiện tại|DNS của mạng)/.test(R.en+R.vi)&&/network's own|your current network/.test(R.en)&&/mạng hiện tại|DNS của mạng/.test(R.vi),'DNS paragraph names the network DNS fallback in EN and VI');
if(fail){console.log(fail+' FAILED');process.exit(1)}console.log('ALL GREEN');
