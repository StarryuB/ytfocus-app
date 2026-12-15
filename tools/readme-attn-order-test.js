// Pins the README "Status" paragraph against the Attn model in app/src/main/java/com/ytfocus/app/ui/HomeAttention.kt:
// the paragraph must name every tier-1 and tier-2 Attn row, in the enum's declaration order (tier 1, then tier 2),
// before the tier-3 plain facts. The order is scanned from the enum, never hardcoded; the token map links each
// Attn to the words the README uses for it. Run from repo root: node tools/readme-attn-order-test.js. Text only.
const fs=require('fs');const rd=f=>fs.readFileSync(f,'utf8');let f=0,ok=0;const chk=(n,c,d)=>{if(c)ok++;else{f++;console.log('FAIL '+n+(d?': '+d:''));}};
const src=rd('app/src/main/java/com/ytfocus/app/ui/HomeAttention.kt');
const enumBody=src.slice(src.indexOf('enum class Attn'),src.indexOf('}',src.indexOf('enum class Attn')));
const decl=[...enumBody.matchAll(/(\w+)\((\d)\)/g)].map(m=>({name:m[1],tier:+m[2]}));
chk('Attn enum parsed',decl.length>=10,'got '+decl.length);
const tier=n=>decl.filter(d=>d.tier===n).map(d=>d.name);
const DOCS=[
 {file:'docs/GUIDE.md',head:'**Status**',
  t1:{CERT_MISSING:'certificate missing',CERT_UNTRUSTED:'the browser does not trust the certificate',LOCKDOWN_OFF:'the internet is blocked while the filter is off'},
  t1extra:'a certificate that has expired',
  t2:{NO_PAGES:'no YouTube page filtered yet',CANARY:'YouTube may have changed its layout',CERT_EXPIRING:'certificate expiring or expired',BATTERY_LIMIT:'battery limit',DATA_SAVER:'Data Saver',PRIVATE_DNS:'Private DNS uses a hostname',NOTIF_OFF:'notifications off',PROXY:'Wi-Fi proxy detected',FILTERS_FAILED:'filter list could not be updated'},
  t3:{ECH:'used ECH',PAGES_FILTERED:'pages filtered',PAGE_SKIPPED:'pages shown without filtering',DOH_BLOCKED:'Secure DNS blocked',JSON_SKIPPED:'filtering skipped'}},
 {file:'docs/GUIDE.vi.md',head:'**Tr\u1ea1ng th\u00e1i**',
  t1:{CERT_MISSING:'thi\u1ebfu ch\u1ee9ng ch\u1ec9',CERT_UNTRUSTED:'tr\u00ecnh duy\u1ec7t ch\u01b0a tin ch\u1ee9ng ch\u1ec9',LOCKDOWN_OFF:'m\u1ea1ng b\u1ecb ch\u1eb7n khi b\u1ed9 l\u1ecdc t\u1eaft'},
  t1extra:'ch\u1ee9ng ch\u1ec9 \u0111\u00e3 h\u1ebft h\u1ea1n',
  t2:{NO_PAGES:'ch\u01b0a l\u1ecdc trang YouTube n\u00e0o',CANARY:'b\u1ed1 c\u1ee5c YouTube c\u00f3 th\u1ec3 \u0111\u00e3 \u0111\u1ed5i',CERT_EXPIRING:'ch\u1ee9ng ch\u1ec9 s\u1eafp h\u1ebft h\u1ea1n',BATTERY_LIMIT:'gi\u1edbi h\u1ea1n pin',DATA_SAVER:'Tr\u00ecnh ti\u1ebft ki\u1ec7m d\u1eef li\u1ec7u',PRIVATE_DNS:'DNS ri\u00eang t\u01b0 d\u00f9ng t\u00ean m\u00e1y ch\u1ee7',NOTIF_OFF:'th\u00f4ng b\u00e1o \u0111ang t\u1eaft',PROXY:'ph\u00e1t hi\u1ec7n proxy Wi-Fi',FILTERS_FAILED:'danh s\u00e1ch l\u1ecdc ch\u01b0a c\u1eadp nh\u1eadt \u0111\u01b0\u1ee3c'},
  t3:{ECH:'d\u00f9ng ECH',PAGES_FILTERED:'s\u1ed1 trang \u0111\u00e3 l\u1ecdc',PAGE_SKIPPED:'trang hi\u1ec3n th\u1ecb ch\u01b0a \u0111\u01b0\u1ee3c l\u1ecdc',DOH_BLOCKED:'DNS b\u1ea3o m\u1eadt b\u1ecb ch\u1eb7n',JSON_SKIPPED:'b\u1ecf qua l\u1ecdc'}}
];
for(const d of DOCS){
  const para=rd(d.file).split('\n').find(l=>l.startsWith(d.head))||'';
  chk(d.file+' has the paragraph',para.length>100);
  const seq=[]; // [label, index] in reading order
  const t1names=tier(1);
  for(const n of t1names){const tok=d.t1[n];chk(d.file+' tier1 '+n,!!tok);const i=para.indexOf(tok);chk(d.file+' names tier1 '+n,i>=0);seq.push(['t1:'+n,i]);}
  const ix=para.indexOf(d.t1extra);chk(d.file+' names the expired-cert promotion',ix>=0);seq.push(['t1:CERT_EXPIRING(promoted)',ix]);
  for(const n of tier(2)){const tok=d.t2[n];chk(d.file+' token for tier2 '+n,!!tok);const i=para.indexOf(tok);chk(d.file+' names tier2 '+n+' ("'+tok+'")',i>=0);seq.push(['t2:'+n,i]);}
  for(const n of tier(3)){const tok=d.t3[n];chk(d.file+' token for tier3 '+n,!!tok);const i=para.indexOf(tok);chk(d.file+' names tier3 '+n+' ("'+tok+'")',i>=0);seq.push(['t3:'+n,i]);}
  for(let k=1;k<seq.length;k++) if(seq[k][1]>=0&&seq[k-1][1]>=0)
    chk(d.file+' order '+seq[k-1][0]+' before '+seq[k][0],seq[k-1][1]<seq[k][1],seq[k-1][1]+' !< '+seq[k][1]);
}
console.log((f?'FAILED':'PASSED')+' '+ok+' ok, '+f+' fail');process.exit(f?1:0);
