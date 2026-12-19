// a11y-status-page-focus: (1) Status page "Try again" on the filters row: when the refresh works the row disappears; focus that was on it goes to the Back button instead of being lost, and only when it was still on that row (a user who moved on is not pulled back). (2) The Private DNS note has its own polite live region, but it only ever sits inside an Attention row that is already one polite live region and merges its descendants, so TalkBack gets one node (Compose's default merge keeps the parent's value). Source model: no device, no TalkBack, nothing compiled.
const fs=require('fs'),path=require('path');const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
const page=rd('Page.kt'),home=rd('HomeScreen.kt');
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const sp=home.slice(home.indexOf('fun StatusPage('),home.indexOf('/** One row of the Home Attention card'));
const ar=home.slice(home.indexOf('private fun AttentionRow'),home.indexOf('/** One polite live region per attention row'));
// (1) focus target
const sc=page.slice(page.indexOf('fun PageScaffold('),page.indexOf('/** Muted 14 sp caption'));
/* backFocus is the third parameter and it defaults to null, so the pages that do not pass it are unchanged. The
   page may carry more parameters after it (the title slot the Home status line uses), and content stays last. */
/* 2026-12-19: the signature spans three lines (a comment sits between the parameters), so join from `fun PageScaffold(`
   to the line that closes the parameter list. */
const _pl=sc.split('\n');const _pi=_pl.findIndex(l=>/fun PageScaffold\(/.test(l));const psig=_pi<0?'':_pl.slice(_pi,_pl.findIndex((l,i)=>i>=_pi&&/content: @Composable ColumnScope\.\(\) -> Unit\) \{/.test(l))+1).join('\n');
ck('PageScaffold takes an optional backFocus (default null, so the 19 other pages are unchanged)',/fun PageScaffold\(title: String, back: \(\(\) -> Unit\)\? = null, backFocus: (androidx\.compose\.ui\.focus\.)?FocusRequester\? = null,/.test(psig)&&/content: @Composable ColumnScope\.\(\) -> Unit\)\s*\{\s*$/.test(psig));
ck('the Back box takes the requester before it becomes clickable (a requester only reaches a focus target after it in the chain)',/Box\(Modifier\.size\(48\.dp\)\.then\(if \(backFocus != null\) Modifier\.focusRequester\(backFocus\) else Modifier\)\.spaceActivates\(back\)\.clickable\(role = Role\.Button, onClick = back\)/.test(sc));
ck('Back stays a 48 dp button with a role and a described icon',/size\(48\.dp\)[\s\S]{0,200}clickable\(role = Role\.Button, onClick = back\)[\s\S]{0,200}stringResource\(R\.string\.back_label\)/.test(sc));
ck('only the Status page passes a backFocus (1 call site)',(home+['TopicsUi.kt','SettingsScreen.kt','SetupScreen.kt','CertScreen.kt'].map(rd).join('')).split('\n').filter(l=>/PageScaffold\([^\n]*backFocus/.test(l)).length===1&&/PageScaffold\(stringResource\(R\.string\.status_title\), back, backFocus\) \{/.test(sp));
ck('StatusPage has one FocusRequester for Back',/val backFocus = remember \{ (androidx\.compose\.ui\.focus\.)?FocusRequester\(\) \}/.test(sp));
ck('the filters row reports whether it holds focus, only while the problem is still there',/var tryHeld by remember \{ mutableStateOf\(false\) \}/.test(sp)&&/val filtersStillBad by (androidx\.compose\.runtime\.)?rememberUpdatedState\(filtersBad\)/.test(sp)&&/rowMod = Modifier\.onFocusChanged \{ if \(filtersStillBad\) tryHeld = it\.hasFocus \}|rowMod = (androidx\.compose\.ui\.)?Modifier\.(androidx\.compose\.ui\.focus\.)?onFocusChanged \{ if \(filtersStillBad\) tryHeld = it\.hasFocus \}/.test(sp));
ck('AttentionRow passes rowMod to the filters Entry and only there',/rowMod: Modifier = Modifier/.test(home)&&/Attn\.FILTERS_FAILED -> Entry\([\s\S]{0,260}mod = rowMod\)/.test(ar)&&(ar.match(/mod = rowMod/g)||[]).length===1);
ck('success after a Try again tap: focus goes to Back first, then the one announcement',/if \(!filtersBad && retried\) \{ retried = false; if \(tryHeld\) runCatching \{ backFocus\.requestFocus\(\) \}; tryHeld = false; view\.announceForAccessibility\(filtersUpdated\) \}/.test(sp));
ck('announcement still exactly once in StatusPage',(sp.match(/announceForAccessibility\(/g)||[]).length===1);
// (2) nested live region
const dnsLines=home.split('\n').filter(l=>/HomeNotice\.PRIVATE_DNS -> privateDnsNote/.test(l));
ck('Private DNS note: one inner polite live region (kept, harmless)',dnsLines.length===1&&/liveRegion = LiveRegionMode\.Polite/.test(dnsLines[0]));
const sites=[...home.matchAll(/HomeNoticeLabel\(n, ev, dns\)/g)].length;
ck('HomeNoticeLabel is drawn in exactly 2 places (+ its definition), both inside AttentionRow: '+sites,sites===2&&home.slice(home.indexOf('private fun AttentionRow'),home.indexOf('/** One polite live region per attention row')).split('HomeNoticeLabel(n, ev, dns)').length===3);
const calls=home.split('\n').filter(l=>l.includes('AttentionRow(')&&!l.includes('fun AttentionRow('));
ck('every AttentionRow call is inside AttentionLive: '+calls.length,calls.length===2&&calls.every(l=>/AttentionLive\(/.test(l)));
ck('AttentionLive is one polite live region that merges descendants (so the inner one folds into it)',/Box\(Modifier\.fillMaxWidth\(\)\.semantics\(mergeDescendants = true\) \{ if \(!quiet\) liveRegion = LiveRegionMode\.Polite \}\)/.test(home));
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
