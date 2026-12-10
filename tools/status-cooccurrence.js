// Which Status-page rows can be active together, by exhaustive evaluation of the source rules, and the worst Tab order that follows.
// The rules are ported from the source and each is pinned to its source text below. Source model, no device. Usage: node tools/status-cooccurrence.js [--write docs/STATUS_COOCCURRENCE.md]
const fs=require('fs'),path=require('path');
const R=path.join(__dirname,'..'),A=path.join(R,'app/src/main/java/com/ytfocus/app/');
const strip=s=>s.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').filter(l=>!/^\s*(import|\/\/)/.test(l)).map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n');
const rd=p=>strip(fs.readFileSync(A+p,'utf8')),flat=s=>s.replace(/\s+/g,'');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const att=flat(rd('ui/HomeAttention.kt')),notice=flat(rd('ui/HomeNotice.kt')),bgs=flat(rd('vpn/BackgroundLimits.kt')),alw=flat(rd('vpn/AlwaysOn.kt')),notif=flat(rd('vpn/NotifNote.kt')),ca=flat(rd('proxy/CaHealth.kt')),evd=flat(rd('inject/InjectEvidence.kt'));
// pins: one per ported rule
ck('caNote: installed==false MISSING, null NONE, paused PAUSED, unknown UNKNOWN, days<=warn EXPIRING, else NONE',ca.includes('installed==false->CaNote.MISSINGinstalled==null->CaNote.NONEpaused->CaNote.PAUSEDdaysLeft==CA_DAYS_UNKNOWN->CaNote.UNKNOWNdaysLeft<=CA_WARN_DAYS->CaNote.EXPIRINGelse->CaNote.NONE'));
ck('lockdown line: lockdown && !running && (!armed || down >= AFTER)',alw.includes('lockdown&&!running&&(!watchdogArmed||consecutiveDown>=LockdownEscape.AFTER)'));
ck('notifications note: running && !enabled',notif.includes('funshow(enabled:Boolean,running:Boolean):Boolean=running&&!enabled'));
ck('background note: restricted && (running || armed) BATTERY; running && data saver DATA_SAVER; else NONE',bgs.includes('restricted&&(running||watchdogArmed)->Note.BATTERYrunning&&dataSaverStatus==DATA_SAVER_ENABLED->Note.DATA_SAVERelse->Note.NONE'));
ck('homeNotices: nothing past CA when not running; NO_PAGES=warn, CANARY, PRIVATE_DNS=STRICT, NOTIF_OFF, PAGES_FILTERED=!warn&&pages>0, PAGE_SKIPPED, DOH_BLOCKED, JSON_SKIPPED',notice.includes('if(!running)return@buildListif(warn)add(HomeNotice.NO_PAGES)if(canary)add(HomeNotice.CANARY)if(dns==PrivateDnsMode.STRICT)add(HomeNotice.PRIVATE_DNS)if(notifOff)add(HomeNotice.NOTIF_OFF)if(!warn&&pages>0)add(HomeNotice.PAGES_FILTERED)if(pageSkipped>0)add(HomeNotice.PAGE_SKIPPED)if(dohBlocked>0)add(HomeNotice.DOH_BLOCKED)if(skipped>0)add(HomeNotice.JSON_SKIPPED)'));
ck('evidence notes are empty when not running',evd.includes('if(!running)returnemptySet()'));
ck('attentionSet: ca MISSING/PAUSED/EXPIRING one item, lockdown, notices, proxy, ech, filters, bg',att.includes('CaNote.MISSING->add(Attn.CERT_MISSING);CaNote.PAUSED->add(Attn.CERT_UNTRUSTED);CaNote.EXPIRING->add(Attn.CERT_EXPIRING)')&&att.includes('if(lockdownOff)add(Attn.LOCKDOWN_OFF)')&&att.includes('if(proxy)add(Attn.PROXY)if(ech)add(Attn.ECH)if(filters)add(Attn.FILTERS_FAILED)')&&att.includes('BackgroundLimits.Note.BATTERY->add(Attn.BATTERY_LIMIT);BackgroundLimits.Note.DATA_SAVER->add(Attn.DATA_SAVER)'));
ck('status list order: tier (CERT_EXPIRING is tier 1 when expired), then declaration order',att.includes('Attn.values().filter{itinall}.sortedWith(compareBy({attnTier(it,certExpired)},{it.ordinal}))')&&att.includes('funattnTier(a:Attn,certExpired:Boolean):Int=if(a==Attn.CERT_EXPIRING&&certExpired)1elsea.tier'));
ck('fallback row: shown only when the list is empty and nothing to report is not yet true',att.includes('funstatusCertFallback(rows:List<Attn>,certInstalled:Boolean?):Boolean=rows.isEmpty()&&!statusNone(rows,certInstalled)'));
// enum order and tiers
const en=fs.readFileSync(A+'ui/HomeAttention.kt','utf8');const eb=en.slice(en.indexOf('enum class Attn'),en.indexOf('}',en.indexOf('enum class Attn')));
const ATT=[...eb.matchAll(/(\w+)\((\d)\)/g)].map((m,i)=>({a:m[1],tier:+m[2],o:i}));
// targets: the Status page row of docs/FOCUS_ORDER_TABLE.md (generated from the source)
const doc=fs.readFileSync(path.join(R,'docs/FOCUS_ORDER_TABLE.md'),'utf8');
const srow=doc.split('\n').find(l=>l.startsWith('| Status page |'));
const T=new Set([...srow.matchAll(/focusable only when (\w+) is active/g)].map(m=>m[1]));
ck('tappable items read from the generated focus table: '+[...T].join(', '),T.size===9&&['CERT_MISSING','CERT_UNTRUSTED','CERT_EXPIRING','LOCKDOWN_OFF','NO_PAGES','BATTERY_LIMIT','DATA_SAVER','NOTIF_OFF','FILTERS_FAILED'].every(x=>T.has(x)));
// evaluate
function items(s){const o=new Set();
 const caN=s.inst===false?'MISSING':s.inst===null?'NONE':s.paused?'PAUSED':s.days==='unknown'?'UNKNOWN':(s.days==='soon'||s.days==='expired')?'EXPIRING':'NONE';
 if(caN==='MISSING')o.add('CERT_MISSING');if(caN==='PAUSED')o.add('CERT_UNTRUSTED');if(caN==='EXPIRING')o.add('CERT_EXPIRING');
 if(s.lockdown&&!s.running&&(!s.armed||s.down))o.add('LOCKDOWN_OFF');
 if(s.running){if(s.warn)o.add('NO_PAGES');if(s.canary)o.add('CANARY');if(s.dns)o.add('PRIVATE_DNS');if(!s.notifOn)o.add('NOTIF_OFF');if(!s.warn&&s.pages)o.add('PAGES_FILTERED');if(s.pageSkipped)o.add('PAGE_SKIPPED');if(s.doh)o.add('DOH_BLOCKED');if(s.skipped)o.add('JSON_SKIPPED');}
 if(s.proxy)o.add('PROXY');if(s.ech)o.add('ECH');if(s.filters)o.add('FILTERS_FAILED');
 if(s.restricted&&(s.running||s.armed))o.add('BATTERY_LIMIT');else if(s.running&&s.ds)o.add('DATA_SAVER');
 return o;}
