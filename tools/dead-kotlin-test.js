// dead-kotlin: private members of main that nothing calls (grep over main, tests, res, tools) stay deleted.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):[path.join(d,e.name)]);
const main=walk(path.join(R,'app/src/main/java')).filter(f=>/\.kt$/.test(f)).map(f=>fs.readFileSync(f,'utf8')).join('\n');
const DEAD=['replaceJsonVar','HEAD_MARK','peekLine','readLine','synAckAt','dnsName','VPN_ADDRESS','CertAnnounce','textToSave','stillArmed'];
let fail=0;
if(main.length<100000){console.log('FAIL scan broken');fail++;}
for(const n of DEAD)if(new RegExp('\\b'+n+'\\b').test(main)){console.log('FAIL still in main: '+n);fail++;}
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
