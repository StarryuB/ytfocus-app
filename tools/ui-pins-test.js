// ui-pins: the status line, start-error lines and wizard notes must be unbounded (lines = Int.MAX_VALUE): at 200% font a finite cap ellipsizes them. Source scan that knows Label( calls (balanced parentheses, not "fun Label"). Test only (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const WATCH=/vpn_running|vpn_cert_needed|vpn_on_idle|vpn_stopped|vpn_denied|vpn_failed|status_none|home_cert_missing|home_cert_paused|home_cert_expired|statusError|serviceError|cert_install_failed|cert_expiry_unknown/;
function labelCalls(src){const out=[];let at=src.indexOf('Label(');
  while(at>=0){const prev=at?src[at-1]:' ';
    if(!(/[A-Za-z0-9_]/.test(prev)||src.slice(Math.max(0,at-4),at)==='fun ')){
      let d=0,end=-1;for(let j=at+5;j<src.length;j++){const c=src[j];if(c==='(')d++;else if(c===')'){d--;if(d===0){end=j;break;}}}
      if(end>0)out.push({call:src.slice(at,end+1),ctx:src.slice(Math.max(0,at-80),at),line:src.slice(0,at).split('\n').length});}
    at=src.indexOf('Label(',at+5);}
  return out;}
function scan(src){const watched=labelCalls(src).filter(c=>WATCH.test(c.call)||/statusError|serviceError/.test(c.ctx));
  const bad=watched.filter(c=>!/lines = Int\.MAX_VALUE/.test(c.call)||/lines = \d/.test(c.call));return{watched,bad};}
const dir='app/src/main/java/com/ytfocus/app/ui/';
let total=0;
for(const f of['HomeScreen.kt','SetupScreen.kt','CertScreen.kt']){const r=scan(rd(dir+f));total+=r.watched.length;
  ck(f+': watched Label calls are all lines = Int.MAX_VALUE'+(r.bad.length?' (bad at '+r.bad.map(b=>b.line).join(',')+')':''),r.bad.length===0);}
ck('scan walked at least 8 watched Label calls (scan not broken)',total>=8);
// the scan itself catches a finite cap and ignores "fun Label"
ck('self-check: a finite cap on the status line is flagged',scan('Label(stringResource(R.string.vpn_running), size = 14, lines = 2)').bad.length===1);
ck('self-check: a finite cap on a start error is flagged',scan('statusError?.let { Label(stringResource(it), size = 13, lines = 3) }').bad.length===1);
ck('self-check: unbounded passes',scan('Label(stringResource(R.string.vpn_denied), lines = Int.MAX_VALUE, mod = Modifier.semantics { x })').bad.length===0);
ck('self-check: fun Label declaration is not a call',labelCalls('fun Label(text: String, lines: Int = 1)').length===0);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
