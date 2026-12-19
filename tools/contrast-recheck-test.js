// a11y-contrast-recheck: runs tools/contrast-recheck.py on the real colors.xml (exit 0, 15 required pairs per theme, none low) and on copies with a weakened colour (must exit 1).
const cp=require('child_process'),fs=require('fs'),os=require('os'),path=require('path');
const root=path.join(__dirname,'..');let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const run=cwd=>cp.spawnSync('python3',[path.join(root,'tools/contrast-recheck.py'),'--check'],{cwd,encoding:'utf8'});
const r=run(root);
ck('real tables: exit 0',r.status===0);
ck('both themes list 19 required pairs, 0 below',(r.stdout.match(/: 15 required pairs, 0 below their minimum/g)||[]).length===2);
ck('no LOW line',!/^LOW /m.test(r.stdout));
ck('every colour the code uses is defined in both themes',!/colour used but not defined/.test(r.stdout)&&/roles whose colour the code does not use: none/.test(r.stdout));
ck('self-test caught the weak palette',/selftest: weak quiet #9AA0A8 caught in [1-9]/.test(r.stdout));
const mk=(d,edit)=>{const t=fs.mkdtempSync(path.join(os.tmpdir(),'cr-'));for(const v of ['values','values-night']){fs.mkdirSync(path.join(t,'app/src/main/res',v),{recursive:true});fs.copyFileSync(path.join(root,'app/src/main/res',v,'colors.xml'),path.join(t,'app/src/main/res',v,'colors.xml'));}
  fs.cpSync(path.join(root,'app/src/main/java'),path.join(t,'app/src/main/java'),{recursive:true});fs.copyFileSync(path.join(root,'app/src/main/AndroidManifest.xml'),path.join(t,'app/src/main/AndroidManifest.xml'));
  const f=path.join(t,'app/src/main/res',d,'colors.xml');fs.writeFileSync(f,edit(fs.readFileSync(f,'utf8')));return t;};
ck('control copy (no edit): exit 0',run(mk('values',x=>x)).status===0);
ck('mutation: light quiet #9AA0A8 -> exit 1',run(mk('values',x=>x.replace(/(<color name="quiet">)#[0-9A-Fa-f]{6}/,'$1#9AA0A8'))).status===1);
ck('mutation: night quiet #2A2E35 (dark on dark) -> exit 1',run(mk('values-night',x=>x.replace(/(<color name="quiet">)#[0-9A-Fa-f]{6}/,'$1#2A2E35'))).status===1);
ck('mutation: light ink #8A8F96 -> exit 1',run(mk('values',x=>x.replace(/(<color name="ink">)#[0-9A-Fa-f]{6}/,'$1#8A8F96'))).status===1);
ck('mutation: night modifier #8A8F96 (thumb loses its track) -> exit 1',run(mk('values-night',x=>x.replace(/(<color name="modifier">)#[0-9A-Fa-f]{6}/,'$1#8A8F96'))).status===1);
ck('mutation: colour removed from night -> exit 1',run(mk('values-night',x=>x.replace(/<color name="quiet">[^\n]*\n/,''))).status!==0);
// key was the one colour nothing drew with, and this check carried a note with its would-be ratios. The switch's
// off thumb now draws with it (the reference's own off thumb), so the note is gone and the pair it is drawn in is
// measured instead. If the thumb stops drawing with it the note comes back and this case goes red.
ck('key is a used colour and its one use is measured: the off thumb on the off track (light 1.50, night 1.34)',/colours the code or XML uses: [^\n]*\bkey\b/.test(r.stdout)&&/deco\s+1\.50\s+below 3 by design\s+key on modifier/.test(r.stdout)&&/deco\s+1\.34\s+below 3 by design\s+key on modifier/.test(r.stdout));
ck('mutation: key recoloured -> the off-thumb ratio changes',!/deco\s+1\.50\s+below 3 by design\s+key on modifier/.test(run(mk('values',x=>x.replace(/(<color name="key">)#[0-9A-Fa-f]{6}/,'$1#F0F0F0'))).stdout));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
