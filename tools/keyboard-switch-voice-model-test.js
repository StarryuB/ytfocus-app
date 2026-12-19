// keyboard-switch-voice-model: hardware keyboard, Switch Access and Voice Access, read from the source. Which rows can be pressed and how, Tab order per screen, Back and Esc, whether a visible label is inside its spoken name (Voice Access "tap <name>"), and which text boxes have no name of their own. No device, no TalkBack, no Voice Access.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui');const rs=path.join(root,'app/src/main/res');
const rd=p=>fs.readFileSync(p,'utf8');
const real={src:Object.fromEntries(fs.readdirSync(ui).filter(f=>f.endsWith('.kt')).map(f=>[f,rd(path.join(ui,f))])),en:rd(path.join(rs,'values/strings.xml')),vi:rd(path.join(rs,'values-vi/strings.xml'))};
const str=(x,k)=>{const m=x.match(new RegExp('<string name="'+k+'">([^<]*)</string>'));return m&&m[1].replace(/\\'/g,"'");};
const fn=(s,name)=>{const a=s.search(new RegExp('\\n(internal |private )?fun '+name+'\\('));if(a<0)return '';const m=s.slice(a+5).search(/\n(@Composable\n)?(internal |private )?fun /);return s.slice(a,m<0?s.length:a+5+m);};
const tok=t=>[...t.matchAll(/\b(BigButton|Entry|Toggle|Action|BasicTextField|Field|AttentionRow)\((?:stringResource\(\s*R\.string\.(\w+)|if \(([^)]*)\)|[a-zA-Z.]+\(?)?/g)].map(m=>m[1]+(m[2]?':'+m[2]:'')).join(' ');
const ORDER={
 HomeScreen:['HomeScreen.kt','BigButton Action:retry_action Action:cert_reinstall Action:always_on_title Action:browser_get Entry:home_hint_no_rules AttentionRow Entry:status_title Entry:section_blocks Entry:keywords_title Entry:whitelist_title Entry:topics_title Entry:browsers_title Entry:setup_cert Entry:always_on_title Entry:language'],
 BlocksPage:['HomeScreen.kt','Toggle'],
 KeywordsPage:['HomeScreen.kt','BasicTextField Entry:topic_syntax_title'],
 StatusPage:['HomeScreen.kt','Entry:setup_cert AttentionRow'],
 TopicsPage:['TopicsUi.kt','Entry:topic_deleted Entry Entry Entry:topics_add'],
 TopicEditPage:['TopicsUi.kt','Field:topic_name Entry:topic_mode_show Entry:topic_mode_hide Toggle:topic_on Entry:topic_delete Field:topic_keywords Field:topic_channels Entry:topic_syntax_title'],
 SettingsScreen:['SettingsScreen.kt','Entry:filters_reset_done Entry:topics_title Entry Entry:reset_filters']};
// SettingsScreen's one Entry in the middle is drawn once per entry in Languages.all (settings-language-page-states-test.js
// and LanguagesNoHardcodedTagTest pin that), so the model sees one row there and the screen shows one per language.
/* A page has a back when it passes one: named (back = ...) or as the second positional argument, which is what the
   scaffold's signature makes it. The title may be followed by other named arguments (the slot the status line draws
   in), and that is not a back. */
const topArgs=s=>{const o=[];let d=0,c='';for(const ch of s){if('([{'.includes(ch))d++;if(')]}'.includes(ch))d--;if(ch===','&&d===0){o.push(c);c='';}else c+=ch;}if(c.trim())o.push(c);return o.map(x=>x.trim());};
const hasBack=s=>{const a=topArgs(String(s).replace(/\)\s*\{?\s*$/,'').trim());return a.some(x=>/^back\s*=/.test(x))||(a.length>=2&&!/^[A-Za-z_]\w*\s*=/.test(a[1]));};
function scan(m){const v=[];const all=Object.entries(m.src);
 // 1 every press target: clickable or toggleable, a Role, Space before it; no gesture code
 const sites=[];for(const [f,s] of all)s.split('\n').forEach((l,i)=>{if(/\.(clickable|toggleable)\(/.test(l)&&!/^\s*(\/\*|\/\/|\*)/.test(l))sites.push([f,i+1,l]);});
 if(sites.length!==6) v.push('press targets: '+sites.length+' (expected 6: Entry, Toggle, BigButton, Action, the notification-settings label, the back box)');
 for(const [f,i,l] of sites){if(!/spaceActivates\(/.test(l.split(/\.(clickable|toggleable)\(/)[0]))v.push(f+':'+i+': Space is not added before the press handler');if(!/role = Role\.\w+/.test(l)&&!/role = role/.test(l))v.push(f+':'+i+': no role (Voice Access and Switch Access read it)');}
 for(const [f,s] of all)if(/pointerInput|combinedClickable|detectTapGestures|detectDrag|draggable|swipeable|onLongClick/.test(s.replace(/\/\*[\s\S]*?\*\//g,'').replace(/\/\/.*$/gm,'')))v.push(f+': a gesture the keyboard and Switch Access cannot do');
 for(const [f,s] of all)if(/focusable\(\)|canFocus\s*=\s*false|focusProperties|tabIndex|traversalIndex|FocusRequester\.Cancel/.test(s))v.push(f+': changes which items can take focus or their order');
 // 2 Tab order per screen = composition order, pinned
 for(const [n,[f,exp]] of Object.entries(ORDER)){const got=tok(fn(m.src[f]||'',n));if(got!==exp)v.push('Tab order of '+n+' changed: '+got);}
 // 3 Back and Esc: only Home and Setup have no back
 const calls=[];for(const [f,s] of all)for(const x of s.matchAll(/PageScaffold\(([^\n]*)/g)){if(/fun PageScaffold/.test(x[0]))continue;calls.push([f,x[1]]);}
 if(calls.length===0) v.push('read no PageScaffold calls at all: the scan read nothing, which is not the same as no page having a back');
 const nb=calls.filter(([f,a])=>!hasBack(a)).map(([f,a])=>f+':'+a.slice(0,40));
 if(nb.length!==2||!nb.some(x=>/YTFocus/.test(x))||!nb.some(x=>/SetupScreen/.test(x))) v.push('pages without a back: '+nb.join(' | ')+' (expected Home and Setup only)');
 if(!/BackHandler\(onBack = back\)/.test(m.src['Page.kt'])||!/Key\.Escape/.test(m.src['Page.kt'])) v.push('Page: system Back or Esc missing');
 // 4 Voice Access: the spoken name must contain every visible text of its row (WCAG 2.5.3)
 const tg=m.src['TopicsUi.kt'];if(!/Toggle\(stringResource\(R\.string\.topic_on\), null,[\s\S]{0,260}label = stringResource\(R\.string\.topic_on_named, /.test(tg)) v.push('topic switch: visible text or spoken name changed');
 for(const [l,x] of [['EN',m.en],['VI',m.vi]]){const vis=str(x,'topic_on'),nm=str(x,'topic_on_named');if(!vis||!nm||!nm.toLowerCase().includes(vis.toLowerCase()))v.push(l+': spoken name of the topic switch does not contain its visible text "'+vis+'"');}
 const hs=m.src['HomeScreen.kt'];if(!/label = if \(note != null\) "\$title\. \$note" else title\)/.test(hs)) v.push('Block toggles: the spoken name is no longer visible title plus note');
 const cd=[];for(const [f,s] of all)s.split('\n').forEach((l,i)=>{if(/contentDescription\s*=|Image\((?!painterResource\([^)]*\), null)/.test(l)&&!/import/.test(l))cd.push(f+':'+(i+1));});
 const lab=[];for(const [f,s] of all)for(const x of s.matchAll(/\blabel = ([^\n]*)/g))lab.push(f+': '+x[1].slice(0,50));
 if(lab.length!==3) v.push('spoken names set with label =: '+lab.length+' (expected the 3 switches above; each new one needs a label-in-name check)');
 if(cd.filter(x=>!/^(HexAtoms|Page)\.kt/.test(x)).length) v.push('contentDescription or Image outside HexAtoms and Page: '+cd.join(','));
 if(!/Image\(painterResource\(R\.drawable\.ic_back\), stringResource\(R\.string\.back_label\)/.test(m.src['Page.kt'])) v.push('back icon has no spoken name');
 // 5 text boxes: Tab and Esc keys on all; none has a name of its own (a heading before it names it for a swipe, not for Voice Access)
 const tf=[];for(const [f,s] of all)for(const x of s.matchAll(/BasicTextField\(/g)){const seg=s.slice(x.index,x.index+1900);const end=seg.search(/\n\s*\)\s*\n|\n\}\n/);tf.push([f,end<0?seg:seg.slice(0,end)]);}
 if(tf.length!==3) v.push('text boxes: '+tf.length+' (expected 3 call sites: Field, the keywords page and the channel whitelist page)');
 for(const [f,t] of tf){if(!/fieldKeys\(/.test(t))v.push(f+': a text box without Tab and Esc keys');if(/semantics|contentDescription|testTag/.test(t.replace(/testTag\([^)]*\)/g,'')))v.push(f+': a text box now has its own semantics: update the table in docs/A11Y.md');}
 if(!/private fun Field\(label: String/.test(m.src['TopicsUi.kt'])) v.push('Field signature changed');
 return v;}
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const base=scan(real);ck('real source: no violation'+(base.length?' -> '+base.join(' | '):''),base.length===0);
const clone=()=>JSON.parse(JSON.stringify(real));
const mut=(name,fn)=>{const m=clone();fn(m);const r=scan(m);ck('mutation: '+name+' -> '+(r[0]||'NOT CAUGHT').slice(0,80),r.length>0);};
const sub=(f,o,n,all)=>m=>{if(!m.src[f].includes(o))throw new Error('anchor missing: '+o);m.src[f]=m.src[f].split(o).join(n);};
mut('Entry loses Space',sub('HexAtoms.kt','Modifier.spaceActivates(action).clickable(role = role','Modifier.clickable(role = role'));
mut('Action loses its role',sub('HexAtoms.kt','.spaceActivates(onClick).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp)','.spaceActivates(onClick).clickable(onClick = onClick).padding(horizontal = 12.dp)'));
mut('a long press is added',sub('HexAtoms.kt','fun Action(','fun Action2() { Modifier.combinedClickable() }\nfun Action('));
mut('a focus order override',sub('Page.kt','fun PageScaffold(','val x = Modifier.focusProperties { }\nfun PageScaffold('));
mut('Home rows swap (keywords before blocks)',m=>{const s=m.src['HomeScreen.kt'];const a=s.indexOf('Entry(stringResource(R.string.section_blocks)');const b=s.indexOf('Entry(stringResource(R.string.keywords_title)');const ea=s.indexOf('\n',a),eb=s.indexOf('\n',b);m.src['HomeScreen.kt']=s.slice(0,a)+s.slice(b,eb)+s.slice(ea,b)+s.slice(a,ea)+s.slice(eb);});
mut('Delete moves below Keywords in the editor',m=>{let s=m.src['TopicsUi.kt'];s=s.replace('Entry(stringResource(R.string.topic_delete)','Entry(stringResource(R.string.topic_syntax_title)').replace('Section(stringResource(R.string.topic_channels)) {','Entry(stringResource(R.string.topic_delete)){}\nSection(stringResource(R.string.topic_channels)) {');m.src['TopicsUi.kt']=s;});
mut('Settings page gets no back',sub('SettingsScreen.kt','PageScaffold(stringResource(R.string.language), back)','PageScaffold(stringResource(R.string.language))'));
mut('system Back removed',sub('Page.kt','BackHandler(onBack = back)','Unit'));
mut('topic switch name loses the visible word (EN)',m=>{m.en=m.en.replace(/(<string name="topic_on_named">)[^<]*/,'$1Topic %1$s');});
mut('topic switch name loses the visible word (VI)',m=>{m.vi=m.vi.replace(/(<string name="topic_on_named">)[^<]*/,'$1Chu de %1$s');});
mut('Block toggle name drops the note',sub('HomeScreen.kt','label = if (note != null) "$title. $note" else title','label = title'));
mut('a third spoken name is added',sub('HexAtoms.kt','fun Action(text: String, onClick: () -> Unit) {','fun Action(text: String, onClick: () -> Unit) {\n    val q = Modifier.semantics { label = "x" }'));
mut('text box without Tab and Esc',sub('TopicsUi.kt','.heightIn(min = 48.dp).padding(horizontal = 16.dp).fieldKeys(focus)','.heightIn(min = 48.dp).padding(horizontal = 16.dp)'));
mut('a text box gets a name',sub('TopicsUi.kt','.heightIn(min = 48.dp).padding(horizontal = 16.dp).fieldKeys(focus)','.heightIn(min = 48.dp).padding(horizontal = 16.dp).semantics { contentDescription = label }.fieldKeys(focus)'));
mut('back icon loses its name',sub('Page.kt','stringResource(R.string.back_label)','""'));
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
