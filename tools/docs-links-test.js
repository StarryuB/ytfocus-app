// docs-links: every internal link, file:line reference and tool command in the docs still points at something that exists.
// (1) [text](path) links resolve; (2) repo paths like docs/X.md, app/src/..., tools/x.js exist, and `:LINE` is inside the file;
// (3) `File.kt:N` names a file that exists (unique under app/src) with at least N lines; (4) `node|python3|bash tools/x` and ./x.sh exist and every --flag in that command appears in the script.
// Source-text test, no device. Run: node tools/docs-links-test.js   (self-test first: a deliberately broken link must be caught)
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const walk=d=>fs.existsSync(d)?fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?(['node_modules','build','.git'].includes(e.name)?[]:walk(path.join(d,e.name))):[path.join(d,e.name)]):[];
const rel=f=>path.relative(root,f).split(path.sep).join('/');
const files=new Map(); // basename -> [repo paths]
for(const f of walk(path.join(root,'app/src')).concat(walk(path.join(root,'tools')),walk(path.join(root,'docs')))){const b=path.basename(f);(files.get(b)||files.set(b,[]).get(b)).push(rel(f));}
const lineCount=p=>fs.readFileSync(path.join(root,p),'utf8').split('\n').length;
const exists=p=>fs.existsSync(path.join(root,p));
const ROOTS='app|docs|tools|filters|tests|gradle';
const TOPDOCS=['docs/GUIDE.md','docs/GUIDE.vi.md','TESTING.md','STATUS.md','RELEASING.md','COMPARISON.md'];
// returns a list of problems for one document text; docRel is its repo path
function check(docRel,text,allow){
  const bad=[];const dir=path.posix.dirname(docRel);
  const lines=text.split('\n');
  const add=(i,m)=>{const k=docRel+'\t'+m;if(!allow.has(k))bad.push(docRel+':'+(i+1)+': '+m);};
  lines.forEach((l,i)=>{
    for(const m of l.matchAll(/\[[^\]]*\]\(([^)\s]+)\)/g)){
      let t=m[1];if(/^(https?:|mailto:|#|market:|tel:)/.test(t))continue;
      t=t.split('#')[0].split('?')[0];if(!t)continue;
      const p=path.posix.normalize(path.posix.join(dir,t));
      if(!exists(p))add(i,'link target missing: '+m[1]);
    }
    const noLink=l.replace(/\[[^\]]*\]\([^)]*\)/g,' ');
    for(const m of noLink.matchAll(new RegExp('(?<![\\w/.<>-])((?:'+ROOTS+')/[\\w./-]*[\\w-]\\.\\w+|(?:README|TESTING|STATUS|RELEASING|COMPARISON)(?:\\.vi)?\\.md)(?::(\\d+))?(?![\\w<>*{}])','g'))){
      const p=m[1];if(/^app\/build\b|\/build\//.test(p)||/\.\.\./.test(p))continue;
      if(!exists(p)){add(i,'path missing: '+p);continue;}
      if(m[2]&&fs.statSync(path.join(root,p)).isFile()&&+m[2]>lineCount(p))add(i,'line beyond end: '+p+':'+m[2]+' (file has '+lineCount(p)+')');
    }
    for(const m of noLink.matchAll(/(?<![\w/.-])([A-Z][\w]*\.(?:kt|js|py|xml)):(\d+)(?!\d)/g)){
      const c=files.get(m[1]);
      if(!c)add(i,'file not found: '+m[1]+':'+m[2]);
      else if(c.length===1&&+m[2]>lineCount(c[0]))add(i,'line beyond end: '+c[0]+':'+m[2]+' (file has '+lineCount(c[0])+')');
    }
    // commands: inline code spans and lines that start with a command
    const spans=[...l.matchAll(/`([^`]+)`/g)].map(m=>m[1]);if(/^\s*(\$ )?(node|python3?|bash|sh|\.\/)\S*/.test(l)&&!spans.length)spans.push(l.trim().replace(/^\$ /,''));
    for(const sp of spans){
      const m=/^(?:(?:[A-Z_]+=\S+\s+)*)(?:(?:node|python3?|bash|sh)\s+)?(\.\/[\w.-]+\.sh|tools\/[\w./-]+\.(?:js|py|sh))(\s.*)?$/.exec(sp.trim());
      if(!m)continue;
      const sc=m[1].replace(/^\.\//,'');
      if(!exists(sc)){add(i,'tool missing: '+m[1]);continue;}
      const src=fs.readFileSync(path.join(root,sc),'utf8');
      for(const f of (m[2]||'').matchAll(/(?:^|\s)(--[a-z][\w-]*)/g))if(!src.includes(f[1]))add(i,'flag not in '+sc+': '+f[1]);
    }
  });
  return bad;
}
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// self-test: the checker must catch each kind of break and pass a good text
const none=new Set();
ok(check('docs/X.md','see [x](NOPE_NOT_HERE.md)',none).length===1,'self-test: a broken markdown link is caught');
ok(check('docs/X.md','see docs/NOPE_NOT_HERE.md for it',none).length===1,'self-test: a missing repo path is caught');
ok(check('docs/X.md','see tools/docs-links-test.js:99999',none).length===1,'self-test: a line beyond the end is caught');
ok(check('docs/X.md','`node tools/docs-links-test.js --no-such-'+'flag-xyz`',none).length===1,'self-test: an unknown flag is caught');
ok(check('docs/X.md','`node tools/no-such-tool.js`',none).length>=1,'self-test: a missing tool is caught');
ok(check('docs/X.md','see [t](../TESTING.md) and tools/docs-links-test.js:1 and `node tools/docs-links-test.js`',none).length===0,'self-test: good links pass');
// the real docs
const allowF=path.join(__dirname,'docs-links-allow.txt');
const allow=new Set(fs.existsSync(allowF)?fs.readFileSync(allowF,'utf8').split('\n').filter(l=>l&&!l.startsWith('#')):[]);
const docs=TOPDOCS.filter(exists).concat(walk(path.join(root,'docs')).map(rel).filter(f=>f.endsWith('.md')));
let bad=[];for(const d of docs)bad=bad.concat(check(d,fs.readFileSync(path.join(root,d),'utf8'),allow));
ok(docs.length>40,'scanned '+docs.length+' docs');
ok(bad.length===0,'no broken link, path, line reference, tool or flag in the docs'+(bad.length?':\n  '+bad.join('\n  '):''));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
