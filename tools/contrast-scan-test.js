// contrast-scan: every colour pair the app draws meets its WCAG minimum in the light and the night theme (tools/contrast-scan.py --check; text 4.5:1, non-text parts 3:1).
const {spawnSync}=require('child_process'),path=require('path');
const R=path.join(__dirname,'..');
const r=spawnSync('python3',['tools/contrast-scan.py','--check'],{cwd:R,encoding:'utf8'});
const out=(r.stdout||'')+(r.stderr||'');
let fail=0;
for(const l of out.split('\n'))if(l.startsWith('LOW')){fail++;console.log('FAIL '+l);}
if(r.status!==0&&!fail){fail++;console.log('FAIL contrast-scan.py exited '+r.status+': '+out.slice(0,300));}
if(!/== values-night/.test(out)){fail++;console.log('FAIL the night theme was not scanned');}
for(const k of ['pressed: ink text on pressed sheet','disabled: quiet note at 50 % on page'])if(out.split(k).length-1<2){fail++;console.log('FAIL state not scanned in both themes: '+k);}
if(!fail)console.log('ok '+out.split('\n').filter(l=>/^ok/.test(l)).length+' pairs meet their minimum (light and night)');
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
