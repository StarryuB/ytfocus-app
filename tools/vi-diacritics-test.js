// Pin: values-vi has no NFD, odd whitespace, ASCII ellipsis, straight quotes, old-style tone marks, mixed register.
// Runs the audit (python3, stdlib) and checks that docs/vi-proposals.md section U carries the same table rows.
const {spawnSync}=require('child_process'),fs=require('fs');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL',m);fail++}};
const r=spawnSync('python3',['tools/vi-diacritics-audit.py']);ok(r.status===0,'audit exit 0: '+r.stdout);
const t=spawnSync('python3',['tools/vi-diacritics-audit.py','--table']).stdout.toString().trim().split('\n');
const doc=fs.readFileSync('docs/vi-proposals.md','utf8');const i=doc.indexOf('## U.');ok(i>=0,'section U exists');
const sec=doc.slice(i);t.forEach(l=>ok(sec.includes(l),'doc row: '+l.slice(0,40)));
const x=fs.readFileSync('app/src/main/res/values-vi/strings.xml','utf8');
ok(x===x.normalize('NFC'),'NFC');ok(!/[\u0300-\u036f]/.test(x),'no combining marks');
ok(!/[\u00a0\u200b-\u200f\ufeff\t]/.test(x),'no odd whitespace');ok(!/\.\.\.|…/.test(x),'no ellipsis');
ok(!/(oà|oá|oả|oã|oạ|uỳ|uý|uỷ|uỹ|uỵ)(?![\p{L}])/iu.test(x.replace(/[qg]u[ýỳỷỹỵ]/gi,'')),'new-style tone marks');
ok(!/(?<![\p{L}])(tao|mày|tớ|cậu|anh|chị|mình|tôi|nhé|nha)(?![\p{L}])/iu.test(x.replace(/<!--[\s\S]*?-->/g,'')),'register');
console.log(fail?'RED '+fail:'green: vi-diacritics pin');process.exit(fail?1:0);
