// a11y-error-recovery-paths: Home start errors and Attention rows. Every error has a one-tap way out that TalkBack and keyboard can reach, in reading order right after the message; the message is announced once (one polite live region); when the Retry button disappears because the attempt started, focus lands on the main button instead of being lost; text-only Attention rows are a known, listed set. Source model: no device, no TalkBack run, nothing compiled.
const {fnSlice}=require('./src-slice.js');
const fs=require('fs'),path=require('path');const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
const strip=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const home=rd('ui/HomeScreen.kt'),att=rd('ui/HomeAttention.kt'),hex=rd('ui/HexAtoms.kt'),svc=rd('vpn/YtVpnService.kt');
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const homeAt=home.search(/PageScaffold\("YTFocus"/);   /* the Home page's own call; it carries more arguments than the title, so anchor the call, not the exact line */
const homeBody=home.slice(homeAt,home.indexOf('fun BlocksPage'));
// (1) every error the service can set has a one-tap action
const ids=[...new Set([...svc.matchAll(/lastError\.value = (?:if \((?:[^()]|\([^()]*\))*\) )?R\.string\.(\w+)(?: else R\.string\.(\w+))?/g)].flatMap(m=>[m[1],m[2]]).filter(Boolean))].sort();
ck('the Home page body is there (slice broken if not): PageScaffold("YTFocus") must come before BlocksPage',homeAt>=0&&homeBody.length>2000);
ck('service sets exactly these errors: '+ids.join(', '),ids.join()==='alert_consent_text,browser_missing,ca_failed,vpn_failed');
const ea=att.slice(att.indexOf('internal fun errorAction'),att.indexOf('/** The one start-error line'));
ck('errorAction: vpn_failed RETRY, ca_failed OPEN_CERT, browser_missing GET_BROWSER or OPEN_VPN_SETTINGS',/vpn_failed -> ErrorAction\.RETRY/.test(ea)&&/ca_failed -> ErrorAction\.OPEN_CERT/.test(ea)&&/browser_missing -> if \(lockdownOff\) ErrorAction\.OPEN_VPN_SETTINGS else ErrorAction\.GET_BROWSER/.test(ea));
/* A consent Android reset after a reboot is the one error the service sets that is not a failure: the line says "tap to
   turn the filter back on", so it must carry the same one-tap Retry as vpn_failed. vpn_denied is no longer set by the
   service (boot-consent patch 2026-12-14): it stays the id the UI uses for a refusal the user just made. */
ck('alert_consent_text (VPN permission reset after a reboot) is a RETRY action',/alert_consent_text -> ErrorAction\.RETRY/.test(ea));
ck('vpn_denied: Retry action is drawn',/startError == R\.string\.vpn_denied \|\| errorAction\(startError\) == ErrorAction\.RETRY\) Action\(stringResource\(R\.string\.retry_action\)\)/.test(homeBody));
for(const [n,re] of [['retry',/ErrorAction\.RETRY[^\n]*\n?[^\n]*Action\(stringResource\(R\.string\.retry_action\)\)/],['reinstall',/Action\(stringResource\(R\.string\.cert_reinstall\)\)/],['browser',/Action\(stringResource\(R\.string\.browser_get\)\)/],['always-on',/Action\(stringResource\(R\.string\.always_on_title\)\)/]])
  ck('action '+n+' is an Action (48 dp button with role)',re.test(homeBody));
ck('Action is a clickable button of at least 48 dp',/heightIn\(min = 48\.dp\)\.widthIn\(min = 48\.dp\)[\s\S]*clickable\(role = Role\.Button/.test(fnSlice(hex,'Action')));
// (2) reading order: button, message, actions, attention card
const pos=['BigButton(','startError?.let','R.string.retry_action','R.string.cert_reinstall','R.string.browser_get','val pick = pickAttention'].map(m=>homeBody.indexOf(m));
ck('order BigButton, message, Retry, Reinstall, Get browser, Attention card: '+pos.join(','),pos.every(x=>x>=0)&&pos.join()===[...pos].sort((a,b)=>a-b).join());
// (3) announced once: one polite live region on the message, no code announcement for it
const errLine=homeBody.split('\n').filter(l=>/startError\?\.let/.test(l));
ck('start-error message is one Label with a polite live region',errLine.length===1&&/liveRegion = LiveRegionMode\.Polite/.test(errLine[0]));
ck('the actions under the message are not live regions (no second announcement)',!/Action\([^\n]*liveRegion/.test(homeBody));
ck('no announceForAccessibility for start errors on Home',!/announceForAccessibility/.test(homeBody.slice(0,homeBody.indexOf('val pick = pickAttention'))));
// (4) focus does not get lost when the Retry button goes away
ck('BigButton takes a mod (focus requester) like Entry does',/fun BigButton\(text: String, mod: Modifier = Modifier, onClick: \(\) -> Unit\)/.test(hex)&&/Modifier\.fillMaxWidth\(\)\.then\(mod\)\.clip\(/.test(hex.slice(hex.indexOf('fun BigButton'),hex.indexOf('fun Action'))));
ck('Home main button carries the focus requester',/val startFocus = (remember \{ )?(androidx\.compose\.ui\.focus\.)?FocusRequester\(\)/.test(home)&&/BigButton\([^\n]*mod = Modifier\.focusRequester\(startFocus\)|BigButton\(stringResource\(if \(stopViaSettings\)[^\n]*\n?[\s\S]{0,40}mod = Modifier\.focusRequester\(startFocus\)/.test(homeBody));
ck('Retry tap is remembered (retryTapped = true) in the click',/Action\(stringResource\(R\.string\.retry_action\)\) \{ retryTapped = true; startFilter\(\) \}/.test(homeBody));
ck('when the error is gone after a Retry tap, focus goes to the main button once',/LaunchedEffect\(startError\) \{ if \(startError == null\) \{ if \(retryTapped\) runCatching \{ startFocus\.requestFocus\(\) \}; retryTapped = false \} \}/.test(home));
// (5) Attention rows: which have a tap, which are text only
const body=home.slice(home.indexOf('private fun AttentionRow'),home.indexOf('/** One polite live region per attention row'));
const br=body.split(/\n(?=        Attn\.)/).slice(1);
const notifTap=/HomeNotice\.NOTIF_OFF -> \{[\s\S]{0,900}?\.clickable\(role = Role\.Button, onClick = openNotifSettings\)/.test(home);
const rows={};for(const b of br){const names=b.match(/^\s*((?:Attn\.\w+(?:, )?)+) ->/)[1].match(/Attn\.(\w+)/g).map(x=>x.slice(5));for(const n of names)rows[n]=/\baction =/.test(b)||(n==='NOTIF_OFF'&&notifTap);}
const tappable=Object.keys(rows).filter(k=>rows[k]).sort(),text=Object.keys(rows).filter(k=>!rows[k]).sort();
ck('Attention rows read: '+Object.keys(rows).length+' of 17',Object.keys(rows).length===17);
ck('NOTIF_OFF row opens the notification settings on tap',notifTap);
ck('text-only rows (no button, a note the user reads): '+text.join(','),text.join()==='CANARY,DOH_BLOCKED,ECH,JSON_SKIPPED,PAGES_FILTERED,PAGE_SKIPPED,PRIVATE_DNS,PROXY');
ck('tappable rows: '+tappable.join(','),tappable.join()==='BATTERY_LIMIT,CERT_EXPIRING,CERT_MISSING,CERT_UNTRUSTED,DATA_SAVER,FILTERS_FAILED,LOCKDOWN_OFF,NOTIF_OFF,NO_PAGES');
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
