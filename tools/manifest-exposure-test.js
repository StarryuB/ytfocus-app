// Manifest exposure table: every component, whether another app can reach it, and what protects it. Computed from AndroidManifest.xml and source text; not run on a phone.
// A new exported component, deep link, tile, widget, shortcut, provider or mutable PendingIntent fails here.
// Run: node tools/manifest-exposure-test.js [repo-root]
const fs=require('fs'),path=require('path');const root=process.argv[2]||path.join(__dirname,'..');
const app=path.join(root,'app/src/main');
const man=fs.readFileSync(path.join(app,'AndroidManifest.xml'),'utf8');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const parts=man.split(/<(?=(?:activity-alias|activity|service|receiver|provider)\b)/).slice(1);
const comps=parts.map(p=>{const kind=p.match(/^[\w-]+/)[0];const body=p.split('</application>')[0];return {kind,body,name:(body.match(/android:name="([^"]+)"/)||[])[1],exp:(body.match(/android:exported="(\w+)"/)||[])[1],perm:(body.match(/android:permission="([^"]+)"/)||[])[1]}});
for(const c of comps)console.log('  '+c.kind.padEnd(8)+c.name.padEnd(28)+'exported='+c.exp+(c.perm?'  permission='+c.perm:'')+(/<intent-filter/.test(c.body)?'  filter':''));
ok(comps.length===6,'6 components: 1 activity, 4 receivers, 1 service (found '+comps.length+')');
ok(comps.every(c=>c.exp==='true'||c.exp==='false'),'every component states exported explicitly');
const ex=comps.filter(c=>c.exp==='true');
ok(ex.length===1&&ex[0].name==='.MainActivity','the only exported component is MainActivity');
const mainBody=ex[0].body;
ok(/android\.intent\.action\.MAIN/.test(mainBody)&&/category\.LAUNCHER/.test(mainBody)&&!/BROWSABLE|<data\b|android\.intent\.action\.VIEW|action\.SEND/.test(mainBody),'MainActivity: launcher filter only, no deep link, no VIEW/SEND, no BROWSABLE');
ok(!comps.some(c=>c.kind==='provider')&&!/appwidget|android\.app\.shortcuts|BIND_QUICK_SETTINGS_TILE|QS_TILE|BIND_REMOTEVIEWS|TileService/.test(man),'no provider, widget, shortcut or Quick Settings tile');
const svc=comps.find(c=>c.kind==='service');
ok(svc.exp==='false'&&svc.perm==='android.permission.BIND_VPN_SERVICE','YtVpnService: exported=false and bound only by the system (BIND_VPN_SERVICE)');
ok(comps.filter(c=>c.kind==='receiver').every(c=>c.exp==='false'),'all 4 receivers exported=false (their filters are system broadcasts)');
// source: PendingIntents are immutable, nothing is mutable, no broadcast leaves the app
const files=[];(function w(d){for(const f of fs.readdirSync(d)){const p=path.join(d,f);fs.statSync(p).isDirectory()?w(p):/\.kt$/.test(f)&&files.push(p)}})(path.join(app,'java'));
const code=files.map(f=>fs.readFileSync(f,'utf8').split('\n').filter(l=>!/^\s*(\/\/|\/\*|\*)/.test(l)).join('\n')).join('\n');
const pis=(code.match(/PendingIntent\.get(Activity|Service|Broadcast)\(/g)||[]).length;
ok(pis>=5&&!/FLAG_MUTABLE/.test(code),'no FLAG_MUTABLE; PendingIntent builders: '+pis);
const fl=code.split('PendingIntent.get').slice(1).every(s=>/FLAG_IMMUTABLE/.test(s.slice(0,400)));
ok(fl,'every PendingIntent builder carries FLAG_IMMUTABLE');
ok(!/sendBroadcast|sendOrderedBroadcast/.test(code),'the app sends no broadcast');
// what an outside caller can do through MainActivity: open a known screen, or the one start action, only after setup and only while the filter is off
const nt=fs.readFileSync(path.join(app,'java/com/ytfocus/app/vpn/NotifTargets.kt'),'utf8');
ok(/fun launchAction\(extra: String\?, setupDone: Boolean, running: Boolean\): Boolean = extra == ACTION_START && setupDone && !running/.test(nt),'extra action: only the exact start value, after setup, while the filter is off');
ok(/extra == CERT \|\| extra == STATUS \|\| extra == HOME -> extra\s*\n\s*else -> HOME/.test(nt),'extra screen: only cert, status or home; anything else is home');
const mainSrc=fs.readFileSync(path.join(app,'java/com/ytfocus/app/MainActivity.kt'),'utf8');
ok(!/ACTION_STOP|removeKeyword|deleteKeyword|resetKeywords|Filters\.reset|stopService|\.stop\(/.test(mainSrc),'MainActivity has no path from an extra to stop the filter or change keywords');
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
