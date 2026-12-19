// a11y-talkback-order: reading and Tab order come from the layout (composition) order: one column per page, no traversalIndex. Pins what keeps that true: headings, merged groups, decorative images, unlabeled controls, text-field naming, nested live regions. Source model, no TalkBack run.
const {fnSlice}=require('./src-slice.js');
const fs=require('fs'),path=require('path');const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const all=Object.fromEntries(files.map(f=>[f,rd(f)]));
const code=f=>all[f].split('\n').filter(l=>!/^\s*(\/\/|\*|\/\*)/.test(l)).join('\n');
const count=(re)=>files.reduce((n,f)=>n+(code(f).match(re)||[]).length,0);
ck('no traversalIndex / isTraversalGroup: reading order is the layout order',count(/traversalIndex|isTraversalGroup|traversalGroup/g)===0);
ck('no focusProperties/focusOrder override (Tab order = layout order)',count(/focusProperties|focusOrder|FocusOrder/g)===0);
// headings
const titleSp=+(/const val TitleSp = (\d+)/.exec(all['HexTokens.kt'])||[])[1];
ck('TitleSp token is Hex 26 sp',titleSp===26);
ck('PageScaffold title is a heading',/Label\(title, size = HexTokens\.TitleSp[\s\S]{0,400}heading\(\)/.test(all['Page.kt']));
ck('Section caption is a heading',/Label\(caption[\s\S]{0,160}heading\(\)/.test(all['Page.kt']));
ck('exactly 2 heading sites',count(/\bheading\(\)/g)===2);
// every page goes through PageScaffold (so every page has a heading and the same order)
const pages=['HomeScreen.kt','SetupScreen.kt','TopicsUi.kt','CertScreen.kt','SettingsScreen.kt'];
for(const f of pages)ck(f+' draws through PageScaffold',/PageScaffold\(/.test(all[f]));
// merged groups
ck('mergeDescendants sites are exactly: Entry group, Home status row, AttentionLive (the three Setup progress bars are gone, replaced by one step label) ('+count(/mergeDescendants = true/g)+')',count(/mergeDescendants = true/g)===3);
ck('AttentionLive merges its row (inner live regions become one announcement)',/mergeDescendants = true/.test(fnSlice(all['HomeScreen.kt'],'AttentionLive')));
ck('Home status row merges icon + text',/Row\(Modifier\.heightIn\(min = 26\.dp\)\.semantics\(mergeDescendants = true\)/.test(all['HomeScreen.kt']));
// decorative content
ck('clearAndSetSemantics sites are exactly 3 (the "!" glyph, the Entry value, the row chevron that must stay unspoken)',count(/^(?!import).*clearAndSetSemantics/gm)===3);
const imgs=[];for(const f of files)for(const m of code(f).matchAll(/Image\(painterResource\(R\.drawable\.(\w+)\),\s*([^,]+),/g))imgs.push({f,d:m[1],cd:m[2].trim()});
ck('exactly 2 images: '+imgs.map(i=>i.d+' '+i.cd).join(' | '),imgs.length===2);
for(const i of imgs){if(i.cd==='null')ck(i.f+' '+i.d+': decorative (null) and inside the merged status row',/semantics\(mergeDescendants = true\)[\s\S]{0,900}ic_check/.test(all[i.f]));
  else ck(i.f+' '+i.d+': has a spoken label from a string resource',/stringResource\(R\.string\.back_label\)/.test(i.cd));}
// controls always carry text: Entry/Toggle/BigButton/Action take a String, never an icon only
ck('BigButton and Action take a text String',/fun BigButton\(text: String/.test(all['HexAtoms.kt'])&&/fun Action\(text: String/.test(all['HexAtoms.kt']));
ck('Entry and Toggle take a title String',/fun Entry\(title: String/.test(all['HexAtoms.kt'])&&/fun Toggle\(title: String/.test(all['HexAtoms.kt']));
ck('back_label exists in EN and VI',['values','values-vi'].every(d=>/name="back_label"/.test(fs.readFileSync(path.join(ui,'../../../../../res',d,'strings.xml'),'utf8'))));
// text fields: no contentDescription (it would replace the text TalkBack reads); the name comes from the heading above the field
ck('no contentDescription on a text field chain',!/BasicTextField[\s\S]{0,900}?contentDescription/.test(code('TopicsUi.kt').split('private fun Field')[1]||'')&&!/BasicTextField\([\s\S]{0,900}?contentDescription/.test(code('HomeScreen.kt')));
const tu=code('TopicsUi.kt');
for(const k of ['topic_name','topic_keywords','topic_channels'])ck('Topic field '+k+' sits right under a Section heading of the same name',new RegExp('Section\\(stringResource\\(R\\.string\\.'+k+'\\)\\)\\s*\\{\\s*Card \\{ Field\\(stringResource\\(R\\.string\\.'+k+'\\)').test(tu));
ck('keywords page: the box sits under the page heading (PageScaffold keywords_title)',/PageScaffold\(stringResource\(R\.string\.keywords_title\), leave\) \{\s*Card \{/.test(code('HomeScreen.kt')));
// live regions: statuses only, never on a clickable row (it would be announced on every state change of the row)
for(const f of files)code(f).split('\n').forEach((l,i)=>{if(/liveRegion = LiveRegionMode/.test(l)&&/clickable\(|toggleable\(/.test(l))ck(f+':'+(i+1)+' live region on a clickable',false);});
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
