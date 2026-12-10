// attn-live-key: each Attention row (Home card and Status page) is keyed by its Attn item, so when a row appears or goes away the rows that only shift position keep their identity and their polite live region does not read them again. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const hs=fs.readFileSync(path.join(R,'app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const live=[...hs.matchAll(/(?<!fun )AttentionLive\s*[({]/g)].length;
ck('AttentionLive is used for the Home card and the Status page (2 call sites)',live===2);
ck('Home card: the row is inside key(a)',/pick\.rows\.forEachIndexed \{ i, a ->[\s\S]{0,200}key\(a\) \{[\s\S]{0,80}AttentionLive\s*[({]/.test(hs));
ck('Status page: the row is inside key(a)',/list\.forEachIndexed \{ i, a ->[\s\S]{0,200}key\(a\) \{[\s\S]{0,80}AttentionLive\s*[({]/.test(hs));
ck('key is imported',/import androidx\.compose\.runtime\.key\b|import androidx\.compose\.runtime\.\*/.test(hs));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
