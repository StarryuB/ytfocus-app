// a11y-screen-titles: every screen has a heading title as its first node, and a screen change is announced (paneTitle). Source model; no TalkBack run.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const ui=path.join(root,'app/src/main/java/com/ytfocus/app/ui'),res=path.join(root,'app/src/main/res');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const pg=rd('Page.kt');
const scaffold=pg.slice(pg.indexOf('fun PageScaffold'),pg.indexOf('/** Muted 14 sp caption'));
// titles
// titles: read each call's argument list to its own closing paren, so a lambda argument (or its comment) cannot hide a screen
const argList=(s,i)=>{let d=1,j=i,q=null;while(j<s.length&&d>0){const c=s[j];if(q){if(c==='\\'){j+=2;continue;}if(c===q)q=null;j++;continue;}if(c==='"'||c==="'"){q=c;j++;continue;}if(c==='/'&&s[j+1]==='/'){const k=s.indexOf('\n',j);j=k<0?s.length:k+1;continue;}if(c==='(')d++;else if(c===')'){d--;if(d===0)return {t:s.slice(i,j),end:j};}j++;}return null;};
const calls=[];for(const f of files){const s=rd(f);const re=/PageScaffold\(/g;let m;while((m=re.exec(s))){if(/fun\s+$/.test(s.slice(Math.max(0,m.index-8),m.index)))continue;const a=argList(s,m.index+m[0].length);if(!a)continue;calls.push({f,t:a.t});re.lastIndex=a.end;}}
ck('PageScaffold call sites: '+calls.length+' (15)',calls.length===15);
ck('every PageScaffold call passes a title as its first argument (a screen cannot drop its heading)',calls.every(c=>/^\s*(stringResource\(|")/.test(c.t)));
const strs=['values','values-vi'].map(d=>fs.readFileSync(path.join(res,d,'strings.xml'),'utf8'));
const keys=new Set();for(const c of calls){const m=/R\.string\.(\w+)/.exec(c.t);if(m)keys.add(m[1]);}
for(const k of ['setup_t1','setup_t2','setup_t3','setup_t4','setup_t5'])keys.add(k);
for(const k of keys)ck('title string '+k+' non-empty in EN and VI',strs.every(s=>new RegExp('<string name="'+k+'">[^<]+</string>').test(s)));
ck('Home title is the app name literal "YTFocus" (same as the launcher label)',calls.some(c=>c.f==='HomeScreen.kt'&&/^"YTFocus"/.test(c.t)));
ck('Setup draws the per-step title (titleRes), one title per screen 1..3 (screen 1 asks for notifications or, once they are allowed, for the battery exemption)',/val titleRes = when \(step\) \{/.test(rd('SetupScreen.kt'))&&/SetupFlow\.NOTIF -> if \(needNotif\) R\.string\.setup_t1 else R\.string\.setup_t4/.test(rd('SetupScreen.kt')));
// heading and order
ck('title Label is a heading',/Label\(title, size = HexTokens\.TitleSp[\s\S]{0,400}heading\(\)/.test(scaffold));
ck('heading comes before content(): title row first, then content()',scaffold.indexOf('heading()')>0&&scaffold.indexOf('heading()')<scaffold.indexOf('content()'));
ck('exactly 2 heading sites (title, Section caption); Section captions are after the title',(files.map(rd).join('\n').match(/\bheading\(\)/g)||[]).length===2);
// announcement on screen change
ck('PageScaffold root sets paneTitle = title (TalkBack announces the new screen)',/semantics \{ paneTitle = title \}/.test(scaffold));
ck('paneTitle imported',/import androidx\.compose\.ui\.semantics\.paneTitle/.test(pg));
ck('no second announcement mechanism for titles (no announceForAccessibility of a title)',!/announceForAccessibility\(title/.test(files.map(rd).join('\n')));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
