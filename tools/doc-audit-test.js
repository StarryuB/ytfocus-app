const {execSync}=require('child_process');
let out='',code=0;
try{out=execSync('python3 tools/doc-audit.py --wrong',{encoding:'utf8'})}catch(e){out=e.stdout;code=e.status}
console.log(out);
if(code!==0){console.log('FAIL doc-audit');process.exit(1)}
console.log('doc-audit: all hold');