const B=[0,1];let total=0,maxT=0,maxRows=0,fallback=0,nonempty=0;const worst={};const pair={};const sig=new Set();let orderBad=0;
const canon=exp=>[...ATT].sort((x,y)=>((x.a==='CERT_EXPIRING'&&exp)?1:x.tier)-((y.a==='CERT_EXPIRING'&&exp)?1:y.tier)||x.o-y.o).map(x=>x.a).filter(a=>T.has(a));
const canonA=canon(true),canonB=canon(false);
const isSub=(sub,sup)=>{let j=0;for(const x of sub){while(j<sup.length&&sup[j]!==x)j++;if(j===sup.length)return false;j++;}return true;};
for(const running of B)for(const inst of [null,false,true])for(const paused of B)for(const days of ['unknown','expired','soon','far'])for(const lockdown of B)for(const armed of B)for(const down of B)
for(const notifOn of B)for(const warn of B)for(const pages of B)for(const canary of B)for(const skipped of B)for(const pageSkipped of B)for(const doh of B)for(const dns of B)for(const proxy of B)for(const ech of B)for(const restricted of B)for(const ds of B)for(const filters of B){
 total++;const s={running,inst,paused,days,lockdown,armed,down,notifOn,warn,pages,canary,skipped,pageSkipped,doh,dns,proxy,ech,restricted,ds,filters};
 const it=items(s);const tg=[...it].filter(a=>T.has(a));
 const exp=days==='expired'&&inst===true&&!paused;const list=ATT.filter(x=>it.has(x.a)).sort((x,y)=>((x.a==='CERT_EXPIRING'&&exp)?1:x.tier)-((y.a==='CERT_EXPIRING'&&exp)?1:y.tier)||x.o-y.o).map(x=>x.a);
 const tgo=list.filter(a=>T.has(a));
 if(list.length===0)fallback++;else nonempty++;
 sig.add(tgo.join(','));
 if(!isSub(tgo,exp?canonA:canonB))orderBad++;
 if(tgo.length>maxT){maxT=tgo.length;}
 const k=running?'running':'stopped';if(!worst[k]||tgo.length>worst[k].length)worst[k]=tgo;
 for(let i=0;i<tgo.length;i++)for(let j=i+1;j<tgo.length;j++)pair[tgo[i]+'+'+tgo[j]]=1;
}
const pairs=[];const TL=[...T];for(let i=0;i<TL.length;i++)for(let j=i+1;j<TL.length;j++){const a=TL[i],b=TL[j];if(!pair[a+'+'+b]&&!pair[b+'+'+a])pairs.push(a+' + '+b);}
console.log('input combinations evaluated:',total);
ck('exhaustive run covered 18 booleans x 3 x 4 = '+(2**18*12)+' states',total===2**18*12);
ck('the Tab order of every combination is a subsequence of one fixed order (certificate expired: '+canonA.join(' > ')+'; not expired: '+canonB.join(' > ')+')',orderBad===0);
ck('worst case: '+maxT+' tappable rows on the page (plus the Back box)',maxT>=1);
const names=[...T];
const md='# Status page: which rows can show together\n\nGenerated by `node tools/status-cooccurrence.js --write docs/STATUS_COOCCURRENCE.md`. The rules are ported from the source and pinned to it; the run evaluates every combination of '+total.toLocaleString('en')+' input states (running, certificate state, expiry, lockdown, watchdog, notifications, evidence counters, Private DNS, background limits, filter list). Source model: no device was used.\n\n'
+'Tappable rows (Tab stops besides Back): '+names.join(', ')+'.\n\n'
+'| | result |\n|---|---|\n| most tappable rows at once | '+maxT+' (plus the Back box; the fallback certificate row never shows next to a listed row, it needs an empty list) |\n| worst case with the filter running | '+worst.running.join(', ')+' |\n| worst case with the filter stopped | '+worst.stopped.join(', ')+' |\n| distinct Tab sequences | '+sig.size+' |\n| states with an empty list (fallback certificate row shown instead) | '+fallback.toLocaleString('en')+' of '+total.toLocaleString('en')+' |\n| order | every sequence is a subsequence of '+canonB.join(' > ')+' (certificate not expired) or '+canonA.join(' > ')+' (expired) |\n\n'
+'Pairs that never show together:\n\n'+pairs.map(p=>'- '+p).join('\n')+'\n\nWhy: only one certificate item exists at a time (missing, untrusted or expiring); the lockdown row needs the filter stopped, while the no-pages row, the notifications row and the data saver row need it running; battery and data saver are one note.\n';
if(process.argv.includes('--write'))fs.writeFileSync(process.argv[process.argv.indexOf('--write')+1],md);else console.log(md);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
