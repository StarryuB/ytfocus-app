// Tab / D-pad order of the focus targets on the Setup wizard, the Language (Settings) page, the Keywords page and the Topic editor, read from the Compose source.
// Compose's default traversal is layout order (top to bottom), and the ui code has no traversalIndex, focusProperties or reverseLayout (pinned below), so source order = Tab order.
// A focus target is a clickable or toggleable (an Entry with an action, Toggle, BigButton, Action, the back box) or a text box. Rows without an action are not focus targets.
// A clickable shows the 2 dp focus ring (FocusRingIndication, the app's LocalIndication); a text box shows the caret only (no ring), as docs/A11Y.md says. Source model; no keyboard, no device.
// Usage: node tools/focus-order-table.js [--write docs/FOCUS_ORDER_TABLE.md]
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
/* Comments out, code in. A comment start inside a string literal is not a comment: the old regex pair started a block
   comment at the OpenDocument mime argument in BackupCard.kt (a star, a slash and a star inside quotes) and ate the rest of
   the function up to the next comment close, so the region stopped before the third Backup row. This scanner walks the file
   once and only looks for comment starts outside a string. */
const strip=s=>{let o='',i=0,n=s.length;while(i<n){const c=s[i];
  if(c==='"'||c==="'"){let j=i+1;while(j<n){if(s[j]==='\\'){j+=2;continue;}if(s[j]===c){j++;break;}j++;}o+=s.slice(i,j);i=j;continue;}
  if(c==='/'&&s[i+1]==='*'){const j=s.indexOf('*/',i+2);i=j<0?n:j+2;continue;}
  if(c==='/'&&s[i+1]==='/'){const j=s.indexOf('\n',i);i=j<0?n:j;continue;}
  o+=c;i++;}
  return o.split('\n').filter(l=>!/^\s*import\s/.test(l)).join('\n');};
const rd=f=>strip(fs.readFileSync(path.join(ui,f),'utf8'));
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
/* A marker that a source rename makes unfindable must read as one named FAIL, not as an uncaught Error and a stack trace:
   the runner counts FAIL lines and an exit code, and a stack trace says nothing about which pin stopped. */
