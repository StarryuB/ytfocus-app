// settings-guards: source-scanning JVM tests must not pass on an empty scan. (1) No raw-string regex with doubled backslashes (matches nothing or does not compile).
// (2) Each scan-style guard asserts it scanned something ("scan broken"). (3) The things those scans look at exist in the main sources today.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const T=path.join(R,'app/src/test/java');const M=path.join(R,'app/src/main');
const tests=walk(T).filter(f=>f.endsWith('.kt'));
for(const f of tests){fs.readFileSync(f,'utf8').split('\n').forEach((l,i)=>{if(/"""[^"]*\\\\/.test(l))ck('doubled backslash in raw string '+path.relative(R,f)+':'+(i+1),false);});}
/* 2026-12-19: warn is no longer a palette role, so the two warn-only guard tests (HexStatesGuardTest.warnNeverOnInk,
   HexNotColorOnlyTest.warnColourOnlyStylesText) left with it; their scan-broken floors drop with them (2 -> 1, 1 -> 0). */
const need={'HexSpacingGuardTest':1,'HexPaletteCoverageTest':2,'HexStatesGuardTest':1,'HexA11yStateTest':2,'HexNotColorOnlyTest':0,'HexReviewTest':1,'A11yAuditTest':2,'LiveRegionCoverageTest':2,'TextFieldRulesTest':1,'LinesAtLargeFontTest':2,'HexTokenFloorsTest':1};
for(const [n,c] of Object.entries(need)){const f=tests.find(x=>path.basename(x)===n+'.kt');const t=f?fs.readFileSync(f,'utf8'):'';ck(n+' has '+c+' "scan broken" assertion(s)',(t.match(/scan broken/g)||[]).length>=c);}
const ui=walk(path.join(M,'java/com/ytfocus/app/ui')).filter(f=>f.endsWith('.kt'));const lines=f=>fs.readFileSync(f,'utf8').split('\n');
const cnt=(re,files)=>files.reduce((a,f)=>a+lines(f).filter(l=>re.test(l)).length,0);
ck('the warn token is gone: ui draws no R.color.warn',cnt(/R\.color\.warn/,ui)===0);
ck('ui has clickable/toggleable lines',cnt(/\.(clickable|toggleable)\(/,ui)>0);
ck('ui has .height(N.dp) lines',cnt(/\.height\(\d+\.dp\)/,ui)>0);
ck('ui has BasicTextField',cnt(/BasicTextField\(/,ui)>0);
const sx=fs.readFileSync(path.join(M,'res/values/strings.xml'),'utf8');
ck('strings t_ keys',(sx.match(/<string name="t_/g)||[]).length>0);ck('strings home_ keys',(sx.match(/<string name="home_/g)||[]).length>0);

/* (4) the two scans that were empty: finite-lines Labels with a string key (paren-balanced scan, not a one-line regex) and the real call sites of the lockdown note (AttentionRow inside a liveRegion Card) */
const tf=n=>fs.readFileSync(tests.find(x=>path.basename(x)===n+'.kt'),'utf8');
const lal=tf('LinesAtLargeFontTest');
ck('LinesAtLargeFontTest: old one-line Label regex is gone',!lal.includes('Label\\(\\s*stringResource'));
ck('LinesAtLargeFontTest: finite labels are found with a paren-balanced scan',lal.includes('labelCall(')&&lal.includes('no Label with a string key found (scan broken)')&&lal.includes('scanned > 0'));
const lrc=tf('LiveRegionCoverageTest');
ck('LiveRegionCoverageTest: no dead alwaysOnNote( key',!/^\s*"alwaysOnNote\(",/m.test(lrc));
ck('LiveRegionCoverageTest: checks AttentionRow call sites',lrc.includes('attentionRowsAreInsideLiveRegionCards')&&lrc.includes('AttentionRow('));
const callAt=(s,at)=>{let d=0;for(let j=at+5;j<s.length;j++){if(s[j]==='(')d++;else if(s[j]===')'){d--;if(d===0)return s.slice(at,j+1);}}return null;};
let fin=0;for(const f of ui){const s=fs.readFileSync(f,'utf8');let at=s.indexOf('Label(');while(at>=0){const pv=at?s[at-1]:' ';if(!(/[A-Za-z0-9_]/.test(pv)||s.slice(Math.max(0,at-4),at)==='fun ')){const c=callAt(s,at)||'';if(/R\.string\.\w+/.test(c))fin++;}at=s.indexOf('Label(',at+5);}}
ck('ui has Labels with a string key (scan found '+fin+'); finite lines = N may be 0 now: string Labels are unbounded (lines = Int.MAX_VALUE) and LinesAtLargeFontTest still checks any finite one',fin>0);
const liveWrap=ui.some(f=>{const s=fs.readFileSync(f,'utf8'),i=s.indexOf('fun AttentionLive(');return i>=0&&s.slice(i,i+500).includes('liveRegion = LiveRegionMode.Polite');});ck('AttentionLive wrapper sets a polite liveRegion',liveWrap);
let rows=0,rowsOk=0;for(const f of ui){const L=lines(f);L.forEach((l,i)=>{if(l.includes('AttentionRow(')&&!l.includes('fun AttentionRow(')){rows++;if(L.slice(Math.max(0,i-5),i+1).join('\n').includes('liveRegion')||(liveWrap&&l.includes('AttentionLive')))rowsOk++;}});}
ck('AttentionRow call sites >= 2 and every one inside a liveRegion Card ('+rowsOk+'/'+rows+')',rows>=2&&rowsOk===rows);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
