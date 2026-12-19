// a11y-topics-and-keywords-flow: Topics list, Topic editor and the Keywords page with TalkBack and a keyboard. Source model: reading order, field names and IME actions, lint wording, focus after add / delete / Undo, the folded syntax row, labels in both languages, 48 dp. No device, no TalkBack, nothing compiled.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..','app/src/main');const ui=path.join(R,'java/com/ytfocus/app/ui');
const rd=p=>fs.readFileSync(p,'utf8');const strip=s=>s.split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const real={tu:rd(path.join(ui,'TopicsUi.kt')),hs:rd(path.join(ui,'HomeScreen.kt')),pg:rd(path.join(ui,'Page.kt')),en:rd(path.join(R,'res/values/strings.xml')),vi:rd(path.join(R,'res/values-vi/strings.xml'))};
const str=(x,n)=>{const m=x.match(new RegExp('<string name="'+n+'">([^<]*)</string>'));return m&&m[1];};
function scan(m){const v=[];const tu=m.tu,hs=m.hs;
  const ed=tu.slice(tu.indexOf('fun TopicEditPage'),tu.indexOf('private fun Field('));
  const list=tu.slice(tu.indexOf('fun TopicsPage'),tu.indexOf('fun TopicEditPage'));
  const field=tu.slice(tu.indexOf('private fun Field('),tu.indexOf('/** Typing mistakes'));
  const kwp=hs.slice(hs.indexOf('keywords_title), leave) {'),hs.indexOf('keywords_title), leave) {')+4200);
  // 1 reading order in the editor
  const marks=['Section(stringResource(R.string.topic_name))','R.string.topic_mode_show','R.string.topic_mode_hide','R.string.topic_on)','R.string.topic_delete','Section(stringResource(R.string.topic_keywords))','KeywordWarnings(kw)','Section(stringResource(R.string.topic_channels))','R.string.topic_hint','R.string.topic_syntax_title','if (syntaxOpen)'];
  let from=0;const pos=marks.map(k=>{const i=ed.indexOf(k,from);if(i>=0)from=i;return i;});
  if(pos.some(i=>i<0)||pos.join()!==[...pos].sort((a,b)=>a-b).join()) v.push('editor reading order changed: '+pos.join(','));
  const head=ed.slice(ed.indexOf('PageScaffold(stringResource(R.string.topic_edit_title), leave) {'),ed.indexOf('Section(stringResource(R.string.topic_name))'));
  if(/Entry\(|Toggle\(|Action\(|BigButton\(/.test(head)) v.push('a control now comes before the name box');
  // 2 every box sits under a heading caption and carries no contentDescription (a description would replace the typed text for TalkBack)
  if(!/Section\(stringResource\(R\.string\.topic_name\)\) \{\s*Card \{ Field\(/.test(ed)||!/Section\(stringResource\(R\.string\.topic_keywords\)\) \{\s*Card \{ Field\(/.test(ed)||!/Section\(stringResource\(R\.string\.topic_channels\)\) \{\s*Card \{ Field\(/.test(ed)) v.push('a Field is not directly under its Section caption');
  if(!/Label\(caption, size = HexTokens\.CaptionSp, muted = true, lines = Int\.MAX_VALUE, mod = Modifier\.padding\(start = 16\.dp\)\.semantics \{ heading\(\) \}\)/.test(m.pg)) v.push('Section caption is no longer a heading');
  if(/contentDescription/.test(field)||/contentDescription/.test(kwp)) v.push('a text box has a contentDescription');
  // 3 size and keyboard options
  if(!/heightIn\(min = 48\.dp\)\.padding\(horizontal = 16\.dp\)\.fieldKeys\(focus\)/.test(field)||!/Modifier\.fillMaxWidth\(\)\.heightIn\(min = 48\.dp\)\.padding\(vertical = HexTokens\.FieldPadDp\.dp\)/.test(field)) v.push('Field is under 48 dp');
  if(!/Field\(stringResource\(R\.string\.topic_name\), name, 1, singleLine = true\)/.test(ed)||!/Field\(stringResource\(R\.string\.topic_keywords\), kw, 3\)/.test(ed)||!/Field\(stringResource\(R\.string\.topic_channels\), ch, 3\)/.test(ed)) v.push('Field line counts changed (name 1 single, keywords 3, channels 3)');
  // the Done action also drops the saved focus slot (lane/topic-done-slot-fix): a rotation after Done must not take the cursor back
  if(!/imeAction = if \(singleLine\) androidx\.compose\.ui\.text\.input\.ImeAction\.Done else androidx\.compose\.ui\.text\.input\.ImeAction\.Default/.test(field)||!/onDone = \{ focus\.clearFocus\(\); if \(slot\.value == label\) slot\.value = "" \}/.test(field)) v.push('IME action: name box Done, multi-line boxes Enter = new line');
  for(const [n,s] of [['Field',field],['Keywords page',kwp]]) if(!/capitalization = androidx\.compose\.ui\.text\.input\.KeyboardCapitalization\.None, autoCorrectEnabled = false/.test(s)) v.push(n+': capitalization or autocorrect is on');
  if(!/\.fieldKeys\(/.test(kwp)) v.push('Keywords page box lost fieldKeys (Esc, Tab)');
  // 4 lint wording: one polite live region, the text carries a line number, not the typed text
  const kl=tu.slice(tu.indexOf('internal fun KeywordWarnings'),tu.indexOf('/** A deleted topic'));
  if(!/Column\(Modifier\.fillMaxWidth\(\)\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\)/.test(kl)||(kl.match(/liveRegion/g)||[]).length!==1) v.push('KeywordWarnings is not exactly one polite live region');
  if(!/stringResource\(res, line\)/.test(kl)) v.push('lint text is not built from the line number');
  for(const [l,x,w] of [['EN',m.en,'Line %1$d'],['VI',m.vi,'D\u00f2ng %1$d']]) for(const k of ['kw_warn_glued_bang','kw_warn_exclusion_only','kw_warn_double_marker']){const s=str(x,k);if(!s||!s.startsWith(w+':')||/%1\$s/.test(s)) v.push(l+' '+k+' must start with the line number and not repeat typed text');}
  // 5 focus after delete, Undo, add
  if(!/LaunchedEffect\(undo != null\) \{ if \(undo != null\) runCatching \{ undoFocus\.requestFocus\(\) \} \}/.test(list)) v.push('Undo row no longer takes focus when it appears');
  if(!/refocus = u\.index/.test(list)||!/LaunchedEffect\(refocus, topics\.size\) \{ if \(refocus in topics\.indices\)/.test(list)) v.push('after Undo the restored row no longer takes focus');
  if(!/if \(held\) expired = u\.index/.test(list)||!/LaunchedEffect\(expired\)/.test(list)) v.push('after the Undo row expires focus no longer follows');
  if(!/val open = \{ i: Int -> LastEdited\.index = i; edit\(i\) \}/.test(list)||!/if \(i >= 0\) \{ addFailed = false; open\(i\) \} else addFailed = true/.test(list)) v.push('opening or adding a topic no longer records the row to focus on return (and a refused add must still say so in one line)');
  if(!/TopicUndo\.push\(gone, at, System\.currentTimeMillis\(\)\); back\(\)/.test(ed)) v.push('delete no longer hands the topic to Undo before leaving');
  if(!/Entry\(stringResource\(R\.string\.topic_delete\), value = "", action = \{/.test(ed)) v.push('Delete topic row changed');
  if(!/Entry\(stringResource\(R\.string\.topic_deleted, Topics\.displayName\(u\.topic\.name, newName\)\), value = stringResource\(R\.string\.topic_undo\)/.test(list)) v.push('the Undo row reads "Deleted <name>, Undo"');
  // 6 folded syntax row on both pages: same row, state words, text only when open
  for(const [n,s,flag] of [['Topic editor',ed,'syntaxOpen'],['Keywords page',hs.slice(hs.indexOf('var helpOpen')-100,hs.indexOf('var helpOpen')+900),'helpOpen']]){
    if(!new RegExp('Entry\\(stringResource\\(R\\.string\\.topic_syntax_title\\), value = (?:if \\('+flag+'\\) "\\\\u2212" else "\\+"|"\\u203a"),\\s*state = stringResource\\(if \\('+flag+'\\) R\\.string\\.a11y_expanded else R\\.string\\.a11y_collapsed\\)').test(s)) v.push(n+': syntax row lost its expanded/collapsed state');
    if(!new RegExp('action = \\{ '+flag+' = !'+flag+' \\}').test(s)) v.push(n+': syntax row no longer toggles');}
  if(!/if \(syntaxOpen\)\s*Label\(stringResource\(R\.string\.topic_syntax_hint\)/.test(ed)) v.push('syntax text is not drawn only when open');
  // 7 no raw literal text or description in the topic screens; every string used exists in EN and VI with the same number of %-arguments
  const body=strip(tu);
  if(/(Text|Label|BasicText|Entry|Action)\("[A-Za-z]/.test(body)) v.push('literal text in TopicsUi');
  const used=[...new Set([...body.matchAll(/R\.string\.(\w+)/g)].map(x=>x[1]))];
  for(const k of used){const e=str(m.en,k),vv=str(m.vi,k);if(e===null||vv===null||e===undefined||vv===undefined){ if(!new RegExp('name="'+k+'"').test(m.en)||!new RegExp('name="'+k+'"').test(m.vi)) v.push('string '+k+' missing in EN or VI'); continue;}
    const c=x=>(x.match(/%\d\$[sd]/g)||[]).length;if(c(e)!==c(vv)) v.push('string '+k+' has different arguments in EN and VI');}
  // 8 no gesture or own click in TopicsUi: every target is an Entry, Toggle or Action (48 dp, pinned elsewhere)
  if(/\.clickable|combinedClickable|pointerInput|detectTapGestures/.test(body)) v.push('TopicsUi draws its own click target');
  return v;}
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const base=scan(real);ck('real source: no violation'+(base.length?' -> '+base.join(' | '):''),base.length===0);
const used=[...new Set([...strip(real.tu).matchAll(/R\.string\.(\w+)/g)].map(x=>x[1]))];ck('strings used by the topic screens, checked in EN and VI: '+used.length,used.length>=20);
const clone=()=>JSON.parse(JSON.stringify(real));
const mut=(name,fn)=>{const m=clone();fn(m);const r=scan(m);ck('mutation: '+name+' -> '+(r[0]||'NOT CAUGHT').slice(0,70),r.length>0);};
const sub=(f,o,n)=>m=>{if(!m[f].includes(o))throw new Error('mutation anchor missing: '+o);m[f]=m[f].replace(o,n);};
mut('Delete row moved above the name',sub('tu','        Section(stringResource(R.string.topic_name)) {','        Entry(stringResource(R.string.topic_delete), value = "", action = { scope.launch { } })\n        Section(stringResource(R.string.topic_name)) {'));
mut('keyword box gets a contentDescription',sub('tu','private fun Field(label: String,','private fun Field(label: String, /* contentDescription */'));
mut('Field loses 48 dp',sub('tu','Modifier.fillMaxWidth().then(if (boxCapOn) Modifier.heightIn(max = boxCapDp.dp) else Modifier).heightIn(min = 48.dp).padding(horizontal = 16.dp).fieldKeys(focus)','Modifier.fillMaxWidth().then(if (boxCapOn) Modifier.heightIn(max = boxCapDp.dp) else Modifier).padding(horizontal = 16.dp).fieldKeys(focus)'));
mut('autocorrect on in Field',sub('tu','autoCorrectEnabled = false','autoCorrectEnabled = true'));
mut('Name box loses Done',sub('tu','imeAction = if (singleLine) androidx.compose.ui.text.input.ImeAction.Done else','imeAction = if (singleLine) androidx.compose.ui.text.input.ImeAction.Default else'));
// the anchor is the box's whole modifier chain, so the restore retry (focusRequester + the slot write after fieldKeys) is part of it; the mutation still removes fieldKeys and nothing else
mut('Keywords page box loses fieldKeys',sub('hs','modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(if (kwCapOn) Modifier.heightIn(max = kwCapDp.dp) else Modifier).bringIntoViewRequester(kwBring).onFocusChanged { if (it.isFocused) scope.launch { kwBring.bringIntoView() } }.fieldKeys(androidx.compose.ui.platform.LocalFocusManager.current).focusRequester(kwFocus).onFocusChanged { if (it.isFocused) { kwFocusedNow = true; kwSlot.value = true } },','modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).then(if (kwCapOn) Modifier.heightIn(max = kwCapDp.dp) else Modifier).bringIntoViewRequester(kwBring).onFocusChanged { if (it.isFocused) scope.launch { kwBring.bringIntoView() } }.focusRequester(kwFocus).onFocusChanged { if (it.isFocused) { kwFocusedNow = true; kwSlot.value = true } },'));
mut('lint text built from typed text',sub('tu','stringResource(res, line)','stringResource(res, line.toString())'));
mut('lint no longer a live region',sub('tu','Column(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {\n        if (includeOver','Column(Modifier.fillMaxWidth()) {\n        if (includeOver'));
mut('EN warning repeats typed text',m=>{m.en=m.en.replace('Line %1$d: only an exclusion','Line %1$d: \\"%1$s\\" only an exclusion').replace('name="kw_warn_exclusion_only">Line %1$d: \\"%1$s\\"','name="kw_warn_exclusion_only">Line %1$d: \\"%2$s\\" %1$s');});
mut('VI warning loses the line number',m=>{m.vi=m.vi.replace('name="kw_warn_double_marker">Dòng %1$d:','name="kw_warn_double_marker">Lỗi:');});
mut('Undo row stops taking focus',sub('tu','LaunchedEffect(undo != null) { if (undo != null) runCatching { undoFocus.requestFocus() } }','LaunchedEffect(undo != null) { }'));
mut('no focus after Undo',sub('tu','refocus = u.index','refocus = -1'));
mut('delete forgets Undo',sub('tu','TopicUndo.push(gone, at, System.currentTimeMillis()); back()','back()'));
mut('Add no longer records the row',sub('tu','if (i >= 0) { addFailed = false; open(i) }','if (i >= 0) { addFailed = false; edit(i) }'));
mut('syntax row loses its state',sub('tu','state = stringResource(if (syntaxOpen) R.string.a11y_expanded else R.string.a11y_collapsed),','state = "",'));
mut('syntax text always drawn',sub('tu','if (syntaxOpen)\n            Label(','if (true)\n            Label('));
mut('own click target in TopicsUi',sub('tu','@Composable\nfun TopicEditPage','@Composable\nfun Zz() { Box(Modifier.clickable { }) }\n@Composable\nfun TopicEditPage'));
mut('literal English label',sub('tu','Entry(stringResource(R.string.topic_delete), value = "", action = {','Entry("Delete", value = "", action = {'));
mut('VI string removed',m=>{m.vi=m.vi.replace(/<string name="topic_syntax_title">[^<]*<\/string>/,'');});
mut('EN and VI argument counts differ',m=>{m.vi=m.vi.replace('Đã xóa %1$s','Đã xóa');});
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
