// a11y-contrast-recheck: runs tools/contrast-recheck.py on the real colors.xml (exit 0, 19 required pairs per theme, none low) and on copies with a weakened colour (must exit 1).
const cp=require('child_process'),fs=require('fs'),os=require('os'),path=require('path');
const root=path.join(__dirname,'..');let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const run=cwd=>cp.spawnSync('python3',[path.join(root,'tools/contrast-recheck.py'),'--check'],{cwd,encoding:'utf8'});
const r=run(root);
ck('real tables: exit 0',r.status===0);
ck('both themes list 19 required pairs, 0 below',(r.stdout.match(/: 19 required pairs, 0 below their minimum/g)||[]).length===2);
ck('no LOW line',!/^LOW /m.test(r.stdout));
ck('every colour the code uses is defined in both themes',!/colour used but not defined/.test(r.stdout)&&/roles whose colour the code does not use: none/.test(r.stdout));
ck('self-test caught the weak palette',/selftest: weak quiet #9AA0A8 caught in [1-9]/.test(r.stdout));
const mk=(d,edit)=>{const t=fs.mkdtempSync(path.join(os.tmpdir(),'cr-'));for(const v of ['values','values-night']){fs.mkdirSync(path.join(t,'app/src/main/res',v),{recursive:true});fs.copyFileSync(path.join(root,'app/src/main/res',v,'colors.xml'),path.join(t,'app/src/main/res',v,'colors.xml'));}
  fs.cpSync(path.join(root,'app/src/main/java'),path.join(t,'app/src/main/java'),{recursive:true});fs.copyFileSync(path.join(root,'app/src/main/AndroidManifest.xml'),path.join(t,'app/src/main/AndroidManifest.xml'));
  const f=path.join(t,'app/src/main/res',d,'colors.xml');fs.writeFileSync(f,edit(fs.readFileSync(f,'utf8')));return t;};
ck('control copy (no edit): exit 0',run(mk('values',x=>x)).status===0);
ck('mutation: light quiet #9AA0A8 -> exit 1',run(mk('values',x=>x.replace(/(<color name="quiet">)#[0-9A-Fa-f]{6}/,'$1#9AA0A8'))).status===1);
ck('mutation: night warn #5A4020 (dark on dark) -> exit 1',run(mk('values-night',x=>x.replace(/(<color name="warn">)#[0-9A-Fa-f]{6}/,'$1#5A4020'))).status===1);
ck('mutation: light ink #8A8F96 -> exit 1',run(mk('values',x=>x.replace(/(<color name="ink">)#[0-9A-Fa-f]{6}/,'$1#8A8F96'))).status===1);
ck('mutation: night modifier #8A8F96 (thumb loses its track) -> exit 1',run(mk('values-night',x=>x.replace(/(<color name="modifier">)#[0-9A-Fa-f]{6}/,'$1#8A8F96'))).status===1);
ck('mutation: colour removed from night -> exit 1',run(mk('values-night',x=>x.replace(/<color name="quiet">[^\n]*\n/,''))).status!==0);
// the unused key colour: would-be ratios if it is ever reused (surface use passes in both themes; text on page/sheet is invisible)
ck('unused key, light: as surface under ink 17.10 / quiet 6.55 / warn 6.25; as text on page 1.04 / sheet 1.12',/note values: unused key #ffffff if reused: as text on page 1\.04, on sheet 1\.12, on ink 17\.10; as surface under ink 17\.10, under quiet 6\.55, under warn 6\.25/.test(r.stdout));
ck('unused key, night: as surface under ink 11.21 / quiet 5.76 / warn 5.41; as text on page 1.53 / sheet 1.30',/note values-night: unused key #32363d if reused: as text on page 1\.53, on sheet 1\.30, on ink 11\.21; as surface under ink 11\.21, under quiet 5\.76, under warn 5\.41/.test(r.stdout));
ck('mutation: key recoloured -> the pinned would-be ratios change',!/on page 1\.04, on sheet 1\.12/.test(run(mk('values',x=>x.replace(/(<color name="key">)#[0-9A-Fa-f]{6}/,'$1#F0F0F0'))).stdout));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
