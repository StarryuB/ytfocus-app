// Executability pins for docs/RC_CHECKLIST.md(.vi), RIG_RUNBOOK.md, device-checks.md, A11Y.md: every tools/... and docs/... path they name exists (only checked when the tree is a full checkout), quoted app strings exist in strings.xml, and A6 does not tell a human to run `run-as` on a release APK without a caveat.
// Run from repo root: node tools/checklist-exec-test.js. Text only.
const fs=require('fs');const rd=f=>fs.readFileSync(f,'utf8');let f=0,ok=0,skip=0;const chk=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const docs=['docs/RC_CHECKLIST.md','docs/RC_CHECKLIST.vi.md','docs/RIG_RUNBOOK.md','docs/device-checks.md','docs/A11Y.md'];
const full=fs.existsSync('app/build.gradle.kts')&&fs.existsSync('RELEASING.md');
const paths=new Set();for(const d of docs)for(const m of rd(d).matchAll(/(?:tools|docs|filters)\/[A-Za-z0-9_.\/-]+\.(?:json|kts|sh|py|js|md|txt|kt)(?![A-Za-z])/g))paths.add(m[0]);
for(const p of paths){if(fs.existsSync(p))ok++;else if(full)chk('path exists '+p,false);else skip++;}
if(!full)console.log('NOTE partial tree: '+skip+' named paths not in this checkout (not checked, not a pass)');
const xml=rd('app/src/main/res/values/strings.xml');const has=s=>xml.includes(s);
const rc=rd('docs/RC_CHECKLIST.md');
chk('"Filter is on" / "Filter is off" are the spoken strings',has('>Filter is on<')&&has('>Filter is off<')&&rc.includes('"Filter is on"')&&rc.includes('"Filter is off"'));
chk('"VPN permission denied" string',has('>VPN permission denied<')&&rc.includes('"VPN permission denied"'));
chk('keyword note text equals kw_truncated with 2000 and 200',has('Only the first %1$d lines or 256 KiB are kept, %2$d characters each. The rest is cut when saved.')&&rc.includes('Only the first 2000 lines or 256 KiB are kept, 200 characters each. The rest is cut when saved.')&&/MAX_LINES = 2000/.test(rd('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt'))&&/MAX_LINE_CHARS = 200/.test(rd('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt')));
chk('Undo shows 5 s as in checklist',/WINDOW_MS = 5_?000/.test(rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'))&&rc.includes('Wait 5 seconds: the button goes away'));
chk('A6 service back within 90 s rests on the 60 s lockdown tick',/60 s restart timer/.test(rc)&&/[Ll]ockdown/.test(rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt')));
for(const [d,re] of [['docs/RC_CHECKLIST.md',/debuggable build/],['docs/RC_CHECKLIST.vi.md',/debuggable/]]){const a6=rd(d).split('\n').find(l=>/A6 /.test(l)&&/run-as/.test(l));chk(d+' A6 says run-as is for a debuggable build only (release APK needs root or not checkable)',!!a6&&re.test(a6)&&/root/.test(a6));}
/* interpreter pin: in RELEASING.md and the RC checklists, `python3 X`, `node X`, `bash X` must name a file of that kind (a .js model run with python3 fails), and a bare run-full-tests.sh must carry its tools/ path */
const interp={python3:'.py',node:'.js',bash:'.sh'};
for(const d of ['RELEASING.md','docs/RC_CHECKLIST.md','docs/RC_CHECKLIST.vi.md']){const tx=rd(d);
  for(const m of tx.matchAll(/`((?:[A-Z_]+=\S+ )?)(python3|node|bash) (\S+)/g)){const x=m[3].replace(/[`,.;:)]+$/,'');if(x.endsWith(interp[m[2]]))ok++;else if(/^[\w.\/-]+\.(py|js|sh)$/.test(x))chk(d+' interpreter '+m[2]+' for '+x,false,'wants '+interp[m[2]]);}
  for(const m of tx.matchAll(/(^|[^\/\w-])run-full-tests\.sh/g)){chk(d+' bare run-full-tests.sh (use tools/run-full-tests.sh)',false);}
  for(const m of tx.matchAll(/(?:^|[^\w\/.-])((?:tools|docs|filters)\/[A-Za-z0-9_.\/-]+\.(?:json|kts|sh|py|js|md|txt|kt))(?![A-Za-z])/g)){if(fs.existsSync(m[1]))ok++;else if(full)chk(d+' path exists '+m[1],false);}}
console.log((f?'FAILED ':'PASSED ')+ok+' ok, '+f+' fail, '+skip+' skipped (partial tree)');process.exit(f?1:0);
