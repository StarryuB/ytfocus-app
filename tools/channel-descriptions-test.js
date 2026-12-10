// channel-descriptions: the 3 notification channels (running, alerts, notices) each carry a short description, EN and VI, shown only in Android's notification settings. Source model; no device, no settings screen run.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','app/src/main');
const rd=p=>fs.readFileSync(path.join(root,p),'utf8');
const code=s=>s.replace(/\/\*[\s\S]*?\*\//g,m=>m.replace(/[^\n]/g,' ')).split('\n').map(l=>/^\s*(import|\/\/|\*)/.test(l)?'':l.replace(/\s\/\/.*$/,'')).join('\n');
const J='java/com/ytfocus/app/vpn/';
const svc=code(rd(J+'YtVpnService.kt')),wd=code(rd(J+'WatchdogRestart.kt'));
const parse=x=>{const o={};for(const m of x.matchAll(/<string\s+name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g))o[m[1]]=m[2];return o;};
const en=parse(rd('res/values/strings.xml')),vi=parse(rd('res/values-vi/strings.xml'));
let fail=0,n=0;const ck=(m,ok,extra)=>{n++;if(!ok){fail++;console.log('FAIL',m,extra||'');}else console.log('ok',m);};
const keys=['notif_channel_running_desc','notif_channel_alerts_desc','notif_channel_info_desc'];
ck('the 3 description strings exist in English and Vietnamese, non-empty',keys.every(k=>en[k]&&vi[k]&&en[k].trim()&&vi[k].trim()),keys.filter(k=>!(en[k]&&vi[k])).join(','));
ck('English differs from Vietnamese in each',keys.every(k=>en[k]!==vi[k]));
ck('no placeholder in any description',keys.every(k=>!/%\d*\$?[sd]|\{\w+\}/.test((en[k]||'')+(vi[k]||''))));
ck('each description is short: 100 characters or less in both languages',keys.every(k=>en[k]&&vi[k]&&en[k].length<=100&&vi[k].length<=100));
ck('each Vietnamese description is written with accents',keys.every(k=>vi[k]&&/[à-ỹ]/i.test(vi[k])));
ck('no description mentions keywords, topics or channels (nothing private can show in Android settings)',keys.every(k=>!/keyword|topic|từ khóa|chủ đề/i.test((en[k]||'')+(vi[k]||''))));
// every channel is built with a description from the right key
const sites=[];
for(const [f,s] of [['YtVpnService.kt',svc],['WatchdogRestart.kt',wd]])for(const m of s.matchAll(/NotificationChannel\(([^,]+),\s*c\.getString\(R\.string\.(notif_channel_\w+)\)/g)){const after=s.slice(m.index,m.index+420);const d=after.match(/description\s*=\s*c\.getString\(R\.string\.(\w+)\)/);sites.push({f,name:m[2],desc:d&&d[1]});}
ck('5 channel construction sites found (running, alerts, notices in the service; notices and alerts in the shared post)',sites.length===5,sites.map(s=>s.f+':'+s.name).join(' '));
ck('every construction site sets description from the matching string',sites.every(s=>s.desc===s.name+'_desc'),sites.filter(s=>s.desc!==s.name+'_desc').map(s=>s.f+':'+s.name+'->'+s.desc).join(' '));
ck('the channel name and importance pins are unchanged (exact text the Kotlin pin reads)',/NotificationChannel\(CHANNEL_ID, c\.getString\(R\.string\.notif_channel_running\), NotificationManager\.IMPORTANCE_LOW\)/.test(svc));
console.log(fail?'FAILED '+fail+' of '+n:'ALL GREEN ('+n+' ok)');process.exit(fail?1:0);