process.on('uncaughtException',e=>{console.log('FAIL '+e.message);console.log((fail+1)+' FAILED');process.exit(1);});
function args(s,i){let d=0,j=i;for(;j<s.length;j++){const c=s[j];if(c==='(')d++;else if(c===')'){d--;if(d===0)break;}}return s.slice(i,j+1);}
function targets(s){const out=[];const re=/\b(BigButton|Action|Entry|Toggle|Field|BasicTextField)\(/g;let m;
  while((m=re.exec(s))){const a=args(s,m.index+m[1].length);const k=m[1];const label=k==='BasicTextField'?'':((/R\.string\.(\w+)/.exec(a)||[])[1]||'');
    if(k==='Entry'&&!/\baction\s*=/.test(a))continue;
    const cond=k==='Toggle'?((/enabled\s*=\s*([^,]+(?:\([^)]*\))?[^,]*)/.exec(a)||[])[1]||'').trim():'';
    const before=s.slice(Math.max(0,m.index-120),m.index);const gate=(/if\s*\(([^)]*)\)\s*(?:Card\(|Row\(|\{)?\s*[^\n]*$/.exec(before)||[])[1]||'';
    out.push({at:m.index,kind:k==='Field'||k==='BasicTextField'?'text box':k,label,cond,gate:gate.trim()});}
  return out;}
/* A marker that is not found stops the run with its name. It used to return '' for a missing start and, for a missing end, the rest of
   the file - which is how the caret-only pin below quietly ran to the end of TopicsUi.kt for months (its end marker lived in a comment,
   and strip() removes comments). A silent over-wide region makes a check pass or fail for reasons it does not name. */
const between=(s,a,b)=>{const i=s.indexOf(a);if(i<0)throw new Error('marker not found: '+JSON.stringify(a));const j=s.indexOf(b,i+a.length);if(j<0)throw new Error('end marker not found: '+JSON.stringify(b)+' after '+JSON.stringify(a));return s.slice(i,j);};
{const say=f=>{try{f();return 'no error';}catch(e){return e.message;}};
 const noEnd=say(()=>between('a b c','a','zzz')),noStart=say(()=>between('a b c','zzz','c'));
 ck('between() stops the run when a marker is missing instead of widening the region to the end of the file',/^end marker not found/.test(noEnd)&&/^marker not found/.test(noStart));}
/* a whole function body: from its first line to the closing brace that closes it (the first { after the marker is the body) */
const block=(s,a)=>{const i=s.indexOf(a);if(i<0)throw new Error('marker not found: '+JSON.stringify(a));let d=0;for(let j=i;j<s.length;j++){const c=s[j];if(c==='{')d++;else if(c==='}'){d--;if(d===0)return s.slice(i,j+1);}}throw new Error('unclosed block after '+JSON.stringify(a));};
{const got=f=>{try{return f();}catch(e){return e.message;}};
 ck('block() returns the whole body and stops the run when its marker is missing',got(()=>block('fun x() { if (a) { b } }','fun x()'))==='fun x() { if (a) { b } }'&&/^marker not found/.test(got(()=>block('a b c','fun y()'))));}
const appDir=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app');
const languagesSrc=strip(fs.readFileSync(path.join(appDir,'Languages.kt'),'utf8'));
const backupSrc=strip(fs.readFileSync(path.join(appDir,'ui/BackupCard.kt'),'utf8'));
const setup=rd('SetupScreen.kt'),settings=rd('SettingsScreen.kt'),home=rd('HomeScreen.kt'),topics=rd('TopicsUi.kt'),atoms=rd('HexAtoms.kt'),page=rd('Page.kt'),ring=rd('FocusRing.kt'),theme=rd('Theme.kt'),cert=rd('CertScreen.kt');
const body=between(setup,'when (step) {','internal fun deniedStillShown(');
const stepsSrc={};for(const m of body.matchAll(/\n\s{12}(\d|else) -> ([\s\S]*?)(?=\n\s{12}(?:\d|else) ->|\n\s{8}\}\n\s{4}\}\n\})/g))stepsSrc[m[1]==='else'?'5':m[1]]=m[2];
const screens=[];
for(const k of ['1','2','3','4','5'])screens.push(['Setup step '+k,targets(stepsSrc[k]||'')]);
/* The Language page's rows come from two places the plain source slice could not see: the language rows are one Entry call
   inside a loop over Languages.all (the page shows one row per language, the source holds one call), and the Backup card is
   a call whose rows live in BackupCard.kt. Both are expanded at the offset where the source holds them, so the order still
   comes from the source: before, the table showed one unnamed Entry where the language rows are and dropped the three
   Backup rows the page really has, so the pinned order described a page that no longer existed. */
const languageRows=[...between(languagesSrc,'val all: List<Lang> = listOf(','\n    )').matchAll(/Lang\("(\w+)", R\.string\.(\w+)\)/g)].map(m=>({tag:m[1],label:m[2]}));
const backupRows=targets(block(backupSrc,'fun BackupCard('));
const pageSrc=settings.slice(settings.indexOf('PageScaffold(stringResource(R.string.language)'));
const pageTargets=targets(pageSrc);
/* The Undo row is on the page only while its window is open, and the table has to say so. The sentence was added to
   docs/FOCUS_ORDER_TABLE.md by hand in #113 because targets() only reads a gate that sits on the call's own line, and this
   one wraps a Card on the line above. The condition is read from the source here and checked, so the sentence cannot
   outlive the gate that makes it true. */
