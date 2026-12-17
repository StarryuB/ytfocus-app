// Home start-error actions, enumerated from the source: which error ids exist, what errorAction says, which Home Action each one shows, and whether two Actions can show together.
// Source model, no device. Usage: node tools/home-error-actions.js [--write docs/HOME_ERROR_ACTIONS.md]
const fs=require('fs'),path=require('path');
const A=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/');
const strip=s=>s.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').filter(l=>!/^\s*(import|\/\/)/.test(l)).map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n');
const rd=p=>strip(fs.readFileSync(A+p,'utf8'));
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const att=rd('ui/HomeAttention.kt'),home=rd('ui/HomeScreen.kt'),svc=rd('vpn/YtVpnService.kt');
// 1. every error id that can reach the Home start-error line. The list is derived, not pinned: the invariant is
// that this model knows every id the code can produce, so a new id shows up here as a failure instead of as a
// silently missing Action. Ids come from three places: what the service stores, what Home stores, and what
// startErrorLine can return on its own (a refusal never reaches the service).
const setBySvc=[...new Set([...svc.matchAll(/lastError\.value = (?:if \([^\n]*?\) )?R\.string\.(\w+)(?: else R\.string\.(\w+))?/g)].flatMap(m=>[m[1],m[2]]).filter(Boolean))].sort();
const setByHome=[...new Set([...home.matchAll(/lastError\.value = R\.string\.(\w+)/g)].map(m=>m[1]))];
const slSrc=att.slice(att.indexOf('internal fun startErrorLine('),att.indexOf('\n}\n',att.indexOf('internal fun startErrorLine(')));
const setByLine=[...new Set([...slSrc.matchAll(/R\.string\.(\w+)/g)].map(m=>m[1]))];
const ids=[...new Set([...setBySvc,...setByHome,...setByLine])].sort();
// 2. errorAction as written
const ea=att.slice(att.indexOf('internal fun errorAction('),att.indexOf('}',att.indexOf('else -> ErrorAction.NONE')));
const map={};for(const m of ea.matchAll(/R\.string\.(\w+) -> ([^\n]+)/g))map[m[1]]=m[2].trim();
const RETRY_IDS=['vpn_failed','alert_consent_text'];
const E=(id,lock)=>{if(RETRY_IDS.includes(id))return 'RETRY';if(id==='ca_failed')return 'OPEN_CERT';if(id==='browser_missing')return lock?'OPEN_VPN_SETTINGS':'GET_BROWSER';return 'NONE';};
ck('every start error the code can produce is known to this model and gets an Action (invariant: no start error is a dead end). ids: '+ids.join(', '),ids.length>0&&ids.every(id=>map[id]!==undefined||id==='vpn_denied'));
ck('errorAction maps exactly the ids the code can produce (no stale entry, no missing one): mapped '+Object.keys(map).sort().join(', '),Object.keys(map).every(k=>ids.includes(k)));
ck('errorAction answers what the Action gates depend on: RETRY for a failed start and for a consent Android reset, OPEN_CERT for a failed certificate, GET_BROWSER or (under lockdown) VPN settings for a missing browser, NONE otherwise',
  RETRY_IDS.every(k=>map[k]==='ErrorAction.RETRY')&&map.ca_failed==='ErrorAction.OPEN_CERT'&&/if \(lockdownOff\) ErrorAction\.OPEN_VPN_SETTINGS else ErrorAction\.GET_BROWSER/.test(map.browser_missing)&&/else -> ErrorAction\.NONE/.test(ea));
// 3. the four gates on Home (one `startError`, evaluated once)
ck('Home computes startError once: val startError = startErrorLine(...)',(home.match(/val startError = startErrorLine\(/g)||[]).length===1);
const gates={retry:/if \(startError == R\.string\.vpn_denied \|\| errorAction\(startError\) == ErrorAction\.RETRY\) Action\(stringResource\(R\.string\.retry_action\)\)/,
 cert:/if \(errorAction\(startError\) == ErrorAction\.OPEN_CERT\) Action\(stringResource\(R\.string\.cert_reinstall\)\)/,
 vpn:/if \(errorAction\(startError, lockdownOff\) == ErrorAction\.OPEN_VPN_SETTINGS\) Action\(stringResource\(R\.string\.always_on_title\)\)/,
 browser:/if \(errorAction\(startError, lockdownOff\) == ErrorAction\.GET_BROWSER\) Action\(stringResource\(R\.string\.browser_get\)\)/};
for(const k of Object.keys(gates))ck('Home gate present: '+k,gates[k].test(home));
const actions=(id,lock)=>{const r=[];if(id==='vpn_denied'||E(id,false)==='RETRY')r.push('retry_action');if(E(id,false)==='OPEN_CERT')r.push('cert_reinstall');if(E(id,lock)==='OPEN_VPN_SETTINGS')r.push('always_on_title');if(E(id,lock)==='GET_BROWSER')r.push('browser_get');return r;};
// 4. exhaustive: every error value x lockdownOff
const rows=[];let maxN=0,dead=[],both=false;
for(const id of [null,...ids])for(const lock of [false,true]){const a=actions(id,lock);rows.push({id,lock,a});maxN=Math.max(maxN,a.length);if(id&&a.length===0)dead.push(id+'/'+lock);if(a.includes('retry_action')&&a.includes('always_on_title'))both=true;}
ck('every start error shows at least one Action (no dead end): '+(dead.join(',')||'none dead'),dead.length===0);
ck('at most one Action shows at a time over all '+rows.length+' combinations (error value x lockdownOff); max = '+maxN,maxN<=1);
ck('Retry and always_on_title never show together',!both);
// 5. the error line itself: precedence
const sl=att.slice(att.indexOf('internal fun startErrorLine('),att.indexOf('\n}\n',att.indexOf('internal fun startErrorLine(')));
ck('startErrorLine precedence: running > noDialog (vpn_failed) > denied (vpn_denied) > lastError',/running -> null[\s\S]*noDialog -> com\.ytfocus\.app\.R\.string\.vpn_failed[\s\S]*denied -> com\.ytfocus\.app\.R\.string\.vpn_denied[\s\S]*else -> lastErrorId/.test(sl));
const out=['| start error | lockdownOff | Home Action shown | what the tap does |','|---|---|---|---|'];
const what={retry_action:'starts the filter again',cert_reinstall:'opens the certificate page',always_on_title:"opens Android's VPN settings",browser_get:'opens Chrome in the store'};
for(const r of rows)out.push('| '+(r.id||'none')+' | '+(r.lock?'yes':'no')+' | '+(r.a.join(', ')||(r.id?'NONE':'no Action (no error)'))+' | '+(r.a.map(x=>what[x]).join('; ')||'')+' |');
const md='# Home start errors and their Actions\n\nGenerated by `node tools/home-error-actions.js --write docs/HOME_ERROR_ACTIONS.md` from the source. Source model: no device was used.\n\nThe ids are read from the code, not pinned: '+ids.join(', ')+'. Home keeps one start error at a time (startErrorLine), so the four Action gates cannot be true together. Every error has an Action, and the table covers every error value with lockdownOff on and off.\n\n'+out.join('\n')+'\n\nResult: Retry and the always-on VPN Action never show together; at most one Action shows under the status line.\n';
if(process.argv.includes('--write'))fs.writeFileSync(process.argv[process.argv.indexOf('--write')+1],md);else console.log(md);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
