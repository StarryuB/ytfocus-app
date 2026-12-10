// CertScreen re-reads the certificate store and expiry on every resume. The install runs in another activity (Android 11+: system Settings, no result), this screen stays composed,
// and a produceState without a key reads once: the page kept "Certificate missing" and the install button until the user left and came back. Home and Setup already do it
// (HomeScreen ON_RESUME, SetupScreen tick). Keyed produceState keeps the old value while it re-reads (the state is remembered, only the producer restarts): no first-frame flash.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const cs=rd('app/src/main/java/com/ytfocus/app/ui/CertScreen.kt');
const fn=cs.slice(cs.indexOf('fun CertScreen('));
ck('scan: found CertScreen',fn.length>1000);
ck('CertScreen has a resume tick (mutableIntStateOf)',/var tick by remember \{ mutableIntStateOf\(0\) \}/.test(fn));
ck('the tick is bumped from a lifecycle observer on ON_RESUME',/LifecycleEventObserver \{ _, ev -> if \(ev == Lifecycle\.Event\.ON_RESUME\) tick\+\+ \}/.test(fn)&&/addObserver\(obs\)/.test(fn)&&/removeObserver\(obs\)/.test(fn));
ck('the observer is removed on dispose (no leak)',/DisposableEffect\(owner\)[\s\S]{0,400}onDispose \{ owner\.lifecycle\.removeObserver\(obs\) \}/.test(fn));
ck('installed is a produceState keyed by tick',/val installed by produceState<Boolean\?>\(installedOverride, tick\)/.test(fn));
ck('daysLeft is a produceState keyed by tick',/val daysLeft by produceState<Int\?>\(daysOverride, tick\)/.test(fn));
ck('tests-only overrides still skip the real read',/if \(installedOverride == null\) value = withContext\(Dispatchers\.IO\)/.test(fn)&&/if \(daysOverride == null\) value = withContext\(Dispatchers\.IO\)/.test(fn));
ck('no read of the store on the main thread was added (reads stay inside withContext(Dispatchers.IO))',!/isCaInstalled\(ctx\.applicationContext\)/.test(fn.replace(/withContext\(Dispatchers\.IO\) \{ com\.ytfocus\.app\.proxy\.isCaInstalled\(ctx\.applicationContext\) \}/g,'')));
for(const i of ['androidx.compose.runtime.DisposableEffect','androidx.compose.runtime.mutableIntStateOf','androidx.compose.runtime.remember','androidx.compose.ui.platform.LocalLifecycleOwner','androidx.lifecycle.Lifecycle','androidx.lifecycle.LifecycleEventObserver'])
  ck('import '+i.split('.').pop(),new RegExp('^import '+i.replace(/\./g,'\\.')+'$','m').test(cs));
const imps=cs.split('\n').filter(l=>l.startsWith('import '));ck('no duplicate imports',new Set(imps).size===imps.length);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