const pageCond={'filters_reset_done':'a filter-list reset just happened (undo window open)'};
{
  const gateAt=pageSrc.indexOf('if (undoOpen) Card('), rowAt=pageSrc.indexOf('filters_reset_done');
  ck('the Language page Undo row is inside if (undoOpen), so the table may state that condition',gateAt>=0&&rowAt>gateAt);
}
const langLoopAt=pageSrc.indexOf('Languages.all.forEachIndexed');
const backupAt=pageSrc.indexOf('BackupCard(pick)');
if(langLoopAt<0)throw new Error('marker not found: Languages.all.forEachIndexed on the Language page');
if(backupAt<0)throw new Error('marker not found: BackupCard(pick) on the Language page');
const langLoopEnd=langLoopAt+block(pageSrc,'Languages.all.forEachIndexed').length;
const inLoop=pageTargets.filter(t=>t.at>=langLoopAt&&t.at<langLoopEnd);
ck('the language rows are a loop over Languages.all ('+languageRows.map(r=>r.tag).join(', ')+'), one focus target each: '+languageRows.map(r=>r.label).join(', '),
  languageRows.length>=2&&inLoop.length===1&&languageRows.every(r=>languagesSrc.includes('Lang("'+r.tag+'", R.string.'+r.label+')')));
