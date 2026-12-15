// Preset catalog vs docs. Presets live in Presets.kt (builtin) = filters/filters.json presets; README.md is the only user-facing description (screenshot docs/screenshots/dark-topics-en.jpg shows names + modes).
// There is no per-preset channel list: presets carry keywords only (Preset(id, show, keywords)).
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const R=p=>fs.readFileSync(path.join(root,p),'utf8');
const kt=R('app/src/main/java/com/ytfocus/app/inject/Presets.kt'),readme=R('docs/GUIDE.md'),en=R('app/src/main/res/values/strings.xml');
const J=JSON.parse(R('filters/filters.json')).presets;
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}else console.log('ok',m)};
const P=[...kt.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g)].map(m=>({id:m[1],show:m[2]==='true',kws:[...m[3].matchAll(/"([^"]*)"/g)].map(x=>x[1])}));
chk(P.map(p=>p.id).join()==='code,study,games,drama','the catalog is code, study, games, drama (4 presets)');
chk(!/Preset\([^)]*channels/.test(kt),'presets have no channel lists');
for(const p of P){const j=J.find(x=>x.id===p.id);chk(j&&j.show===p.show&&JSON.stringify(j.keywords)===JSON.stringify(p.kws),p.id+': Presets.kt == filters.json ('+p.kws.length+' keywords, '+(p.show?'Show only':'Hide')+')')}
const name=id=>new RegExp('name="preset_'+id+'">([^<]*)<').exec(en)[1];
chk(new RegExp('Presets: '+name('code')+' and '+name('study')+' \\(Show only\\), '+name('games')+' and '+name('drama')+' \\(Hide\\)').test(readme),'README line "Presets: ..." names and modes equal the strings and Presets.kt modes');
const gm=P.find(p=>p.id==='games').kws[0];
for(const w of ['dev','devlog','engine','unity','unreal','godot','code','coding','programming','python','lam','jam','tutorial'])chk(gm.includes('!='+w),'README games exclusion "'+w+'" is in the games keyword');
for(const w of ['geometry nodes','blueprint'])chk(P.find(p=>p.id==='code').kws.some(k=>k.replace(/^=/,'').startsWith(w)),'README says the code preset has "'+w+'"');
chk(!P.find(p=>p.id==='code').kws.some(k=>/^=?blender/.test(k)),'README says a bare "Blender" is not in the code preset');
// stale doc sentence: Topics.append refuses a 101st topic
chk(!/A 101st topic is written and then cut when read/.test(readme),'README no longer says a 101st topic is written (append refuses at MAX_TOPICS)');
chk(/256 KiB/.test(readme)&&/keyword box/.test(readme)&&/MAX_BOX|per box|box is cut|the box is cut/i.test(readme),'README size limits mention the box char budget (KeywordText.MAX_BOX_CHARS)');
console.log(bad?'FAILED '+bad:'PASS');process.exit(bad?1:0);
