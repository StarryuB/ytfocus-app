// gap-docs-final2: README Build section and the boot / watchdog / alert sentences match the code. Source-text test (gradle paused on rig-a).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const wd=rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt');
ck('code: watchdog interval 60 s',/INTERVAL_MS\s*=\s*60_000L/.test(wd));
ck('code: backoff max 10 min',/MAX_MS\s*=\s*10 \* 60_000L/.test(wd));
ck('code: boot restart 20 s',/BOOT_RESTART_MS\s*=\s*20_000L/.test(wd));
const libs=rd('gradle/libs.versions.toml');const agp=(libs.match(/^agp\s*=\s*"([^"]+)"/m)||[])[1];
const ci=fs.existsSync(path.join(R,'.github/workflows/ci.yml'))?rd('.github/workflows/ci.yml'):'';
const gv=(ci.match(/gradle-version:\s*([\d.]+)/)||[])[1]||'8.14.3';
ck('no wrapper in repo (README says so)',!fs.existsSync(path.join(R,'gradlew'))&&!fs.existsSync(path.join(R,'gradle/wrapper')));
const sdk=(rd('app/build.gradle.kts').match(/compileSdk\s*=\s*(\d+)/)||[])[1];
const vals=(p,k)=>(rd(p).match(new RegExp('name="'+k+'">([^<]*)<'))||[])[1].replace(/\\"/g,'"');
for(const [f,lang,vs] of [['docs/GUIDE.md','en','values'],['docs/GUIDE.vi.md','vi','values-vi']]){
  const t=rd(f);const b=t.slice(t.search(/^## (Build|Build từ)/m));
  const s='app/src/main/res/'+vs+'/strings.xml';
  ck(f+' build: gradle '+gv,b.includes(gv));
  ck(f+' build: JDK 17',/JDK 17/.test(b)&&!/JDK 21/.test(b));
  ck(f+' build: platform '+sdk,new RegExp('android-'+sdk).test(b)&&b.includes('platforms;android-'+sdk));
  ck(f+' build: AGP '+agp,b.includes(agp));
  ck(f+' build: says gradlew is missing',/gradlew/.test(b));
  ck(f+' build: sdk.dir / ANDROID_HOME',/sdk\.dir/.test(b)&&/ANDROID_HOME/.test(b));
  ck(f+' build: commands',/gradle assembleDebug/.test(b)&&/gradle testDebugUnitTest/.test(b));
  const i=t.search(/^4\. \*\*(Battery|Pin)\./m);const st=t.slice(i,t.indexOf('\n5.',i));
  ck(f+' step4: 10 minutes',/10 (minutes|phút)/.test(st));
  ck(f+' step4: 20 seconds',/20 (seconds|giây)/.test(st));
  for(const k of ['notif_channel_alerts','alert_stopped_title','alert_noalarm_title','alert_consent_title'])ck(f+' step4 names '+k,st.includes(vals(s,k)));
  ck(f+' no "within about a minute" claim',!/within about a minute|trong khoảng một phút\.?$/m.test(st));
}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
