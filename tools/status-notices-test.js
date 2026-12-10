// status-notices: "Pages shown without filtering", "Filtering skipped" and "Secure DNS blocked" are Attention items of tier 3 (Status page only, never on Home).
// They were mapped to `-> {}` in attentionSet, so the Status page never drew them although HomeNoticeLabel has the three branches. Source-text test (gradle paused).
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const ha=rd('app/src/main/java/com/ytfocus/app/ui/HomeAttention.kt'),hs=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const en=ha.match(/enum class Attn\(val tier: Int\) \{([\s\S]*?)\n\}/);
ck('scan: found the Attn enum',!!en);
for(const k of ['PAGE_SKIPPED','DOH_BLOCKED','JSON_SKIPPED']){
  ck(k+' is a tier 3 Attn item',!!en&&new RegExp('\\b'+k+'\\(3\\)').test(en[1]));
  ck('attentionSet maps HomeNotice.'+k+' to Attn.'+k,new RegExp('HomeNotice\\.'+k+' -> add\\(Attn\\.'+k+'\\)').test(ha));
  ck('AttentionRow draws Attn.'+k,new RegExp('Attn\\.'+k+'\\b[^\\n]*->').test(hs.slice(hs.indexOf('private fun AttentionRow'))));
}
ck('no HomeNotice maps to an empty branch except CA',!/HomeNotice\.(PAGE_SKIPPED|JSON_SKIPPED|DOH_BLOCKED)(,\s*HomeNotice\.\w+)*\s*-> \{\}/.test(ha));
ck('Home picks tier < 3 only',/attnTier\(it, certExpired\) < 3/.test(ha));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
