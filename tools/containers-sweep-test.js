// RED: every selector behind hideMixes/hidePlaylist/hideMerch must have its committed-fixture verdict in docs/SELECTOR-AUDIT.md.
const fs=require('fs'),path=require('path');const cs=require('./containers-sweep.js');
const root=path.join(__dirname,'..');let pass=0,fail=0;
const ok=(c,m)=>{if(c){pass++;console.log('PASS',m)}else{fail++;console.log('FAIL',m)}};
const md=fs.readFileSync(path.join(root,'docs/SELECTOR-AUDIT.md'),'utf8');
const a=md.indexOf(cs.BEGIN),b=md.indexOf(cs.END);
ok(a>=0&&b>a,'SELECTOR-AUDIT has the containers-sweep section');
const sec=a>=0&&b>a?md.slice(a,b):'';
const rows=cs.rows(root);
ok(rows.length>=10,'sweep found '+rows.length+' selectors');
for(const r of rows){const line=sec.split('\n').find(l=>l.includes('| '+r.toggle+' | `'+r.sel+'` |'));
  ok(!!line&&line.trim().endsWith('| '+r.verdict+' |'),r.toggle+' '+r.sel+' -> '+r.verdict);}
ok(sec===cs.section(root).slice(0,sec.length)&&sec.length>0,'section matches the generator output');
console.log(pass+' PASS, '+fail+' FAIL');process.exit(fail?1:0);
