// Pins numbers that two or more docs state for the same thing (README, RISKS, KNOWN_LIMITS, RELEASE_NOTES_1.39, NOTIFICATIONS, DOZE_PATHS, RESTART_PATHS, PERF_GATES). Run from repo root. Text only.
const fs=require('fs');const rd=f=>fs.readFileSync(f,'utf8');let f=0,ok=0;
const need=(n,file,s)=>{if(rd(file).includes(s))ok++;else{f++;console.log('FAIL '+n+': '+file+' lacks "'+s+'"');}};
const group=(n,pairs)=>pairs.forEach(([file,s])=>need(n,file,s));
group('inject-perf budget 40 ms (init + sweep)',[['docs/PERF_GATES.md','init + sweep under 40 x calib ms'],['docs/RELEASE_NOTES_1.39.md','under a 40 ms budget'],['docs/RELEASE_NOTES_1.39.vi.md','ngân sách 40 ms']]);
group('first crash restart 3 s',[['docs/RISKS.md','after 3 s the first time'],['docs/RESTART_PATHS.md','3 s for the first crash'],['docs/DOZE_PATHS.md','3 s after a crash'],['docs/RELEASE_NOTES_1.39.md','first restart after 3 s'],['docs/NOTIFICATIONS.md','fixed 3 s']]);
group('boot restart 20 s',[['docs/GUIDE.md','about 20 seconds later'],['docs/RISKS.md','retried after 20 s'],['docs/DOZE_PATHS.md','20 s after boot'],['docs/RESTART_PATHS.md','20 s']]);
group('lockdown tick 60 s',[['docs/RISKS.md','stays at 60 s while lockdown is on'],['docs/KNOWN_LIMITS.md','every 60 seconds'],['docs/RELEASE_NOTES_1.39.md','60 s in lockdown']]);
group('crash back-off tops at 10 minutes',[['docs/RELEASE_NOTES_1.39.md','1, 2, 4, 8, 10 minutes'],['docs/RESTART_PATHS.md','10 minutes'],['docs/RISKS.md','10 minutes'],['docs/GUIDE.md','10 minutes']]);
group('filter list check 24 h, 1 hour after failure',[['docs/GUIDE.md','every 24 hours'],['docs/RISKS.md','every 24 hours']]);
group('body caps 6 MiB HTML / 4 MiB JSON / 16 MiB chunked',[['docs/GUIDE.md','16 MiB'],['docs/KNOWN_LIMITS.md','16 MiB'],['docs/GUIDE.md','6 MiB'],['docs/KNOWN_LIMITS.md','4 MiB']]);
group('low heap: 128 MiB => 64 TCP connections, 175 MiB threshold',[['docs/RISKS.md','128 MiB at most 64 TCP connections'],['docs/KNOWN_LIMITS.md','at most 64 TCP connections'],['docs/RISKS.md','175 MiB'],['docs/KNOWN_LIMITS.md','175 MiB']]);
group('write stalls 120/60/300/30 s',[['docs/GUIDE.md','120 seconds toward the browser'],['docs/RELEASE_NOTES_1.39.md','60 s'],['docs/RELEASE_NOTES_1.39.md','300 s'],['docs/RELEASE_NOTES_1.39.md','120 s']]);
group('Undo 5 s',[['docs/GUIDE.md','Undo for 5 seconds'],['docs/KNOWN_LIMITS.md','Undo lasts 5 seconds']]);
console.log((f?'FAILED ':'PASSED ')+ok+' ok, '+f+' fail');process.exit(f?1:0);
