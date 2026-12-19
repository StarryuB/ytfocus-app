// Pins numbers in docs/RISKS.md, ALTERNATIVES.md, BROWSERS.md and A11Y.md to the code. Also lists file:line refs whose symbol is not on the named line (+-1): printed as NOTE, not FAIL (doc-line-refs --fix owns that).
// Run from repo root: node tools/risks-a11y-claims-test.js. Text only.
const fs=require('fs'),path=require('path');const rd=f=>fs.readFileSync(f,'utf8');const J='app/src/main/java/com/ytfocus/app/';let f=0,ok=0;const chk=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const n=(file,re)=>{const m=rd(J+file).match(re);return m?Number(m[1].replace(/_/g,'')):null;};
const risks=rd('docs/RISKS.md'),kl=rd('docs/KNOWN_LIMITS.md'),a11y=rd('docs/A11Y.md'),br=rd('docs/BROWSERS.md');
chk('CA valid 730 days',n('proxy/Certs.kt',/CA_VALIDITY_MS = (\d+)L \* 24/)===730&&risks.includes('valid for 730 days'));
chk('cert note 30 days before the end',n('proxy/CaHealth.kt',/CA_WARN_DAYS = (\d+)/)===30&&risks.includes('30 days before the end'));
chk('MITM fail policy: 5 min window, 5 min first pass-through, x2 to 60',n('proxy/MitmFailPolicy.kt',/windowMs: Long = (\d+) \* 60_000/)===5&&/minOf\(tunnelMs shl minOf\(n, 4\), 12 \* tunnelMs\)/.test(rd(J+'proxy/MitmFailPolicy.kt'))&&risks.includes('3 failures in 5 minutes')&&risks.includes('5 minutes, then 10, 20, 40 and 60 minutes'));
chk('CA load retries: 6 then disarm',n('vpn/StartGate.kt',/MAX_RETRIES = (\d+)/)===6&&/retried up to 6 times/.test(risks));
chk('start misses closer than 5 min count once',n('vpn/StartGate.kt',/MIN_GAP_MS = ([\d_]+)L/)===300000&&/closer than 5 minutes count once/.test(risks));
chk('filter list: every 24 h, 1 h after a failed try',n('inject/FilterList.kt',/INTERVAL_MS = (\d+)L \* 60/)===24*60*60*1000/60/1000*0+24&&n('inject/FilterList.kt',/OFFLINE_RETRY_MS = (\d+)L \* 60/)===60&&/every 24 hours/.test(risks));
chk('crash restart 3 s, boot 20 s, back-off cap 10 min',n('vpn/RebuildGate.kt',/RESTART_MS = ([\d_]+)L/)===3000&&n('vpn/Watchdog.kt',/BOOT_RESTART_MS = ([\d_]+)L/)===20000&&n('vpn/Watchdog.kt',/const val MAX_MS = (\d+) \* 60_000L/)===10);
const hc=rd(J+'proxy/../vpn/TcpBridge.kt');chk('low heap TCP flows: 256 max, 64 at 128 MiB, 32 at 96 MiB',/MAX_FLOWS = 256/.test(hc)&&/\(MAX_FLOWS - 3 \* \(MAX_FLOWS - \(heap shr 20\)\) \/ 2\)\.coerceIn\(32L/.test(hc)&&risks.includes('at 128 MiB at most 64 TCP')&&kl.includes('at 96 MiB: 32 connections'));
// rewrite cap threshold: HTML (8+1) x 6 MiB + 16 MiB tail must fit in 40% of the heap => 175 MiB
chk('175 MiB threshold = (9 x 6 + 16) / 0.4',Math.round((9*6+16)/0.4)===175&&n('proxy/Http1.kt',/MAX_REWRITE = (\d+) \* 1024/)===6&&risks.includes('about 175 MiB'));
chk('A11Y: Entry value lines = 2, widthIn max 140 dp',/lines = 2[^\n]*widthIn\(max = 140\.dp\)/.test(rd(J+'ui/HexAtoms.kt'))&&a11y.includes('widthIn max 140 dp'));
chk('A11Y: page column 520 dp',/widthIn\(max = 520\.dp\)/.test(rd(J+'ui/Page.kt'))&&a11y.includes('520 dp'));
chk('A11Y: switch 38 x 23 dp, check icon 16 dp, back icon 24 dp in a 48 dp box',/size\(38\.dp, 23\.dp\)/.test(rd(J+'ui/HexAtoms.kt'))&&/size\(16\.dp\)/.test(rd(J+'ui/HomeScreen.kt'))&&/size\(48\.dp\)[\s\S]{0,400}size\(24\.dp\)/.test(rd(J+'ui/Page.kt'))&&a11y.includes('switch graphic 38 x 23 dp'));
chk('A11Y: text fields maxLines 6 (topic), 12 (keywords)',/if \(singleLine\) 1 else 6/.test(rd(J+'ui/TopicsUi.kt'))&&/maxLines = 12/.test(rd(J+'ui/HomeScreen.kt'))&&a11y.includes('6 topic fields, 12 keyword box'));
chk('A11Y: saved text capped at 50000 chars',n('ui/SavedText.kt',/SAVED_TEXT_MAX_CHARS = ([\d_]+)/)===50000&&a11y.includes('Above 50000 chars nothing is saved'));
const sites=(rd(J+'ui/HexAtoms.kt').match(/\.(clickable|toggleable)\(/g)||[]).length+(rd(J+'ui/HomeScreen.kt').match(/\.(clickable|toggleable)\(/g)||[]).length+(rd(J+'ui/Page.kt').match(/\.(clickable|toggleable)\(/g)||[]).length;
chk('A11Y: 6 clickable/toggleable sites',sites===6&&a11y.includes('(6 sites)'),'found '+sites);
chk('A11Y: values and values-night have 8 colors each',['values','values-night'].every(d=>(rd('app/src/main/res/'+d+'/colors.xml').match(/<color name/g)||[]).length===8)&&a11y.includes('same 8 names'));
chk('A11Y: Undo 5 s windows',/WINDOW_MS = 5_?000/.test(rd(J+'ui/TopicsUi.kt'))&&a11y.includes('two 5 s Undo windows'));
chk('ALTERNATIVES: 400 ms backstop in the page script',/setTimeout\(flushDirty, 400\)/.test(rd('app/src/main/assets/injection.js'))&&rd('docs/ALTERNATIVES.md').includes('400 ms backstop'));
const man=rd('app/src/main/AndroidManifest.xml'),pk=['com.android.chrome','com.chrome.beta','com.chrome.dev','com.chrome.canary','org.cromite.cromite','com.brave.browser','com.microsoft.emmx','com.vivaldi.browser','com.sec.android.app.sbrowser','com.opera.browser','org.mozilla.firefox','org.mozilla.firefox_beta','org.mozilla.fenix'];
chk('BROWSERS: ALLOWED = the 13 catalog packages, equal to manifest queries',rd(J+'vpn/Browsers.kt').includes('val ALLOWED: List<String> = CATALOG.map { it.pkg }')&&[...rd(J+'vpn/Browsers.kt').matchAll(/Browser\("([a-z0-9._]+)"/g)].map(m=>m[1]).join()===pk.join()&&pk.every(p=>man.includes('<package android:name="'+p+'"'))&&br.includes('(Chrome stable, Beta, Dev, Canary, Cromite, Brave, Edge, Vivaldi, Samsung Internet, Opera, Firefox stable, Beta, Nightly)'));
const idx={};(function w(d){for(const e of fs.readdirSync(d,{withFileTypes:true})){const p=d+'/'+e.name;if(e.isDirectory())w(p);else if(/\.(kt|js|xml)$/.test(e.name))idx[e.name]=p;}})('app/src');
// Refs in RISKS.md that a human fixed by hand: the symbol must exist in the named file, and the doc line number must be within REF_TOL lines of a line that really holds the symbol (read from the code now, so doc-line-refs --fix keeps this green). Default REF_TOL=0.
const TOL=Number(process.env.REF_TOL||0);
const watch=[['Watchdog.kt','RUNNING_MS',/const val RUNNING_MS\b/],['Watchdog.kt','plan',/fun plan\(/],['Watchdog.kt','MAX_MS',/const val MAX_MS\b/],['Watchdog.kt','INTERVAL_MS',/const val INTERVAL_MS\b/],['YtVpnService.kt','StopAlert.showIpv6Only',/StopAlert\.showIpv6Only/],['WatchdogRestart.kt','showIpv6Only',/fun showIpv6Only\b/]];
for(const [file,sym,re] of watch){
  const real=idx[file]?rd(idx[file]).split('\n').map((l,i)=>re.test(l)?i+1:0).filter(Boolean):[];
  chk('symbol '+sym+' exists in '+file,real.length>0);
  const refs=[...risks.matchAll(new RegExp(file.replace('.','\\.')+':(\\d+) \\('+sym.replace(/\./g,'\\.')+'\\)','g'))].map(m=>+m[1]);
  chk('RISKS.md names '+file+' ('+sym+')',refs.length>0);
  for(const r of refs)chk('RISKS ref '+file+':'+r+' ('+sym+') is within '+TOL+' of a real line '+real.join('/'),real.some(l=>Math.abs(l-r)<=TOL));
}
// file:line refs (NOTE only)
let drift=0,refs=0;for(const d of ['docs/RISKS.md','docs/ALTERNATIVES.md','docs/BROWSERS.md','docs/A11Y.md'])rd(d).split('\n').forEach((l,i)=>{for(const m of l.matchAll(/([A-Za-z0-9_]+\.(?:kt|js|xml)):(\d+)(?: \(([^)]*)\))?/g)){if(!idx[m[1]]||!m[3])continue;refs++;const src=rd(idx[m[1]]).split('\n'),ln=+m[2];const toks=(m[3].match(/[A-Za-z_]\w{2,}/g)||[]);const w=src.slice(Math.max(0,ln-2),ln+1).join(' ');if(!toks.some(t=>w.includes(t))){drift++;console.log('NOTE ref drift '+d+':'+(i+1)+' '+m[1]+':'+ln+' ('+m[3]+')');}}});
console.log('refs with a symbol: '+refs+', drifted: '+drift+' (NOTE only)');
console.log((f?'FAILED ':'PASSED ')+ok+' ok, '+f+' fail');process.exit(f?1:0);
