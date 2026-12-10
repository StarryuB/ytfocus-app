const {execSync}=require('child_process');
let out='',code=0;
try{out=execSync('python3 tools/doc-overclaims.py --wrong',{encoding:'utf8'})}catch(e){out=e.stdout;code=e.status}
console.log(out);
if(code!==0){console.log('FAIL doc-overclaims');process.exit(1)}
console.log('doc-overclaims: all hold');
