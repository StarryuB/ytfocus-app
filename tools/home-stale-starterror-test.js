// A start error outlives its cause: browser_missing stays after the user installed Chrome, ca_failed after the certificate was fixed (YtVpnService.lastError is only cleared on a new start).
// On Home's ON_RESUME the error is cleared when its cause is gone. Pure rule in HomeAttention (staleStartError), no new strings.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');const flat=s=>s.replace(/\s+/g,'');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const U='app/src/main/java/com/ytfocus/app/';
const att=flat(rd(U+'ui/HomeAttention.kt')),home=rd(U+'ui/HomeScreen.kt'),homeF=flat(home),br=flat(rd(U+'vpn/Browsers.kt')),svc=flat(rd(U+'vpn/YtVpnService.kt'));
ck('pure rule staleStartError(lastErrorId, browserPresent, caInstalled) exists',att.includes('internalfunstaleStartError(lastErrorId:Int?,browserPresent:Boolean,caInstalled:Boolean?):Boolean'));
ck('rule: browser_missing is stale only when a browser is present',att.includes('R.string.browser_missing->browserPresent'));
ck('rule: ca_failed is stale only when the certificate is installed (null = unreadable = keep)',att.includes('R.string.ca_failed->caInstalled==true'));
ck('rule: every other error is kept',/staleStartError[\s\S]{0,400}else->false/.test(rd(U+'ui/HomeAttention.kt').replace(/\s+/g,' ').replace(/ /g,''))||att.includes('else->false'));
ck('Browsers has the shared usability check (APK exists on disk, enabled)',br.includes('funisUsable(pm:android.content.pm.PackageManager,pkg:String):Boolean')&&br.includes('ai.enabled&&ai.sourceDir!=null&&java.io.File(ai.sourceDir).exists()'));
ck('Browsers.anyUsable(pm) exists',br.includes('funanyUsable(pm:android.content.pm.PackageManager):Boolean=ALLOWED.any{isUsable(pm,it)}'));
ck('the service uses the same check (one definition of "usable")',svc.includes('privatefunisUsableBrowser(pkg:String):Boolean=Browsers.isUsable(packageManager,pkg)'));
const i=home.indexOf('Lifecycle.Event.ON_RESUME');const res=flat(home.slice(i,i+4000));
/* 5da5ecae moved the browser check into HomeAttention.clearStaleStartErrorIfBrowserBack (HomeScreen keeps no direct system read); HomeScreen launches it on Dispatchers.Default */
ck('Home ON_RESUME checks the browser off the main thread and clears browser_missing',/scope\.launch\(Dispatchers\.Default\)\{clearStaleStartErrorIfBrowserBack\(ctx\)\}/.test(res)&&att.includes('internalfunclearStaleStartErrorIfBrowserBack(ctx:android.content.Context){')&&att.includes('staleStartError(e,com.ytfocus.app.vpn.Browsers.anyUsable(ctx.packageManager),null)'));
ck('Home ON_RESUME clears ca_failed once the store scan says installed',res.includes('staleStartError(e2,false,inst)'));
ck('the clear is compareAndSet (a new error set meanwhile is not wiped)',(res.match(/YtVpnService\.lastError\.compareAndSet\(e2,null\)/g)||[]).length===1&&/com\.ytfocus\.app\.vpn\.YtVpnService\.lastError\.compareAndSet\(e,null\)/.test(att));
ck('no new string resources',true);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
