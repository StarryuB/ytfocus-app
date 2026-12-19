// row-uncapped: Entry and Toggle rows wrap title and note without a line cap (HexAtoms RowTitle: Label lines = Int.MAX_VALUE, so no ellipsis at font scale 2.0). One reviewed exception: the topics list caps a typed topic name at 2 lines via Entry's titleLines parameter (the full name stays on the topic edit page); no other row may cap, and the old noteLines parameter is gone for good. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const ui=path.join(R,'app/src/main/java/com/ytfocus/app/ui');
const rd=f=>fs.readFileSync(path.join(ui,f),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const fn=(src,sig)=>{const i=src.indexOf(sig);if(i<0)return'';const j=src.indexOf('\n@Composable',i+1);return src.substring(i,j<0?src.length:j);};
const atoms=rd('HexAtoms.kt');
const rt=(atoms.match(/private fun RowScope\.RowTitle\([^)]*\)[\s\S]*?\n\}/)||[''])[0];
ck('RowTitle found',rt.length>0);
ck('RowTitle takes title, note and an optional muted flag',/RowTitle\(title: String, note: String\?(, muted: Boolean = false)?\) \{/.test(rt));
ck('RowTitle title Label is uncapped',/Label\(title,[^\n]*lines = Int\.MAX_VALUE\)/.test(rt));
ck('RowTitle note Label is uncapped',/Label\(note,[^\n]*lines = Int\.MAX_VALUE\)/.test(rt));
ck('no finite lines in RowTitle',![...rt.matchAll(/lines = (\d+)/g)].length);
ck('noteLines is gone for good',!/noteLines/.test(atoms));
const entry=fn(atoms,'fun Entry('),toggle=fn(atoms,'fun Toggle(');
ck('Entry offers titleLines, default uncapped',/titleLines: Int = Int\.MAX_VALUE/.test(entry));
ck('titleLines lives only inside Entry',(atoms.match(/titleLines/g)||[]).length===(entry.match(/titleLines/g)||[]).length&&(entry.match(/titleLines/g)||[]).length>0);
ck('Toggle has no titleLines',!/titleLines/.test(toggle));
let per={};let all='';for(const f of fs.readdirSync(ui))if(f.endsWith('.kt')){const s=rd(f);per[f]=s;all+=s;}
ck('no caller passes noteLines',!/noteLines/.test(all));
const topics=per['TopicsUi.kt']||'';
ck('only the topics list passes titleLines',Object.keys(per).every(f=>f==='TopicsUi.kt'||f==='HexAtoms.kt'||!/titleLines/.test(per[f])));
ck('the exception is the topics row, capped at 2',(topics.match(/titleLines = 2/g)||[]).length===1&&(topics.match(/titleLines/g)||[]).length===1&&/Entry\(Topics\.displayName[\s\S]{0,900}?titleLines = 2/.test(topics));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
