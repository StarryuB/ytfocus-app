// publish-gate: the reusable gate for syncing this private repo to the public snapshot repo.
// It scans the tree that would be published (or only the part that differs from --compare) for
// anything that must not leave this repo, decompresses every .gz fixture before scanning it, and
// scans git commit metadata when the tree carries history. Fail closed: any finding exits 1, a
// usage or read error exits 2, a clean tree exits 0. See docs/PUBLISH_GATE.md.
// Run: node tools/publish-gate.js --tree DIR --private-sha SHA [--public-sha SHA]
//                                  [--compare DIR] [--manifest FILE] [--json]
const fs=require('fs'),path=require('path'),zlib=require('zlib'),cp=require('child_process');

// Rule ids are the words the gate prints and the words docs/PUBLISH_GATE.md explains. The patterns
// are written so that this file does not match its own rules (checked by publish-gate-test.js).
const RULES=[
 {id:'phone-vn',       re:/(?<![0-9A-Za-z])(?:\+84|0)(?:3|5|7|8|9)[0-9]{8}(?![0-9])/g, what:'a mobile number in the local format'},
 {id:'home-path',      re:/\/(?:data|home)\/(?:home|shared|tmp|ytfocus|sandbox)\b/g, what:'a path on the private build machine'},
{id:'machine-name',   re:/(?:[a-z]+-machine-[0-9]|buildhost-[a-z0-9-]+)/g,  what:'a private machine name'},
 {id:'private-repo',   re:/\bStarryuB\/YTFocus\b/g,                           what:'the private repository owner/name'},
 {id:'token-shape',    re:/\b(?:gh[pousr]_[A-Za-z0-9]{20,}|github_pat_[A-Za-z0-9_]{20,}|AKIA[0-9A-Z]{16})\b/g, what:'something shaped like an access token'},
 {id:'private-key',    re:/-----BEGIN [A-Z ]*PRIVATE KEY-----/g,              what:'a private key block'},
 {id:'keystore',       re:/\b(?:release|upload)\.jks\b|\b(?:store|key)Password\s*=\s*["']/g, what:'a signing keystore reference'},
 {id:'personal-email', re:/\b[A-Za-z0-9._%+-]+@(?:gmail|googlemail|yahoo|outlook|hotmail|icloud|proton)\.[A-Za-z.]+\b/g, what:'a personal email address'},
 {id:'person-name',    re:/\bKhang\s+Pham\b/gi,                               what:'a person name'},
];
const BUILD_OUTPUT=/\.(?:apk|aab|jks|keystore|jar|p12|dex|class|so)$/i;
const SKIP_DIRS=new Set(['.git','node_modules','.gradle','.idea','.kotlin']);
const PER_RULE_CAP=5, TOTAL_CAP=200;

function usage(msg){
  console.error('publish-gate: '+(msg||'bad usage'));
  console.error('usage: node tools/publish-gate.js --tree DIR --private-sha SHA [--public-sha SHA] [--compare DIR] [--manifest FILE] [--json]');
  process.exit(2);
}
function arg(name){const i=process.argv.indexOf(name);return i<0?null:(process.argv[i+1]||null);}
const tree=arg('--tree'), privateSha=arg('--private-sha'), publicSha=arg('--public-sha'),
      compare=arg('--compare'), manifest=arg('--manifest'), asJson=process.argv.includes('--json');
if(!tree)usage('--tree is required');
if(!privateSha)usage('--private-sha is required (the commit the export was cut from)');
if(!fs.existsSync(tree)||!fs.statSync(tree).isDirectory())usage('--tree is not a directory: '+tree);
if(compare&&(!fs.existsSync(compare)||!fs.statSync(compare).isDirectory()))usage('--compare is not a directory: '+compare);

function walk(rel,out){
  const dir=path.join(tree,rel);
  for(const e of fs.readdirSync(dir,{withFileTypes:true})){
    const r=rel?rel+'/'+e.name:e.name;
    if(e.isDirectory()){if(!SKIP_DIRS.has(e.name))walk(r,out);}
    else if(e.isFile())out.push(r);
  }
}
const files=[];walk('',files);

const findings=[], perRule={}, capped={};
let scanned=0, decompressed=0, identical=0, skippedBinary=0;
// The matched text is masked: the gate runs in logs, and a finding is proof enough to open the file
// at that line. A build-output or an unreadable-fixture message is not personal, so it is not masked.
function mask(s){s=String(s);if(s.length<=4)return '*'.repeat(s.length);return s.slice(0,2)+'*'.repeat(Math.min(s.length-4,12))+s.slice(-2);}
function add(rel,line,rule,match,raw){
  perRule[rule]=(perRule[rule]||0)+1;
  if(perRule[rule]>PER_RULE_CAP){capped[rule]=perRule[rule];return;}
  if(findings.length>=TOTAL_CAP){capped.total=(capped.total||0)+1;return;}
  const m=String(match);findings.push({path:rel,line:line,rule:rule,match:(raw?m.slice(0,120):mask(m))});
}
function scanText(rel,text){
  const lines=String(text).split('\n');
  for(let i=0;i<lines.length;i++){
    for(const r of RULES){
      r.re.lastIndex=0;
      let m;while((m=r.re.exec(lines[i]))!==null){
        add(rel,i+1,r.id,m[0]);
        if(m[0]==='')break;
      }
    }
  }
}
for(const rel of files){
  const abs=path.join(tree,rel);
  if(compare){
    const other=path.join(compare,rel);
    if(fs.existsSync(other)&&fs.readFileSync(other).equals(fs.readFileSync(abs))){identical++;continue;}
  }
  if(BUILD_OUTPUT.test(rel)||rel.split('/').includes('build')){add(rel,0,'build-output',rel,true);continue;}
  let buf=fs.readFileSync(abs);
  if(/\.(?:gz|gzip)$/i.test(rel)){
    try{buf=zlib.gunzipSync(buf);decompressed++;}
    catch(e){add(rel,0,'unreadable-fixture',e.message,true);continue;}
  }
  if(buf.includes(0)){skippedBinary++;continue;}
  scanned++;
  scanText(rel,buf.toString('utf8'));
}
// commit metadata: author/committer identity and message of every commit the snapshot carries.
let commits=0;
if(fs.existsSync(path.join(tree,'.git'))){
  const out=cp.spawnSync('git',['-C',tree,'log','--format=%an|%ae|%cn|%ce|%s'],{encoding:'utf8'});
  if(out.status!==0){add('<git metadata>',0,'unreadable-metadata',(out.stderr||'').trim().slice(0,200),true);}
  else{
    const rows=out.stdout.split('\n').filter(Boolean);
    commits=rows.length;
    rows.forEach((row,i)=>{scanText('<git metadata>',row);});
  }
}
const warn=[];
if(!publicSha)warn.push('no --public-sha: the manifest records it as unrecorded');
if(!fs.existsSync(path.join(tree,'.git')))warn.push('no .git in the tree: commit metadata was not scanned');
if(identical)warn.push(identical+' file(s) identical to --compare and skipped');

const report={gate:'publish-gate',tree:path.resolve(tree),private_sha:privateSha,public_sha:publicSha||'unrecorded',
  compared_against:compare?path.resolve(compare):null,files_in_tree:files.length,files_scanned:scanned,
  fixtures_decompressed:decompressed,identical_skipped:identical,binary_skipped:skippedBinary,commits:commits,
  findings:findings,capped:capped,warnings:warn};
if(manifest){fs.writeFileSync(manifest,JSON.stringify(report,null,2)+'\n');}
if(asJson){console.log(JSON.stringify(report,null,2));}
else{
  console.log('publish-gate: private '+privateSha+' -> public '+(publicSha||'unrecorded'));
  console.log('publish-gate: '+files.length+' files, '+scanned+' scanned, '+decompressed+' .gz decompressed, '+identical+' identical to --compare, '+commits+' commit(s) in metadata');
  for(const w of warn)console.log('WARN '+w);
  for(const f of findings)console.log('FINDING '+(f.line?f.path+':'+f.line:f.path)+'  '+f.rule+'  '+f.match);
  for(const r of Object.keys(capped))if(r!=='total')console.log('CAPPED '+r+': '+(capped[r]-PER_RULE_CAP)+' more finding(s) not printed');
  if(capped.total)console.log('CAPPED total: '+capped.total+' more finding(s) not printed');
}
const total=Object.keys(perRule).reduce((n,r)=>n+perRule[r],0);
console.log((total?'GATE FAIL ':'GATE PASS ')+total+' finding(s) in '+scanned+' scanned file(s)');
process.exit(total?1:0);
