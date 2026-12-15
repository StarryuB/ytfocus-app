// watchdog-state-table: docs/WATCHDOG_STATE_TABLE.md names real symbols and the delays it states match the sources.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const src=walk(path.join(R,'app/src/main/java')).filter(f=>f.endsWith('.kt')).map(f=>fs.readFileSync(f,'utf8')).join('\n')+rd('app/src/main/AndroidManifest.xml');
const doc=rd('docs/WATCHDOG_STATE_TABLE.md');
const toks=[...new Set([...doc.matchAll(/`([^`]+)`/g)].map(m=>m[1]))];
let n=0;
for(const t of toks){
  const id=t.replace(/\(.*$/,'').trim();
  if(!/^[A-Za-z_][A-Za-z0-9_.]*$/.test(id))continue;
  if(!(/[a-z][A-Z]/.test(id)||/_/.test(id)||/^[A-Z][a-z]+\.[A-Za-z]/.test(id)||/^[A-Z][A-Za-z]+[A-Z]/.test(id)))continue;
  const last=id.split('.').pop();n++;
  ck('symbol '+id,src.includes(last));
}
ck('checked at least 25 symbols',n>=25);
const num=(re)=>{const m=src.match(re);return m&&m[1].replace(/_/g,'');};
ck('RESTART_MS 3000',num(/const val RESTART_MS = ([0-9_]+)L/)==='3000');
ck('SOON_MS 5000',num(/const val SOON_MS = ([0-9_]+)L/)==='5000');
ck('BOOT_RESTART_MS 20000',num(/const val BOOT_RESTART_MS = ([0-9_]+)L/)==='20000');
ck('INTERVAL_MS 60000',(rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt').match(/const val INTERVAL_MS = ([0-9_]+)L/)||[])[1]==='60_000'||num(/const val INTERVAL_MS = ([0-9_]+)L/)==='60000');
ck('RUNNING_MS is 5 min',/const val RUNNING_MS = 5 \* 60_000L/.test(src));
ck('back-off cap is 10 min',/const val MAX_MS = 10 \* 60_000L/.test(src));
const flat=s=>s.replace(/\s+/g,'');
const w=flat(rd('app/src/main/java/com/ytfocus/app/vpn/Watchdog.kt'));
ck('boot: no delay when not armed',flat('fun bootRestartDelayMs(armed: Boolean): Long? = if (armed) BOOT_RESTART_MS else null')&&w.includes(flat('fun bootRestartDelayMs(armed: Boolean): Long? = if (armed) BOOT_RESTART_MS else null')));
ck('app open: null when running',w.includes(flat('fun rearmDelayMs(armed: Boolean, running: Boolean): Long? = if (running) null else bootRestartDelayMs(armed)')));
ck('task removed: only running, not stopped, armed',w.includes(flat('if (running && !stopRequested && armed) SOON_MS else null')));
ck('tick returns first when there is nothing to want and nothing armed',w.includes(flat('if (!Watchdog.isArmed(ctx) && !Watchdog.wantsOn(ctx)) return')));
ck('the consent probe keeps the users choice apart from the alarm',w.includes(flat('fun wantsOn(ctx: Context): Boolean'))&&w.includes(flat('fun disarm(ctx: Context, keepWantsOn: Boolean = false)')));
ck('boot and update reset the down count',(w.match(/Watchdog\.resetDown\(ctx\)/g)||[]).length>=3);
ck('doc states 80 cells and the table has 16 event rows',/80 cells/.test(doc)&&(doc.split('## Table')[1].split('## Pairs')[0].match(/^\| [A-Z][^|]*\|/gm)||[]).length-1===16);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
