// a11y-font-scale-focus: Topics editor and Keywords page at font scale 2.0 / 320 dp. Reading and Tab order is composition order inside one scrolling column; nothing is lazily composed, offset, layered or fixed-height. Dynamic text is announced. Source model; no TalkBack, no device, no font-scale run.
const {fnSlice}=require('./src-slice.js');
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const raw=Object.fromEntries(files.map(f=>[f,fs.readFileSync(path.join(ui,f),'utf8')]));
const code=f=>raw[f].split('\n').filter(l=>!/^\s*(import|\/\/|\*|\/\*)/.test(l)).join('\n');
const all=files.map(code).join('\n');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
// (1) order
ck('nothing reorders or hides nodes: no traversalIndex, focusProperties, focusOrder, isTraversalGroup',!/traversalIndex|isTraversalGroup|focusProperties|focusOrder|focusGroup|canFocus\s*=\s*false/.test(all));
ck('nothing is lazily composed, offset, layered or in a popup (a node that is composed is in the order)',!/Lazy(Column|Row|VerticalGrid)|\.offset\(|absoluteOffset|zIndex|Popup\(|Dialog\(|AlertDialog|ModalBottomSheet|graphicsLayer/.test(all));
ck('PageScaffold is one scrolling column (verticalScroll) inside the frame that carries the keyboard inset; the scroll position survives rotation and process death (rememberSaveable + ScrollState.Saver)',/Column\(Modifier\.widthIn\(max = 520\.dp\)\.fillMaxWidth\(\)\.verticalScroll\(androidx\.compose\.runtime\.saveable\.rememberSaveable\(saver = androidx\.compose\.foundation\.ScrollState\.Saver\) \{ androidx\.compose\.foundation\.ScrollState\(0\) \}\)/.test(code('Page.kt')));
const ed=code('TopicsUi.kt');const page=ed.slice(ed.indexOf('fun TopicEditPage'),ed.indexOf('private fun Field'));
const order=['R.string.topic_name)','R.string.topic_mode_show','R.string.topic_mode_hide','R.string.topic_on)','R.string.topic_delete','R.string.topic_keywords)','R.string.topic_channels)','R.string.topic_hint','R.string.topic_syntax_title'];
const at=order.map(k=>page.indexOf('PageScaffold(stringResource(R.string.topic_edit_title), leave)')>=0?page.indexOf(k,page.indexOf('PageScaffold(stringResource(R.string.topic_edit_title), leave)')):-1);
ck('Topics editor order: name, show, hide, on, delete, keywords, channels, hint, syntax ('+at.join(',')+')',at.every((x,i)=>x>0&&(i===0||x>at[i-1])));
ck('each text box sits under a Section heading of its own name (3 of 3)',['topic_name','topic_keywords','topic_channels'].every(k=>new RegExp('Section\\(stringResource\\(R\\.string\\.'+k+'\\)\\) \\{\\s*Card \\{ Field\\(stringResource\\(R\\.string\\.'+k).test(page)));
const hp=code('HomeScreen.kt');const kp=hp.slice(hp.indexOf('fun KeywordsPage'));
const ko=['PageScaffold(stringResource(R.string.keywords_title), leave) {\n','BasicTextField(','R.string.keywords_hint','R.string.kw_truncated','KeywordWarnings('];
const ka=[];let from=kp.indexOf(ko[0]);ka.push(from);for(const k of ko.slice(1)){from=kp.indexOf(k,from+1);ka.push(from);}
ck('Keywords order: title, box, hint inside the box, truncated note, warnings ('+ka.join(',')+')',ka.every(x=>x>0)&&ka.slice(1).every((x,i)=>x>ka[i]));
// font scale: no fixed height on anything that holds text
const fixed=[...all.matchAll(/\.(height|size|requiredHeight|requiredSize)\([^)]*\)/g)].map(m=>m[0]);
/* 6, was 7: the wizard's four 4 dp step bars are gone (the step count is header text now, PageScaffold trailing); nothing took their place */
ck('fixed sizes are only icons, bars and rules ('+fixed.length+': '+fixed.join(' ')+')',fixed.length===6&&fixed.every(x=>/dp(, \d+\.dp)?\)$/.test(x)));
ck('rows and fields grow: Entry heightIn(min = HexTokens.RowMinDp.dp), text field heightIn(min = 48.dp)',/BoxWithConstraints\(Modifier\.fillMaxWidth\(\)\.then\(mod\)\.then\(click\)\.then\(group\)\.heightIn\(min = HexTokens\.RowMinDp\.dp\)/.test(code('HexAtoms.kt'))&&/heightIn\(min = 48\.dp\)\.padding\(horizontal = 16\.dp\)\.fieldKeys/.test(ed));
ck('text boxes scroll inside themselves: Topics maxLines 6, Keywords maxLines 12',/maxLines = if \(singleLine\) 1 else 6/.test(ed)&&/maxLines = 12/.test(hp));
ck('Entry title wraps to 2 lines before ellipsis (RowTitle) and the value cap is 140 dp',/lines = 2[\s\S]{0,200}widthIn\(max = 140\.dp\)/.test(code('HexAtoms.kt')));
// (2) dynamic content
const live=/liveRegion = (androidx\.compose\.ui\.semantics\.)?LiveRegionMode\.Polite/;
ck('keyword syntax warnings: one polite live column',/Column\(Modifier\.fillMaxWidth\(\)\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\)/.test(fnSlice(ed,'KeywordWarnings')));
ck('Keywords "truncated" note is polite live and not repeated by the warnings column (includeOver = false)',live.test((hp.split('\n').find(l=>/if \(kwOver\) Label/.test(l))||''))&&/KeywordWarnings\(kwText, max = 1, includeOver = false\)/.test(hp));
ck('Topics editor warnings: keywords column shows all, channels column max = 0',/KeywordWarnings\(kw\)/.test(ed)&&/KeywordWarnings\(ch, max = 0\)/.test(ed));
ck('"Filter list was updated" is one announceForAccessibility after a retried refresh, never at page open',/val filtersUpdated = stringResource\(R\.string\.filters_updated\)/.test(hp)&&/LaunchedEffect\(filtersBad\) \{ if \(!filtersBad && retried\) \{ retried = false; (if \(tryHeld\) runCatching \{ backFocus\.requestFocus\(\) \}; tryHeld = false; )?view\.announceForAccessibility\(filtersUpdated\) \} \}/.test(hp));
ck('"Filter list was updated" string in EN and VI',['values','values-vi'].every(d=>/name="filters_updated"/.test(fs.readFileSync(path.join(ui,'../../../../../res',d,'strings.xml'),'utf8'))));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
