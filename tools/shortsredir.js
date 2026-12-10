// extracts the channel-shorts regexp from injection.js and checks it
const src=require('fs').readFileSync(__dirname+'/../app/src/main/assets/injection.js','utf8');
const m=src.match(/var c = location\.pathname\.match\((\/.*\/)\);/); if(!m){console.log('FAIL regexp not found');process.exit(1)}
const re=eval(m[1]); let bad=0;
const t=(p,exp)=>{const r=p.match(re); const got=r?r[1]+'/videos':null; if(got!==exp){bad++;console.log('FAIL',p,got,exp)}};
t('/@YouTube/shorts','/@YouTube/videos'); t('/@a.b-c/shorts/','/@a.b-c/videos'); t('/channel/UC123/shorts','/channel/UC123/videos');
t('/c/foo/shorts','/c/foo/videos'); t('/user/foo/shorts','/user/foo/videos'); t('/@YouTube/videos',null); t('/@YouTube',null); t('/results',null); t('/@YouTube/shorts/x',null);
console.log(bad?bad+' failed':'ok 9 cases'); process.exit(bad?1:0);
