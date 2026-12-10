// critic15-ui: (7) Status never renders an empty page when the cert scan stays unknown;
// (11) a new start attempt clears lastError (Setup VPN step must not show an old one); (17) Setup "VPN settings" uses openVpnSettings (fallback to Settings). Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const ao=rd('app/src/main/java/com/ytfocus/app/vpn/AlwaysOn.kt'),hs=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),ha=rd('app/src/main/java/com/ytfocus/app/ui/HomeAttention.kt'),sv=rd('app/src/main/java/com/ytfocus/app/vpn/YtVpnService.kt'),ss=rd('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
ck('(7) statusCertFallback exists',/fun statusCertFallback\(rows: List<Attn>, certInstalled: Boolean\?\): Boolean = rows\.isEmpty\(\) && !statusNone\(rows, certInstalled\)/.test(ha));
const sp=hs.slice(hs.indexOf('fun StatusPage'));
ck('scan: found StatusPage',sp.length>100);
ck('(7) StatusPage shows the Certificate row when the fallback holds',/statusCertFallback\(list, if \(filtersKnown\) certInstalled else null\)\) Card \{ Entry\(stringResource\(R\.string\.setup_cert\), note = stringResource\(R\.string\.cert_state_checking\), action = openCert\) \}/.test(sp));
const i=sv.indexOf('tearDownGate.rearm()');
ck('scan: found the attempt start',i>0);
ck('(11) lastError cleared at the start of an attempt, right after the gate rearm',/tearDownGate\.rearm\(\)[^\n]*\n\s*lastError\.value = null/.test(sv));
ck('(17) Setup onVpnSettings uses openVpnSettings',/onVpnSettings = \{ openVpnSettings \{ ctx\.startActivity\(Intent\(it\)\) \} \}/.test(ss));
ck('(17) Setup no longer starts ACTION_VPN_SETTINGS directly',!/startActivity\(Intent\(android\.provider\.Settings\.ACTION_VPN_SETTINGS\)\)/.test(ss));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
