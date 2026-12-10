const fs=require('fs');const root=require('path').join(__dirname,'..');
const src=fs.readFileSync(root+'/app/src/main/assets/injection.js','utf8');
const a=src.indexOf('function norm(s)'),bi=src.indexOf('function anyKw');const b=src.indexOf('}\n',src.indexOf('return false;',bi))+2;
const F=JSON.parse(fs.readFileSync(root+'/filters/filters.json','utf8'));
const P=id=>F.presets.find(p=>p.id===id).keywords;
const mk=kw=>new Function('CFG','return (function(){function arr(x){return Array.isArray(x)?x:[];}'+src.slice(a,b)+';return function(t){return anyKw(norm(t));}})()')({keywords:kw,hideChannels:[],showKeywords:[],showChannels:[]});
const G=mk(P('games')),C=mk(P('code')),D=mk(P('drama'));
const rows=JSON.parse(fs.readFileSync(__dirname+'/preset-combo-rows.json','utf8'));
process.exitCode=0;let bad=0;
for(const [t,gHide,both] of rows){ // gHide: expect Hide Games alone hides; both: expect visible(1)/hidden(0) with Show Programming + Hide Games
 const g=G(t), c=C(t); const vis= g?0:(c?1:0);
 const e1=g?1:0; let s='';
 if(e1!==gHide){s+=' games-alone got '+e1+' want '+gHide;}
 if(both!==null && vis!==both){s+=' both got visible='+vis+' want '+both;}
 if(s){bad++;console.log('FAIL',t,s);}
}
const none=rows.length===0;
console.log((bad||none?'FAIL':'PASS')+' preset-combo: '+rows.length+' rows, '+bad+' bad'+(none?' (no rows: the rows file is empty)':''));
process.exit(bad||none?1:0);
