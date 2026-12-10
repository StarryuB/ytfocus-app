// Pin: every quoted app name in the Vietnamese docs that has an English twin on the same line is the app's own Vietnamese string
// (tools/vi-doc-quotes.py --wrong), the 1.39 generator holds the same words, and docs/vi-proposals.md section V carries the script's table.
const {spawnSync}=require('child_process'),fs=require('fs');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL',m);fail++}};
const w=spawnSync('python3',['tools/vi-doc-quotes.py','--wrong']);ok(w.status===0,'wrong quotes:\n'+w.stdout);
const gen=fs.readFileSync('tools/release-notes-gen.py','utf8');
['Thiếu trình duyệt hỗ trợ','Mạng này không có IPv4','Mạng đang bị chặn'].forEach(s=>{ok(!gen.includes(s),'generator still has: '+s);ok(!fs.readFileSync('docs/RELEASE_NOTES_1.39.vi.md','utf8').includes(s),'doc still has: '+s)});
const vi=fs.readFileSync('docs/RELEASE_NOTES_1.39.vi.md','utf8').split('\n'),en=fs.readFileSync('docs/RELEASE_NOTES_1.39.md','utf8').split('\n');ok(vi.length===en.length,'line count EN=VI');
const doc=fs.readFileSync('docs/vi-proposals.md','utf8'),i=doc.indexOf('## V.');ok(i>=0,'section V exists');
if(i>=0)spawnSync('python3',['tools/vi-doc-quotes.py','--table']).stdout.toString().trim().split('\n').forEach(l=>ok(doc.slice(i).includes(l),'doc row: '+l.slice(0,40)));
console.log(fail?'RED '+fail:'green: vi-doc-quotes pin');process.exit(fail?1:0);
