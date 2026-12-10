// RED: SELECTOR-AUDIT must carry the per-toggle mobile-evidence table and the capture list.
const fs=require('fs'),path=require('path');const me=require('./mobile-evidence.js');
const root=path.join(__dirname,'..');let pass=0,fail=0;
const ok=(c,m)=>{if(c){pass++;console.log('PASS',m)}else{fail++;console.log('FAIL',m)}};
const md=fs.readFileSync(path.join(root,'docs/SELECTOR-AUDIT.md'),'utf8');
const a=md.indexOf(me.BEGIN),b=md.indexOf(me.END);
ok(a>=0&&b>a,'mobile-evidence section present');
const sec=a>=0&&b>a?md.slice(a,b):'';
for(const r of me.rows(root)){const l=sec.split('\n').find(x=>x.startsWith('| '+r.rank+' | '+r.toggle+' |'));
  ok(!!l&&l.trim().endsWith('| '+r.verdict+' |'),r.toggle+' -> '+r.verdict);}
ok(/rig tiếp theo/.test(sec)&&/m\.youtube\.com\//.test(sec),'capture list present');
ok(sec.length>0&&sec===me.section(root).slice(0,sec.length),'section matches generator');
console.log(pass+' PASS, '+fail+' FAIL');process.exit(fail?1:0);
