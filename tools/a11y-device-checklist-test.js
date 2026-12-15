// a11y-device-checklist: docs/a11y-device-checks.md and .vi.md are the TalkBack phone check. Every quoted line must be the real app string (EN and VI), every string must still be drawn by the screen the step names, and the two docs must match the spec step for step. No device, no TalkBack.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const gen=require('./a11y-device-checklist.js');
const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui');
const rd=p=>fs.readFileSync(p,'utf8');
const real={en:rd(path.join(root,'app/src/main/res/values/strings.xml')),vi:rd(path.join(root,'app/src/main/res/values-vi/strings.xml')),
 docEn:rd(path.join(root,'docs/a11y-device-checks.md')),docVi:rd(path.join(root,'docs/a11y-device-checks.vi.md')),
 src:Object.fromEntries(fs.readdirSync(ui).filter(f=>f.endsWith('.kt')).map(f=>[f,rd(path.join(ui,f))])),
 a11y:rd(path.join(root,'docs/A11Y.md'))};
function scan(m){const v=[];let b;
 try{b=gen.build(gen.load(m.en,m.vi));}catch(e){return ['build: '+e.message];}
 if(b.en!==m.docEn) v.push('docs/a11y-device-checks.md is not what the strings and the spec give (run node tools/a11y-device-checklist.js)');
 if(b.vi!==m.docVi) v.push('docs/a11y-device-checks.vi.md is not what the strings and the spec give');
 const all=Object.values(m.src).join('\n');
 /* A language row is drawn from Languages.all: a screen that reads Languages.labelRes draws every registered
    language_<tag>, so the key is no longer named in the screen (LanguagesNoHardcodedTagTest keeps it that way). */
 const langKeys=new Set([...rd(path.join(root,'app/src/main/java/com/ytfocus/app/Languages.kt')).matchAll(/Lang\("([a-z]{2,3})"/g)].map(x=>'language_'+x[1]));
 const drawn=(text,k)=>new RegExp('R\\.string\\.'+k+'\\b').test(text)||(langKeys.has(k)&&/Languages\.(labelRes|all)/.test(text));
 gen.steps.forEach((s,i)=>{const files=s.src.map(f=>m.src[f]||'').join('\n');
  for(const g of [...s.auto,...s.says])for(const it of g)for(const k of gen.keysOf(it)){
   if(k==='app_name'){if(!/PageScaffold\("YTFocus"\)/.test(m.src['HomeScreen.kt']||'')||b.str.en.app_name!=='YTFocus'||b.str.vi.app_name!=='YTFocus')v.push('step '+(i+1)+': Home title is no longer the app name');continue;}
   if(!drawn(files,k)) v.push('step '+(i+1)+': '+k+' is not drawn by '+s.src.join(', '));
   for(const l of ['en','vi']) if(!(b.str[l][k]||'').trim()) v.push('step '+(i+1)+': '+k+' empty in '+l);}
  for(const k of gen.doKeys(s)) if(!drawn(all,k)) v.push('step '+(i+1)+': label '+k+' is not drawn by any screen');});
 const rows=t=>(t.match(/^\| \d+ \|/gm)||[]).length;
 if(rows(m.docEn)!==gen.steps.length||rows(m.docVi)!==gen.steps.length) v.push('row count differs from the spec');
 if(gen.steps.length<15) v.push('fewer than 15 steps');
 for(const sc of ['Setup','Home','Settings','Topics','Status']) if(!gen.steps.some(s=>s.n===sc)) v.push('no step for '+sc);
 for(const [n,t] of [['en',m.docEn],['vi',m.docVi]]){ if(/\blanes?\b|\bSHA\b|-test|Kotlin|adb /i.test(t)) v.push(n+' doc names a lane, test, SHA, Kotlin or adb'); if(/[\u2014]/.test(t)) v.push(n+' doc has an em dash'); }
 if(!/a11y-device-checks\.md/.test(m.a11y)||!/a11y-device-checks\.vi\.md/.test(m.a11y)) v.push('A11Y.md does not link both phone checks');
 return v;}
let fail=0,okc=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else{okc++;console.log('ok',n);}};
const base=scan(real);ck('real docs: no violation'+(base.length?' -> '+base.join(' | '):''),base.length===0);
const b0=gen.build();const nk=new Set();for(const s of gen.steps){for(const g of [...s.auto,...s.says])for(const it of g)gen.keysOf(it).forEach(k=>nk.add(k));gen.doKeys(s).forEach(k=>nk.add(k));}
ck('steps: '+gen.steps.length+', strings quoted: '+nk.size+', checked in EN and VI',gen.steps.length>=15&&nk.size>=40);
const clone=()=>JSON.parse(JSON.stringify(real));
const mut=(name,fn)=>{const m=clone();fn(m);const r=scan(m);ck('mutation: '+name+' -> '+(r[0]||'NOT CAUGHT').slice(0,80),r.length>0);};
const rep=(f,re,to)=>m=>{if(!re.test(m[f]))throw new Error('anchor missing '+re);m[f]=m[f].replace(re,to);};
mut('an English string is reworded',rep('en',/(<string name="setup_t2">)[^<]*/,'$1Install it'));
mut('a Vietnamese string is reworded',rep('vi',/(<string name="vpn_denied">)[^<]*/,'$1X'));
mut('a Vietnamese string is removed',m=>{m.vi=m.vi.replace(/<string name="topic_undo">[^<]*<\/string>/,'');});
mut('a string gains a placeholder the spec does not fill',rep('en',/(<string name="back_label">)[^<]*/,'$1Back %1$d'));
mut('a string is emptied',rep('en',/(<string name="topic_delete">)[^<]*/,'$1'));
mut('the screen stops drawing a quoted string',m=>{m.src['SetupScreen.kt']=m.src['SetupScreen.kt'].replace(/R\.string\.vpn_try_again/g,'R.string.retry_action');});
mut('a label in a Do line is no longer drawn',m=>{for(const f of Object.keys(m.src))m.src[f]=m.src[f].replace(/R\.string\.reset_filters/g,'R.string.language');});
mut('Home title no longer the app name',m=>{m.src['HomeScreen.kt']=m.src['HomeScreen.kt'].replace('PageScaffold("YTFocus")','PageScaffold("Home")');});
mut('the English doc is edited by hand',rep('docEn',/Step 1 of 4/,'Step 2 of 4'));
mut('the Vietnamese doc loses a row',m=>{m.docVi=m.docVi.replace(/^\| 17 \|.*\n/m,'');});
mut('a doc names a lane',m=>{m.docEn+='\nlane/x\n';m.docEn=m.docEn;});
mut('A11Y.md loses the link',rep('a11y',/a11y-device-checks\.vi\.md/g,'x'));
console.log(fail?fail+' FAILED':'ALL GREEN ('+okc+' ok)');process.exit(fail?1:0);
