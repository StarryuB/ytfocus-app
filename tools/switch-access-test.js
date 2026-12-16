// a11y-switch-access: every tap target is a semantic clickable/toggleable with a Role; none is built from pointerInput. Source model, no Switch Access run.
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app');
const walk=d=>fs.readdirSync(d,{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(path.join(d,e.name)):e.name.endsWith('.kt')?[path.join(d,e.name)]:[]);
const files=walk(ui);
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const lines=[];for(const f of files)fs.readFileSync(f,'utf8').split('\n').forEach((l,i)=>{if(!/^\s*(import|\/\/|\*|\/\*)/.test(l))lines.push({f:path.basename(f),n:i+1,l});});
const hits=lines.filter(x=>/\.(clickable|toggleable|selectable|combinedClickable)\(/.test(x.l));
ck('6 tap-target sites found ('+hits.map(x=>x.f+':'+x.n).join(' ')+')',hits.length===6);
for(const h of hits)ck(h.f+':'+h.n+' has a Role',/role = (Role\.\w+|role)\b/.test(h.l));
ck('no combinedClickable / selectable (no long-press-only action)',!hits.some(h=>/combinedClickable|selectable/.test(h.l)));
ck('no pointerInput / detectTapGestures / pointerInteropFilter',!lines.some(x=>/pointerInput|detectTapGestures|detectDragGestures|pointerInteropFilter/.test(x.l)));
ck('no onClickLabel anywhere (default "activate" is spoken; custom labels would be new text)',!lines.some(x=>/onClickLabel|onLongClickLabel/.test(x.l)));
ck('Toggle is Role.Switch',lines.some(x=>x.f==='HexAtoms.kt'&&/toggleable\(on, enabled = enabled, role = Role\.Switch/.test(x.l)));
ck('single-choice rows are Role.RadioButton (Topics show/hide x2 in the source, plus the one Settings row drawn per Languages.all entry)',lines.filter(x=>/role = Role\.RadioButton/.test(x.l)).length===3&&lines.some(x=>/Languages\.all\.forEachIndexed/.test(x.l)));
ck('Back target is 48 dp',/Box\(Modifier\.size\(48\.dp\)(\.then\(if \(backFocus != null\) Modifier\.focusRequester\(backFocus\) else Modifier\))?\.spaceActivates\(back\)\.clickable\(role = Role\.Button/.test(lines.filter(x=>x.f==='Page.kt').map(x=>x.l).join('\n')));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