ck('the Backup card is a call on the Language page and its rows are focus targets: '+backupRows.map(r=>r.kind+':'+r.label).join(' > '),backupRows.length===3);
const pageEvents=[];
for(const t of pageTargets)pageEvents.push({at:t.at,rows:(t.at>=langLoopAt&&t.at<langLoopEnd)?languageRows.map(r=>({kind:'Entry',label:r.label,cond:''})):[{...t,cond:t.cond||pageCond[t.label]||''}]});
pageEvents.push({at:backupAt,rows:backupRows.map(r=>({kind:r.kind,label:r.label,cond:''}))});
pageEvents.sort((a,b)=>a.at-b.at);
screens.push(['Language page (Settings)',pageEvents.flatMap(e=>e.rows)]);
screens.push(['Keywords page',targets(between(home,'PageScaffold(stringResource(R.string.keywords_title), leave) {','\n}\n'))]);
screens.push(['Topic editor',targets(between(topics,'PageScaffold(stringResource(R.string.topic_edit_title), leave) {','\n}\n'))]);
const seq=Object.fromEntries(screens.map(([n,t])=>[n,t.map(x=>x.kind+(x.label?':'+x.label:''))]));
const exp={
 /* 2026-12-14: step 1 is now the one permission screen - setup_allow when the notification permission is still
    missing, setup_allow_unrestricted on the battery branch (an if/else, so the source holds both buttons and both are
    listed), then Open settings only after two refusals (notifDeniedCount >= 2), then Not now. */
 'Setup step 1':['BigButton:setup_allow','BigButton:setup_allow_unrestricted','Action:setup_open_settings','Action:setup_skip'],
 'Setup step 2':['BigButton:setup_open_settings','Action:setup_skip_cert'],   // the skip label says YouTube will not be filtered (2026-12-13)
 'Setup step 3':['BigButton:setup_start','Action:vpn_try_again','Action:setup_vpn_settings','Action:browser_get','Action:setup_skip'],   // the VPN step can be skipped too (2026-12-14)
 /* the wizard is THREE steps now (SetupFlow.STEPS = 3): the battery exemption moved into step 1, so there is no step 4 */
 'Setup step 4':[],
 'Setup step 5':['BigButton:setup_finish'],
 /* the Undo row is the first target while it is open (the loop below checks it), then the Topics row, one row per language in
    Languages.all, the Reset row, and the Backup card's three rows (its own file; the third row reads backup_reset until it is armed). */
 'Language page (Settings)':['Entry:filters_reset_done','Entry:topics_title',...languageRows.map(r=>'Entry:'+r.label),'Entry:reset_filters',...backupRows.map(r=>r.kind+':'+r.label)],
 'Keywords page':['text box','Entry:topic_syntax_title'],
 'Topic editor':['text box:topic_name','Entry:topic_mode_show','Entry:topic_mode_hide','Toggle:topic_on','Entry:topic_delete','text box:topic_keywords','text box:topic_channels','Entry:topic_syntax_title'],
};
for(const [n,e] of Object.entries(exp)){
  let got=seq[n];
  if(n==='Language page (Settings)')ck(n+': the Undo row is the first target and only while it is open (it is the first child, under if (undoOpen))',got[0]==='Entry:filters_reset_done'&&/PageScaffold\(stringResource\(R\.string\.language\)[^]*?if \(undoOpen\) Card\(/.test(settings));
  ck(n+' order = '+e.join(' > ')+(JSON.stringify(got)===JSON.stringify(e)?'':' | source order: '+got.join(' > ')),JSON.stringify(got)===JSON.stringify(e));
}
// nothing changes the default traversal
const all=fs.readdirSync(ui).filter(f=>f.endsWith('.kt')).map(f=>rd(f)).join('\n');
ck('no traversalIndex, focusProperties, focusOrder, reverseLayout, focusable(false) in the ui code (focus order = layout order)',!/traversalIndex|focusProperties|focusOrder|reverseLayout|focusable\(false\)|canFocus/.test(all));
ck('every clickable draws the focus ring: LocalIndication is FocusRingIndication, and no clickable passes indication = null',/LocalIndication provides FocusRingIndication/.test(theme)&&!/indication\s*=\s*null/.test(all));
ck('the ring is drawn on Focus and removed on Unfocus (2 dp, ink)',/is FocusInteraction\.Focus -> focused = true/.test(ring)&&/is FocusInteraction\.Unfocus -> focused = false/.test(ring)&&/2\.dp\.toPx\(\)/.test(ring));
ck('a disabled Toggle is toggleable(enabled = false): not a focus target, the Tab order skips it (2 can be disabled: ignored block toggle, topic On with nothing to match)',/toggleable\(on, enabled = enabled/.test(atoms));
/* the design is caret-only: a text box shows the caret, no ring and no border (docs/A11Y.md). Two things drifted under the old pin:
   the end marker 'Typing mistakes' lived in a doc comment, and strip() removes comments, so the region silently ran to the end of the
   file instead of stopping after Field; and lane/topic-done-slot-fix added .onFocusChanged inside Field to record the cursor slot (it
   paints nothing). The pin now ends at real code, bans visual focus paint, and names every allowed handler, so a new border, a focus
   colour or a third handler still fails. The handler now records the focus both ways (`focusedNow = it.isFocused`): RC16
   (2026-12-10) showed a box that had lost the cursor still asking for a scroll, so the flag has to go back to false; it still
   paints nothing and still writes the cursor slot only on focus. */
{
const fieldRegion=between(topics,'private fun Field(','internal fun KeywordWarnings(');
const homeRegion=between(home,'BasicTextField(','val kwText');
const paint=/\.border\(|focusedBorder|Modifier\.background\(|borderColor|focusRing/;
const handlers=r=>r.split('onFocusChanged').length-1;
ck('text boxes: no border or indication on focus in Field and the Keywords box (caret only); onFocusChanged only for the cursor slot and bring-into-view',
  fieldRegion!==''&&homeRegion!==''&&!paint.test(fieldRegion)&&!paint.test(homeRegion)&&
  handlers(fieldRegion)===1&&/focusedNow = it\.isFocused; if \(it\.isFocused\) slot\.value = label/.test(fieldRegion)&&
  handlers(homeRegion)===2&&homeRegion.includes('kwBring.bringIntoView()')&&homeRegion.includes('kwFocusedNow = true; kwSlot.value = true'));
}
ck('Back box is the first target of every page that has one (it is the first child of the page column)',/if \(back != null\) Box\(Modifier\.size\(48\.dp\)/.test(page));
ck('no in-app overlay can trap or hold focus: no AlertDialog, Dialog, Popup, Snackbar or ModalBottomSheet in the ui code (leaving-the-app system screens are covered by the resume re-reads)',!/\bAlertDialog|\bDialog[\s({]|\bPopup[\s({]|\bSnackbar|\bModalBottomSheet/.test(all));

// ---- Home, Topics list and Status page (the gap screens). Same method; conditions are the `if` gates in the source, tapped rows are the Entry/Action/BigButton calls with an action.
{
/* the marker is the call, not one exact string: Home's scaffold takes a named argument now (underTitle = homeStatusSlot,
   the status line under the title), and a pin on the whole call text dies on every added argument instead of on the
   order it guards. The argument list is read with the paren matcher, so the back-box pin below sees every argument. */
const homeAt=home.indexOf('PageScaffold("YTFocus"');
if(homeAt<0)throw new Error('marker not found: the Home page scaffold call PageScaffold("YTFocus" ...)');
const homeArgs=args(home,homeAt+'PageScaffold'.length);
const homeSrc=between(home,home.slice(homeAt,homeAt+'PageScaffold("YTFocus"'.length),'\n}\n');
const hs=targets(homeSrc);
const cnd={'BigButton:':'' ,'Action:retry_action':'the start error is vpn_denied or vpn_failed','Action:cert_reinstall':'the start error is ca_failed','Action:always_on_title':'the start error is browser_missing and lockdownOff is true','Action:browser_get':'the start error is browser_missing and lockdownOff is false','Entry:status_title':'more than 2 items are active (pick.more > 0)','Entry:home_hint_no_rules':'first run: no keyword, no topic and no kept channel'};
const homeT=[];
for(const t of hs){const k=t.kind+':'+t.label;let c=cnd[k];if(t.kind==='BigButton')c='';
  if(t.kind==='Entry'&&t.label==='status_title'){homeT.push({kind:'Entry',label:'attention_row_1_and_2',cond:'one of the first 2 active items is a tappable kind (see Status page row list)',gate:''});}
  homeT.push({...t,cond:c!==undefined?c:t.cond});}
const homeLabels=hs.map(t=>t.kind+':'+t.label);
const homeExp=['BigButton:start_filter','Action:retry_action','Action:cert_reinstall','Action:always_on_title','Action:browser_get','Entry:home_hint_no_rules','Entry:status_title','Entry:section_blocks','Entry:keywords_title','Entry:whitelist_title','Entry:topics_title','Entry:browsers_title','Entry:setup_cert','Entry:always_on_title','Entry:language'];
const homeGot=homeLabels.map(s=>s.replace(/:(start_filter|stop_filter|stop_in_vpn_settings)$/,':start_filter'));
ck('Home source order = '+homeExp.join(' > ')+(JSON.stringify(homeGot)===JSON.stringify(homeExp)?'':' | source order: '+homeGot.join(' > ')),JSON.stringify(homeGot)===JSON.stringify(homeExp));
ck('Home has no back box (root screen: PageScaffold("YTFocus") is called with no back and no backFocus argument) got '+homeArgs,!/\bback\b|\bbackFocus\b/.test(homeArgs));
ck('Home start BigButton is the first target (the status line above it is a Label, not a target)',hs[0].kind==='BigButton'&&!/clickable|toggleable/.test(homeSrc.slice(0,homeSrc.indexOf('BigButton('))));
screens.push(['Home',homeT.map(t=>t.kind==='BigButton'?{...t,label:'start_filter / stop_filter / stop_in_vpn_settings',cond:''}:t)]);
// Topics list
const tsrc=between(topics,'PageScaffold(stringResource(R.string.topics_title), back) {','\n}\n');
const tt=targets(tsrc);
ck('Topics list has 4 target sites in source order: Undo row, topic rows, preset rows, Add topic',tt.length===4&&tt[0].label==='topic_deleted'&&/Topics\.displayName/.test(tsrc)&&/preset_only_show/.test(tsrc)&&tt[3].label==='topics_add');
const presets=[...tsrc.matchAll(/"(code|study|games|drama)" to stringResource\(R\.string\.(preset_\w+)\)/g)].map(m=>m[2]);
ck('four presets in the source: '+presets.join(', '),presets.length===4&&/Presets\.all\.forEachIndexed/.test(tsrc));
ck('a preset already added (or the topic list at its cap) is not a target (action = null when have or full)',/action = if \(have \|\| topics\.size >= Topics\.MAX_TOPICS\) null else/.test(tsrc));
screens.push(['Topics list',[
 {kind:'Entry',label:'topic_deleted (Undo)',cond:'a topic was just deleted (undo window open)'},
 {kind:'Entry',label:'topic row, one per topic',cond:'at least one topic exists'},
 ...presets.map(p=>({kind:'Entry',label:p,cond:'the preset is not added yet'})),
 {kind:'Entry',label:'topics_add',cond:''}]]);
// Status page
const arow=between(home,'private fun AttentionRow(','private fun AttentionLive(');
const enumSrc=fs.readFileSync(path.join(ui,'HomeAttention.kt'),'utf8');
const attnOrder=[...enumSrc.slice(enumSrc.indexOf('enum class Attn'),enumSrc.indexOf('}',enumSrc.indexOf('enum class Attn'))).matchAll(/(\w+)\((\d)\)/g)].map(m=>({a:m[1],tier:+m[2]}));
const branches=[...arow.matchAll(/\n\s{8}((?:Attn\.\w+(?:, )?)+) -> ([\s\S]*?)(?=\n\s{8}Attn\.|\n\s{4}\}\n\})/g)];
const tapped=new Set();
for(const b of branches){const names=[...b[1].matchAll(/Attn\.(\w+)/g)].map(m=>m[1]);let body=b[2];
  const label=((/Entry\(stringResource\(R\.string\.(\w+)/.exec(body)||[])[1])||'';
  if(/Entry\([^]*?(?:action\s*=|\bopenCert\b)/.test(body)&&/Entry\(/.test(body))names.forEach(n=>tapped.add(n+'|'+label));
}
// HomeNoticeLabel NOTIF_OFF is a clickable label (role Button, 48 dp min)
const notifOff=/HomeNotice\.NOTIF_OFF -> \{[\s\S]*?spaceActivates\(openNotifSettings\)\.clickable\(role = Role\.Button/.test(home);
ck('NOTIF_OFF note is a clickable Button label (a target)',notifOff);
const lab=a=>[...tapped].find(x=>x.startsWith(a+'|'));
const stTargets=[];
const seenCE=[];
for(const e of [...attnOrder].sort((x,y)=>x.tier-y.tier||attnOrder.indexOf(x)-attnOrder.indexOf(y))){
  if(e.a==='NOTIF_OFF'&&notifOff){stTargets.push({kind:'Label (clickable)',label:'home_notifications_off',cond:'NOTIF_OFF is active'});continue;}
  const l=lab(e.a);if(!l)continue;
  stTargets.push({kind:'Entry',label:l.split('|')[1],cond:e.a+' is active'+(e.a==='CERT_EXPIRING'?' and the certificate is not expired yet (when expired it moves to tier 1, right after LOCKDOWN_OFF)':'')});}
const nonTargets=attnOrder.filter(e=>!lab(e.a)&&!(e.a==='NOTIF_OFF'&&notifOff)).map(e=>e.a);
ck('Status list order = tier, then declaration order (statusAttention sortedWith tier, ordinal)',/sortedWith\(compareBy\(\{ attnTier\(it, certExpired\) \}, \{ it\.ordinal \}\)\)/.test(enumSrc));
ck('non-target items on the Status page are plain labels: '+nonTargets.join(', '),nonTargets.includes('PROXY')&&nonTargets.includes('ECH')&&nonTargets.includes('CANARY'));
const certFb=/if \(statusCertFallback\(list[^\n]*Card \{ Entry\(stringResource\(R\.string\.setup_cert\)/.test(home);
ck('Status page has the certificate fallback row before the list (statusCertFallback)',certFb);
ck('Status page back box takes the first stop (backFocus passed to PageScaffold)',/PageScaffold\(stringResource\(R\.string\.status_title\), back, backFocus\)/.test(home));
screens.push(['Status page',[{kind:'Entry',label:'setup_cert (fallback row)',cond:'statusCertFallback is true (no item lists the certificate and its state is not known)'},...stTargets]]);
}
// Cert page: one BigButton besides Back; the install runs in a system screen and the store is re-read on every resume
const certBody=between(cert,'PageScaffold(stringResource(R.string.cert_title), back) {','\n}\n');
const ct=certBody?targets(certBody):[];
ck('Cert page has one target besides Back: the install/reinstall BigButton',ct.length===1&&ct[0].kind==='BigButton'&&ct[0].label==='cert_reinstall');
ck('Cert re-reads the certificate store on every resume (back from the system installer or Security settings)',/Lifecycle\.Event\.ON_RESUME\) tick\+\+/.test(cert));
screens.push(['Cert page',ct.map(t=>({...t,label:'cert_install / cert_install_settings / cert_reinstall'}))]);
const rows=[];
for(const [n,t] of screens)rows.push('| '+n+' | '+(t.map((x,i)=>(i+1)+'. '+x.kind+(x.label?' '+x.label:'')+(x.cond?' (focusable only when '+x.cond.replace(/\|\|/g,'or')+')':'')+(x.kind==='text box'?' [caret only, no ring]':' [ring]')).join('<br>'))+' |');
const table='| screen | Tab order (back box first where the page has one) |\n|---|---|\n'+rows.join('\n');
if(process.argv.includes('--write'))fs.writeFileSync(process.argv[process.argv.indexOf('--write')+1],'# Keyboard focus order (Setup, Language page, Keywords, Topic editor, Home, Topics list, Status page, Cert page)\n\nGenerated from the Compose source by `node tools/focus-order-table.js --write docs/FOCUS_ORDER_TABLE.md`. Order is the layout order (nothing overrides it); a "ring" is the 2 dp focus ring; a text box shows the caret only. Source model: no keyboard or device was used.\n\n'+table+'\n\nFindings (no hole that needs a code fix):\n- Order = layout order everywhere; nothing overrides it (pinned). The Undo row on the Language page is the first target while it is open and takes focus when it opens.\n- Text boxes show the caret only, no ring. docs/A11Y.md treats the caret (ink, 16:1) as the focus cue; a ring on a text box would be a design change.\n- A disabled Toggle is not a focus target. Two exist: the block toggle ignored while "Open Subscriptions as Home" is on, and the topic On switch of a topic with no keywords and no channels. The reason (t_ignored_reason, topic_on_disabled) is spoken by TalkBack as the state but is not drawn, so a sighted keyboard user sees a dimmed switch and cannot Tab to it. Proposal for the decision list, no change made: draw the reason as the row note.\n- Esc in a text box clears focus (focus is nowhere); the next Tab starts from the first target of the page, not from the box that was left. By design (fieldKeys); not changed.\n- No focus trap is possible from an overlay: the app has no AlertDialog, Dialog, Popup, Snackbar or ModalBottomSheet (pinned). System screens (VPN consent, certificate install, Security settings, notification settings) leave the app; on return the page recomposes from state re-read on resume (the Cert page re-reads the store on every ON_RESUME), and the next Tab starts at the first target of the page. Focus hand-offs that the code does keep are the Undo rows: on the Language page the Undo row takes focus when it opens and focus goes to the Reset row when it closes; on the Topics list the Undo row is the first target while open and takes focus when it opens (TopicsUi.kt:63).\n- The Language page holds two kinds of row that the source writes once: one Entry inside a loop over Languages.all (en, vi, es, so three rows in that order) and the Backup card, whose rows live in BackupCard.kt (export, import, reset; the third row reads backup_reset until it is armed, then backup_reset_confirm). Both are expanded in the table above.\n\nHome, Topics list and Status page (read from the source the same way; a stop with "focusable only when" is shown only under that condition):\n- Home has no back box; the first target is the start/stop button (the status line above it is a label). Home Attention rows (at most 2) sit between the start-error actions and the Status row; their kinds are the tappable rows of the Status page list below.\n- Status page order = tier, then declaration order (statusAttention). Plain labels, not targets: PROXY, ECH, CANARY, PRIVATE_DNS and the counters. NOTIF_OFF is a clickable label (48 dp), so it is a target.\n- Topics list: the Undo row is first while open; a preset that is already added is not a target; Add topic is last.\n- Home Actions: only one start error exists at a time, so at most one of retry_action, cert_reinstall, always_on_title, browser_get shows (docs/HOME_ERROR_ACTIONS.md, checked over every combination). Status rows: at most 5 tappable rows at once besides Back, in a fixed order (docs/STATUS_COOCCURRENCE.md, every input combination evaluated).\n\n');
else console.log(table);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
