// a11y-localized-strings-audit: every text the screens show or speak (Label, Entry, Toggle, Action, BigButton, PageScaffold title, contentDescription, stateDescription, paneTitle, announceForAccessibility, Image description) comes from a string resource, not a literal; every key the UI uses exists in English and Vietnamese with the same placeholders and plural keys. Source model; no device, no TalkBack, no locale switch run.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','app/src/main');
const ui=path.join(root,'java/com/ytfocus/app/ui');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const strip=s=>s.replace(/\/\*[\s\S]*?\*\//g,m=>m.replace(/[^\n]/g,' ')).split('\n').map(l=>/^\s*(import|\/\/|\*)/.test(l)?'':l.replace(/\s\/\/.*$/,'')).join('\n');
const src=Object.fromEntries(files.map(f=>[f,strip(fs.readFileSync(path.join(ui,f),'utf8'))]));
let fail=0,n=0;const ck=(m,ok,extra)=>{n++;if(!ok){fail++;console.log('FAIL',m,extra||'');}else console.log('ok',m);};
/* a literal that is only compared (== "en") is a condition, not shown text */
const lit=e=>[...e.replace(/(==|!=)\s*"(?:[^"\\]|\\.)*"/g,'').matchAll(/"((?:[^"\\]|\\.)*)"/g)].map(m=>m[1].replace(/\$\{[^}]*\}|\$\w+/g,'')).filter(t=>/\p{L}{2}/u.test(t));
// split a call's arguments at top-level commas (strings and brackets respected)
function callArgs(s,open){let d=0,i=open,cur='',out=[],q=false;for(;i<s.length;i++){const c=s[i];if(q){cur+=c;if(c==='\\'){cur+=s[++i];}else if(c==='"')q=false;continue;}if(c==='"'){q=true;cur+=c;continue;}if('([{'.includes(c)){d++;if(d>1)cur+=c;continue;}if(')]}'.includes(c)){d--;if(d===0){out.push(cur);return out;}cur+=c;continue;}if(c===','&&d===1){out.push(cur);cur='';continue;}cur+=c;}return out;}
const spokenNamed=/^\s*(title|note|value|state|disabledReason|label|text|contentDescription|stateDescription)\s*=\s*([\s\S]*)$/;
const calls=['Label','BigButton','Action','Entry','Toggle','PageScaffold'];
const scanCalls=src=>{const bad=[],allowed=[];let seen=0;
for(const [f,s] of Object.entries(src))for(const name of calls){const re=new RegExp('(?<![\\w.])'+name+'\\(','g');let m;while((m=re.exec(s))){const before=s.slice(Math.max(0,m.index-12),m.index);if(/fun\s+$/.test(before))continue;const args=callArgs(s,m.index+name.length);seen++;args.forEach((a,k)=>{const nm=a.match(spokenNamed);let expr=null;if(nm)expr=nm[2];else if(k===0&&!/^\s*\w+\s*=/.test(a))expr=a;if(expr==null||/\{/.test(expr)&&/->/.test(expr))return;const L=lit(expr);if(L.length){const where=f+':'+(s.slice(0,m.index).split('\n').length)+' '+name+' '+L.map(x=>JSON.stringify(x)).join(',');if(name==='PageScaffold'&&/^\s*"YTFocus"\s*$/.test(expr))allowed.push(where);else bad.push(where);}});}}return{bad,allowed,seen};};
const {bad,allowed,seen}=scanCalls(src);
ck('call sites scanned: '+seen+' (Label, BigButton, Action, Entry, Toggle, PageScaffold)',seen>40);
ck('no visible or spoken text literal in those calls',bad.length===0,bad.join(' | '));
console.log('  allowed literal (the product name, not translated, same in EN and VI): '+allowed.join('; '));
ck('exactly one allowed literal, the product name in the Home page title',allowed.length===1&&/HomeScreen/.test(allowed[0]));
// semantics and announcements
const scanSem=src=>{const sem=[];for(const [f,s] of Object.entries(src))s.split('\n').forEach((l,i)=>{if(/(contentDescription|stateDescription|paneTitle)\s*=|announceForAccessibility\(|AnnotatedString\(/.test(l)&&!/import/.test(l))sem.push([f,i+1,l.replace(/testTag\("[^"]*"\)/g,'testTag()')]);/* testTag is a test hook, never spoken or shown */}); return sem;};
const semBadOf=sem=>sem.filter(([f,i,l])=>lit(l.replace(/^[^=(]*[=(]/,'')).length);
const sem=scanSem(src);
ck('semantic sinks found: '+sem.length,sem.length>=4);
ck('no letters in a literal on any semantic sink line',sem.every(([f,i,l])=>lit(l.replace(/^[^=(]*[=(]/,'')).length===0),sem.filter(([f,i,l])=>lit(l.replace(/^[^=(]*[=(]/,'')).length).map(x=>x[0]+':'+x[1]).join(','));
ck('Image: back icon has the string resource description, the check icon is decorative (null)',/Image\(painterResource\(R\.drawable\.ic_back\), stringResource\(R\.string\.back_label\)/.test(src['Page.kt'])&&/Image\(painterResource\(R\.drawable\.ic_check\), null/.test(src['HomeScreen.kt']));
ck('Toggle announcements built from titles: only ". " joins strings (HomeScreen label template has no words)',/label = if \(note != null\) "\$title\. \$note" else title/.test(src['HomeScreen.kt']));
// self-check: a fake literal put into a copy of the source must be caught (3 forms), and the real source must stay clean
const fake=(name,body)=>({...src,['Fake_'+name+'.kt']:strip(body)});
const hit=(name,body)=>{const c=scanCalls(fake(name,body)),sm=semBadOf(scanSem(fake(name,body)));return c.bad.filter(x=>x.startsWith('Fake_')).length+sm.filter(x=>x[0].startsWith('Fake_')).length;};
ck('negative case: Label("x") with words is caught',hit('label','@Composable fun Fake() { Label("Hello there") }')>0);
ck('negative case: contentDescription = "x" is caught',hit('cd','@Composable fun Fake() { Box(Modifier.semantics { contentDescription = "Hello there" }) }')>0);
ck('negative case: stateDescription = "x" is caught',hit('sd','@Composable fun Fake() { Box(Modifier.semantics { stateDescription = "Hello there" }) }')>0);
ck('negative case: the same forms with a string resource or a word-free template are NOT flagged',hit('ok','@Composable fun Fake() { Label(stringResource(R.string.back_label)); Box(Modifier.semantics { contentDescription = stringResource(R.string.back_label); stateDescription = "$a. $b" }) }')===0);
ck('the real source has no Fake_ file and is clean on both scans',!Object.keys(src).some(f=>f.startsWith('Fake_'))&&bad.length===0&&semBadOf(sem).length===0);
// resources
const rd=p=>fs.readFileSync(path.join(root,'res',p),'utf8');
const parse=x=>{const st={},pl={};for(const m of x.matchAll(/<string\s+name="(\w+)"([^>]*)>([\s\S]*?)<\/string>/g))st[m[1]]={t:m[3],nt:/translatable="false"/.test(m[2])};for(const m of x.matchAll(/<plurals\s+name="(\w+)">([\s\S]*?)<\/plurals>/g))pl[m[1]]=[...m[2].matchAll(/quantity="(\w+)"/g)].map(q=>q[1]).sort().join(',')+'|'+[...m[2].matchAll(/<item[^>]*>([\s\S]*?)<\/item>/g)].map(i=>ph(i[1])).sort().join(';');return{st,pl};};
const ph=t=>(t.match(/%(\d+\$)?[sd]/g)||[]).map(p=>p.replace(/^%\d+\$/,'%')).sort().join('');
const en=parse(rd('values/strings.xml')),vi=parse(rd('values-vi/strings.xml'));
const used=new Set();const usedPl=new Set();for(const s of Object.values(src)){for(const m of s.matchAll(/R\.string\.(\w+)/g))used.add(m[1]);for(const m of s.matchAll(/R\.plurals\.(\w+)/g))usedPl.add(m[1]);}
for(const f of ['HomeAttention.kt'])if(!src[f])0;
ck('UI uses '+used.size+' string keys and '+usedPl.size+' plural keys',used.size>60);
ck('every string key the UI uses is in English',[...used].every(k=>en.st[k]),[...used].filter(k=>!en.st[k]).join(','));
ck('every string key the UI uses is in Vietnamese',[...used].every(k=>vi.st[k]),[...used].filter(k=>!vi.st[k]).join(','));
ck('every plural key the UI uses is in both languages',[...usedPl].every(k=>en.pl[k]&&vi.pl[k]),[...usedPl].filter(k=>!(en.pl[k]&&vi.pl[k])).join(','));
const eK=Object.keys(en.st).filter(k=>!en.st[k].nt),vK=Object.keys(vi.st);
ck('English and Vietnamese have the same '+eK.length+' translatable string keys',eK.length===vK.length&&eK.every(k=>vi.st[k]),'only EN: '+eK.filter(k=>!vi.st[k]).join(',')+' only VI: '+vK.filter(k=>!en.st[k]).join(','));
ck('same placeholders (count and type) in every EN/VI pair',eK.every(k=>!vi.st[k]||ph(en.st[k].t)===ph(vi.st[k].t)),eK.filter(k=>vi.st[k]&&ph(en.st[k].t)!==ph(vi.st[k].t)).join(','));
ck('same plural keys and placeholders in EN and VI ('+Object.keys(en.pl).length+' plurals; VI may use fewer quantities, so only the placeholders are compared)',Object.keys(en.pl).every(k=>vi.pl[k]&&[...new Set(en.pl[k].split('|')[1].split(';'))].join()===[...new Set(vi.pl[k].split('|')[1].split(';'))].join()),Object.keys(en.pl).filter(k=>!vi.pl[k]).join(','));
const spokenKeys=['back_label','a11y_expanded','a11y_collapsed','t_ignored_reason','topic_on_disabled','topic_on_named','preset_state_added','preset_state_add'];
ck('the keys spoken by TalkBack exist, non-empty, in both languages',spokenKeys.every(k=>en.st[k]&&vi.st[k]&&en.st[k].t.trim()&&vi.st[k].t.trim()),spokenKeys.filter(k=>!(en.st[k]&&vi.st[k])).join(','));
ck('no spoken key has the same text in EN and VI by copy (a missed translation)',spokenKeys.every(k=>!en.st[k]||!vi.st[k]||en.st[k].t!==vi.st[k].t),spokenKeys.filter(k=>en.st[k]&&vi.st[k]&&en.st[k].t===vi.st[k].t).join(','));
console.log(fail?'FAILED '+fail+' of '+n:'ALL GREEN ('+n+' ok)');process.exit(fail?1:0);
