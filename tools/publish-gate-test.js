// publish-gate-test: proves tools/publish-gate.js actually bites, so the gate is a check and not a
// habit. Each case builds a throw-away tree, plants one thing that must not be published, and
// requires a non-zero exit; a clean tree must exit 0. The samples are assembled at run time so this
// file does not itself trip the gate. Run: node tools/publish-gate-test.js
const fs=require('fs'),os=require('os'),path=require('path'),zlib=require('zlib'),cp=require('child_process');
const R=path.join(__dirname,'..'), GATE=path.join(__dirname,'publish-gate.js');
let bad=0;const ok=(c,m)=>{console.log((c?'ok   ':'FAIL ')+m);if(!c)bad++;};
const PHONE='0388'+'856651';                       // a planted sample, not a real number to keep
const DEVPATH='/data'+'/home/whoever/notes.txt';   // a planted private build-box path
const TOKEN='gh'+'p_'+'A'.repeat(24);              // a planted token shape
const TMP=fs.mkdtempSync(path.join(os.tmpdir(),'pubgate-'));
function tree(name,files){
  const d=path.join(TMP,name);fs.mkdirSync(d,{recursive:true});
  for(const [rel,body] of Object.entries(files)){
    const p=path.join(d,rel);fs.mkdirSync(path.dirname(p),{recursive:true});
    fs.writeFileSync(p,body);
  }
  return d;
}
function run(args){const r=cp.spawnSync(process.execPath,[GATE].concat(args),{encoding:'utf8'});return {code:r.status,out:(r.stdout||'')+(r.stderr||'')};}
const base=['--private-sha','0'.repeat(40),'--public-sha','1'.repeat(40)];

// 1 clean tree: nothing planted, one .gz with harmless text
const clean=tree('clean',{'docs/GUIDE.md':'# snapshot\n\nNothing here.\n','filters/a.txt':'version 14\n',
  'tests/fixtures/ok.html.gz':zlib.gzipSync(Buffer.from('<html><body>ok</body></html>\n'))});
let r=run(['--tree',clean].concat(base));
ok(r.code===0&&/GATE PASS/.test(r.out),'a clean tree exits 0 with GATE PASS (exit '+r.code+')');

// 2 a planted number in a text file
const t2=tree('phone',{'docs/notes.md':'contact '+PHONE+' for the build\n'});
r=run(['--tree',t2].concat(base));
ok(r.code===1,'a planted number exits 1 (exit '+r.code+')');
ok(/FINDING docs\/notes\.md:1\s+phone-vn/.test(r.out),'it names the file, the line and the rule');
ok(!r.out.includes(PHONE),'it does not print the planted number back');

// 3 a planted build-box path inside a .gz fixture: the gate must decompress before scanning
const t3=tree('gzip',{'tests/fixtures/page.html.gz':zlib.gzipSync(Buffer.from('<html>\n<!-- '+DEVPATH+' -->\n</html>\n'))});
r=run(['--tree',t3].concat(base));
ok(r.code===1,'a planted path inside a .gz exits 1 (exit '+r.code+')');
ok(/FINDING tests\/fixtures\/page\.html\.gz:2\s+home-path/.test(r.out),'the finding comes from the decompressed fixture, with the inner line number');
ok(/1 \.gz decompressed/.test(r.out),'the summary counts the decompressed fixture');

// 4 a planted token shape
const t4=tree('token',{'tools/deploy.sh':'export GH='+TOKEN+'\n'});
r=run(['--tree',t4].concat(base));
ok(r.code===1&&/token-shape/.test(r.out),'a planted token shape exits 1 with rule token-shape');

// 5 a build output and a broken fixture both fail closed
const t5=tree('buildout',{'app/build/outputs/apk/release/app-release.apk':'x'});
r=run(['--tree',t5].concat(base));
ok(r.code===1&&/build-output/.test(r.out),'a build output exits 1 with rule build-output');
const t6=tree('badgz',{'tests/fixtures/broken.html.gz':'not gzip at all'});
r=run(['--tree',t6].concat(base));
ok(r.code===1&&/unreadable-fixture/.test(r.out),'an unreadable .gz exits 1 with rule unreadable-fixture');

// 6 --compare scans only what differs: an identical file is skipped, a changed one is not
const cmpBase=tree('cmp-base',{'a.txt':'clean\n','b.txt':'clean\n'});
const cmpNew=tree('cmp-new',{'a.txt':'clean\n','b.txt':'changed with '+PHONE+'\n'});
r=run(['--tree',cmpNew,'--compare',cmpBase].concat(base));
ok(r.code===1&&/FINDING b\.txt:1\s+phone-vn/.test(r.out)&&!/FINDING a\.txt/.test(r.out),
   '--compare skips the identical file and still catches the changed one');

// 7 the manifest records both SHAs
const mf=path.join(TMP,'manifest.json');
r=run(['--tree',clean,'--manifest',mf].concat(base));
const man=fs.existsSync(mf)?JSON.parse(fs.readFileSync(mf,'utf8')):{};
ok(r.code===0&&man.private_sha==='0'.repeat(40)&&man.public_sha==='1'.repeat(40),
   'the manifest records the private and the public SHA');
ok(man.fixtures_decompressed===1,'the manifest counts the decompressed fixture');

// 8 the gate's own files must scan clean, or the gate would red every sync of this repo
const doc=path.join(R,'docs','PUBLISH_GATE.md');
ok(fs.existsSync(doc),'docs/PUBLISH_GATE.md exists');
const own=tree('own',{
  'tools/publish-gate.js':fs.readFileSync(GATE,'utf8'),
  'tools/publish-gate-test.js':fs.readFileSync(__filename,'utf8'),
  'docs/PUBLISH_GATE.md':fs.existsSync(doc)?fs.readFileSync(doc,'utf8'):''});
r=run(['--tree',own].concat(base));
ok(r.code===0,'the gate, its test and its doc scan clean (exit '+r.code+')'+(r.code?'\n'+r.out:''));

// 9 a missing argument fails closed with exit 2, never 0
r=run(['--private-sha','0'.repeat(40)]);
ok(r.code===2,'a missing --tree exits 2, not 0 (exit '+r.code+')');

fs.rmSync(TMP,{recursive:true,force:true});
console.log(bad?bad+' FAILED':'ALL GREEN');process.exit(bad?1:0);
