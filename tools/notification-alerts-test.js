// a11y-notification-and-alerts: the notifications the app posts (running notice, "filter stopped", consent, no-alarm, lockdown, no browser, IPv6-only). Reads TalkBack text, tap targets, channel importance and lock-screen visibility from the source. Source model; no device, no TalkBack, no lock screen, no notification shade run.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','app/src/main');
const rd=p=>fs.readFileSync(path.join(root,p),'utf8');
const code=s=>s.replace(/\/\*[\s\S]*?\*\//g,m=>m.replace(/[^\n]/g,' ')).split('\n').map(l=>/^\s*(import|\/\/|\*)/.test(l)?'':l.replace(/\s\/\/.*$/,'')).join('\n');
const J='java/com/ytfocus/app/vpn/';
const svc=code(rd(J+'YtVpnService.kt')),wd=code(rd(J+'WatchdogRestart.kt')),ch=code(rd(J+'NotifChannels.kt')),tg=code(rd(J+'NotifTargets.kt'));
const parse=x=>{const o={};for(const m of x.matchAll(/<string\s+name="(\w+)"[^>]*>([\s\S]*?)<\/string>/g))o[m[1]]=m[2];return o;};
const en=parse(rd('res/values/strings.xml')),vi=parse(rd('res/values-vi/strings.xml'));
const IMP={HIGH:4,DEFAULT:3,LOW:2,MIN:1,NONE:0};
const impVal=(src,name)=>{const m=src.match(new RegExp(name+' = (\\d+|NotificationManager\\.IMPORTANCE_(\\w+))'));return m?(m[2]!==undefined?IMP[m[2]]:+m[1]):undefined;};
let fail=0,n=0;const ck=(m,ok,extra)=>{n++;if(!ok){fail++;console.log('FAIL',m,extra||'');}else console.log('ok',m);};
const builders=[...svc.matchAll(/Notification\.Builder\(/g)].length+[...wd.matchAll(/Notification\.Builder\(/g)].length;
ck('4 builders: running (id 1), stopped (id 2), consent (id 3), and the shared watchdog post() for ids 2, 4, 5, 6, 7 (found '+builders+')',builders===4);
// lock screen
ck('running notice: VISIBILITY_SECRET (nothing of it on the lock screen)',/buildRunningNotification[\s\S]*?VISIBILITY_SECRET/.test(svc));
const priv=[...(svc+wd).matchAll(/VISIBILITY_PRIVATE/g)].length;
ck('the 3 other builders are VISIBILITY_PRIVATE, none PUBLIC (found '+priv+' PRIVATE, '+[...(svc+wd).matchAll(/VISIBILITY_PUBLIC/g)].length+' PUBLIC)',priv===3&&!/VISIBILITY_PUBLIC/.test(svc+wd));
ck('no setPublicVersion: on the lock screen a private notice shows the system "contents hidden" text, never ours',!/setPublicVersion/.test(svc+wd));
// no private data
ck('notification code never reads keywords, topics, channels, filter lists or settings values (no Config, Topics, Settings, Filters, KeywordText)',!/\b(Config|Topics|Settings|Filters|KeywordText|Keyword\w*)\b/.test(svc.slice(svc.indexOf('buildRunningNotification'),svc.indexOf('buildRunningNotification')+2500))&&!/\b(Config|Topics|Filters|KeywordText)\b|(?<!provider\.)Settings\./.test(wd));
const keys=['notif_title','stop_vpn','alert_stopped_title','alert_stopped_text','alert_noalarm_title','alert_noalarm_text','alert_lockdown_title','alert_lockdown_text','alert_browser_title','alert_browser_text','alert_ipv6_title','alert_ipv6_text','alert_consent_title','alert_consent_text','notif_channel_running','notif_channel_alerts','notif_channel_info','ca_failed'];
ck('every notification string exists in English and Vietnamese, non-empty',keys.every(k=>en[k]&&vi[k]&&en[k].trim()&&vi[k].trim()),keys.filter(k=>!(en[k]&&vi[k])).join(','));
ck('no placeholder in any notification string (nothing of the user is formatted into the text)',keys.every(k=>!/%\d*\$?[sd]|\{\w+\}/.test(en[k]+vi[k])));
ck('the Vietnamese differs from the English in every notification string (no missed translation)',keys.every(k=>en[k]!==vi[k]),keys.filter(k=>en[k]===vi[k]).join(','));
// text for TalkBack
const titles=['notif_title','alert_stopped_title','alert_noalarm_title','alert_lockdown_title','alert_browser_title','alert_ipv6_title','alert_consent_title'];
console.log('  title lengths (chars) EN/VI: '+titles.map(k=>k.replace(/^(alert_|notif_)|_title/g,'')+' '+en[k].length+'/'+vi[k].length).join(', '));
ck('every title is at most 40 chars in both languages, so a collapsed notice does not cut it',titles.every(k=>en[k].length<=40&&vi[k].length<=40),titles.filter(k=>en[k].length>40||vi[k].length>40).join(','));
ck('every alert text says what happened and what a tap does or what to do (ends in a sentence, not a fragment)',keys.filter(k=>/_text$|^ca_failed$/.test(k)).every(k=>/[.]$/.test(en[k].trim())&&/[.]$/.test(vi[k].trim())));
ck('the long alert texts are shown in full: BigTextStyle on the stopped (2), consent (3) and shared post() notices',/BigTextStyle/.test(svc)&&(svc.match(/BigTextStyle\(\)\.bigText/g)||[]).length===2&&/alertNeedsBig/.test(wd)&&/fun alertNeedsBig\(text: String\): Boolean = text\.isNotEmpty\(\)/.test(wd));
ck('every notice has a title, a text (except the running notice, whose only text is its title) and a small icon',/\.setContentTitle\(c\.getString\(R\.string\.notif_title\)\)[\s\S]{0,200}setSmallIcon/.test(svc)&&/setContentTitle\(c\.getString\(titleRes\)\)\s*\.setContentText\(c\.getString\(textRes\)\)\s*\.setSmallIcon/.test(wd));
ck('all text is read from L10n.wrap(...) so it follows the app language, not the language the service started in',(svc.match(/val c = L10n\.wrap\(/g)||[]).length>=3&&/val c = L10n\.wrap\(ctx\)/.test(wd)&&!/(?<![\w.])getString\(R\.string\.(notif|alert)/.test(svc.replace(/c\.getString/g,'')+wd.replace(/c\.getString/g,'')));
// action
ck('the one action (Stop) is labelled by the string resource stop_vpn; Notification.Action has no contentDescription of its own, so TalkBack reads that label',/addAction\(Notification\.Action\.Builder\(null, c\.getString\(R\.string\.stop_vpn\), stop\)\.build\(\)\)/.test(svc)&&(svc.match(/addAction\(Notification/g)||[]).length===1);
// taps
ck('every PendingIntent is FLAG_IMMUTABLE and none is FLAG_MUTABLE',(()=>{const all=svc+wd+tg+code(rd(J+'Watchdog.kt'));const parts=all.split(/PendingIntent\.get(?:Activity|Service|Broadcast)\(/).slice(1).map(c=>c.slice(0,450));console.log('  PendingIntents found: '+parts.length);return parts.length>=5&&parts.every(p=>/FLAG_IMMUTABLE/.test(p))&&!/FLAG_MUTABLE/.test(all);})());
ck('every notice sets a tap target (setContentIntent)',(svc.match(/setContentIntent\(openApp\)/g)||[]).length===3&&/\.setContentIntent\(openApp\)/.test(wd));
ck('tap targets: running opens Home, stopped and consent open Home with the start action, no-browser opens Home with start, lockdown opens the system VPN settings, CA-failed opens Certificate',/NotifTargets\.pending\(this, NotifTargets\.HOME\)/.test(svc)&&(svc.match(/NotifTargets\.pending\(this, NotifTargets\.HOME, start = true\)/g)||[]).length===2&&/showBrowserMissing[\s\S]{0,200}start = true/.test(wd)&&/showLockdownStuck[\s\S]{0,250}ACTION_VPN_SETTINGS/.test(wd)&&/showCaFailed[\s\S]{0,120}NotifTargets\.CERT/.test(wd));
ck('request codes: one per screen (home 0, cert 5, status 6) and 7 for start, so FLAG_UPDATE_CURRENT never swaps the extras of another notice',/CERT -> 5; STATUS -> 6; else -> 0/.test(tg)&&/START_REQUEST_CODE = 7/.test(tg));
ck('the tap opens a reused activity (NEW_TASK | SINGLE_TOP | CLEAR_TOP), not a second copy',/FLAGS = (?:0x10000000 or 0x20000000 or 0x04000000|Intent\.FLAG_ACTIVITY_NEW_TASK or Intent\.FLAG_ACTIVITY_SINGLE_TOP or Intent\.FLAG_ACTIVITY_CLEAR_TOP)/.test(tg));
ck('MainActivity accepts only the known screen names from the extra (it is exported)',/extra == CERT \|\| extra == STATUS \|\| extra == HOME -> extra\s*\n\s*else -> HOME/.test(tg));
// channels
ck('channel importance: alerts HIGH (4, heads-up), notices DEFAULT (3), running LOW (IMPORTANCE_LOW)',impVal(ch,'ALERTS_IMPORTANCE')===4&&impVal(ch,'INFO_IMPORTANCE')===3&&/notif_channel_running\), NotificationManager\.IMPORTANCE_LOW/.test(svc));
ck('channel names are string resources (EN "YTFocus alerts", VI "Cảnh báo YTFocus"), created from the wrapped context',/notif_channel_alerts/.test(svc)&&en.notif_channel_alerts==='YTFocus alerts'&&vi.notif_channel_alerts==='Cảnh báo YTFocus');
ck('the alert notices are auto-cancelled on tap, and the running notice is ongoing with the Stop button; none sets a custom sound, vibration or lights',(svc.match(/setAutoCancel\(true\)/g)||[]).length===2&&/setAutoCancel\(true\)/.test(wd)&&/setOngoing\(true\)/.test(svc)&&!/setSound|setVibrate|setLights|enableVibration|enableLights|setBypassDnd|setLockscreenVisibility/.test(svc+wd+ch));
console.log(fail?'FAILED '+fail+' of '+n:'ALL GREEN ('+n+' ok)');process.exit(fail?1:0);
