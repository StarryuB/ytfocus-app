const {execSync}=require('child_process');
let out='',code=0;
try{out=execSync('python3 tools/doc-external-claims.py --wrong',{encoding:'utf8'})}catch(e){out=e.stdout;code=e.status}
console.log(out);
if(code!==0){console.log('FAIL doc-external-claims');process.exit(1)}
console.log('doc-external-claims: all hold');
