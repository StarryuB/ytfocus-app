/* Eval of proposed exclusions for drama "=soc" (docs/vi-proposals.md K3). 40 titles are SYNTHETIC (soc-entry-recall-test.cjs) + 4 synthetic "sốc nắng" titles; corpus is the real 2038 cards. node, not a phone. */
const fs=require('fs'),path=require('path');const {build}=require('./vi-keyword-model.cjs');const R=path.join(__dirname,'..','..')+'/';
const s2=fs.readFileSync(__dirname+'/soc-entry-recall-test.cjs','utf8');
const {drama,unrel,dr,SOC,other}=new Function('require','__dirname',s2.slice(0,s2.indexOf('const variants='))+';return {drama,unrel,dr,SOC,other}')(require,__dirname);
const sun=[['Sốc nắng khi đi biển: cách sơ cứu','Bác Sĩ Gia Đình'],['Phòng tránh sốc nắng cho trẻ mùa hè','Sống Khỏe'],['Sốc nắng nóng: dấu hiệu nhận biết','Y Học Cơ Bản'],['Bị sốc nắng khi chạy bộ','Chạy Bộ Cho Mọi Người']];
const NEW='!phan ve !dien !analyst !chuot !canh !son';
const NEW2='!phan ve !soc dien !=analyst !soc chuot !soc canh !=son !=snapdragon !=chip';
const C=SOC+' !aov !game';
const V={'A current':SOC,'C (!aov !game)':C,'C+excl':C+' '+NEW,'C+excl2 (phrases, whole words)':C+' '+NEW2,'C+excl2, drop !=nang':(C+' '+NEW2).replace(' !=nang',''),'C+excl, drop !=nang':(C+' '+NEW).replace(' !=nang',''),'C+excl, !=nang -> !=nang nong':(C+' '+NEW).replace('!=nang','!=nang nong')};
const rows=['vi','en'].flatMap(l=>fs.readFileSync(R+'tests/dom-regression/corpus/'+l+'-titles-20261207.tsv','utf8').split('\n').slice(1).filter(Boolean).map(x=>x.split('\t')));
const f=r=>r[0]+' '+r[1],fc=r=>(r[4]||'')+' '+(r[5]||'');
const baseSet=new Set(rows.filter(r=>build(other).decide(fc(r))).map(r=>r[3]+r[0]));
const out={};console.log('variant'.padEnd(34),'drama kept /20','unrelated falsely hidden /20','sốc nắng hidden /4','corpus hits via soc entry');
for(const v in V){const e=build([V[v]]);const n=s=>s.filter(r=>e.decide(f(r))).length;
 const cs=rows.filter(r=>e.decide(fc(r))&&!baseSet.has(r[3]+r[0])).length;
 out[v]={d:n(drama),u:n(unrel),s:n(sun),c:cs};console.log(v.padEnd(34),String(out[v].d).padStart(8),String(out[v].u).padStart(22),String(out[v].s).padStart(20),String(cs).padStart(16));}
const e=build([V['C+excl2 (phrases, whole words)']]);console.log('still falsely hidden by C+excl2:');for(const r of unrel)if(e.decide(f(r)))console.log('   ',r[0]);
console.log('drama still missed by C+excl2:');for(const r of drama)if(!e.decide(f(r)))console.log('   ',r[0]);
const e3=build([V['C+excl2, drop !=nang']]);console.log('with !=nang dropped, sốc nắng hidden:');for(const r of sun)if(e3.decide(f(r)))console.log('   ',r[0]);
let bad=0;const chk=(c,m)=>{if(!c){bad++;console.log('FAIL',m)}};
const E=out['C+excl2 (phrases, whole words)'];chk(E.u<out['C (!aov !game)'].u,'excl2 must reduce false hides');chk(E.d>=out['C (!aov !game)'].d-1,'excl2 must not cost more than 1 drama title');chk(out['C+excl'].d<out['C (!aov !game)'].d,'documented: the loose substring set (!dien !son !canh) DOES cost drama titles');
console.log(bad?'FAIL':'ok');process.exit(bad?1:0);
