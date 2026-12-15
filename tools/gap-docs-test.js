// gap-docs: docs/GUIDE.md matches the app. Source-text test (gradle paused on rig-a).
// The Vietnamese twin (GUIDE.vi.md) was removed with the other Vietnamese documents, so the
// EN/VI parity half of this test is gone; the English checks stay.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const R={en:read('docs/GUIDE.md')};
const home=read('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const sEn=read('app/src/main/res/values/strings.xml'),sVi=read('app/src/main/res/values-vi/strings.xml');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const val=(s,n)=>{const m=s.match(new RegExp('name="'+n+'">(.*?)</string>','s'));return m?m[1].replace(/\\"/g,'"'):null};
/* the Home label map covers 29 toggles; whitelistOn is switched on its own page and uses its label there */
const toggles=[...home.matchAll(/"(\w+)" to R\.string\.t_\w+/g)].length;
const groups=[...home.matchAll(/R\.string\.(blocks_group_\w+) to listOf/g)].map(m=>m[1]);
ok(toggles===29,'the Home label map has 29 toggles (whitelistOn is switched on its own page), got '+toggles);
ok(groups.length===5,'code has 5 sections, got '+groups.length);
for(const L of ['en']){
  const t=R[L], tag='['+L+'] ';
  const n=[...t.matchAll(/(\d+) (toggles|công tắc)/g)].map(m=>+m[1]);
  /* the app's toggle count (Config.TOGGLE_FIELDS), which is one more than the Home label map: whitelistOn lives on its own page */
  const cfgN=[...read('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt').match(/val TOGGLE_FIELDS = listOf\(([\s\S]*?)\n        \)/)[1].matchAll(/"(\w+)"/g)].length;
  ok(n.length>=1&&n.every(x=>x===cfgN),tag+'every toggle count in README equals code ('+cfgN+'), got '+n);
  const bullets=t.split('\n').filter(l=>/^- \*\*(Hide page elements|Ẩn thành phần trang)\*\*/.test(l));
  ok(bullets.length===1,tag+'exactly one "Hide page elements" bullet, got '+bullets.length);
  const lines=t.split('\n').filter(l=>l.length>60);
  const dup=lines.filter((l,i)=>lines.indexOf(l)!==i);
  ok(dup.length===0,tag+'no duplicated long lines');
  const lead=l=>l.replace(/[:.].*$/,'');
  const starts=t.split('\n').filter(l=>/^\*\*(Topics|Chủ đề)\*\*:/.test(l));
  ok(starts.length===1,tag+'one Topics usage paragraph, got '+starts.length);
  ok(/^## /m.test(t)&&true,tag+'has sections');
  for(const g of groups){const nm=val(L==='en'?sEn:sVi,g);ok(nm&&t.includes(nm),tag+'section name "'+nm+'" listed');}
  for(const p of ['preset_code','preset_study','preset_games','preset_drama']){const nm=val(L==='en'?sEn:sVi,p);ok(nm&&t.includes(nm),tag+'preset "'+nm+'" listed');}
  // tokens from setup_cert_steps_14 as decided for the label work (D2/D3) (both menu names; Google path, support.google.com/pixelphone/answer/2844832)
  const caEn=['Settings > Security & privacy > More security & privacy (or More security settings) > Encryption & credentials > Install a certificate > CA certificate > Install anyway'];
  const caVi=['Cài đặt > Bảo mật và quyền riêng tư > Các chế độ khác về bảo mật và quyền riêng tư (hoặc Chế độ cài đặt bảo mật khác) > Mã hóa và thông tin xác thực > Cài đặt chứng chỉ > Chứng chỉ CA > Vẫn cài đặt'];
  for(const s of (L==='en'?caEn:caVi))ok(t.includes(s),tag+'Android 14+ CA path equals the ca-paths path');
  ok(L==='en'?/administrator of this device[^.]*blocked/.test(t):/quản trị viên của thiết bị[^.]*chặn/.test(t),tag+'admin-block hint (cert_admin_hint) present');
  ok(!/\blane\b|nhánh|\b[0-9a-f]{7}\b/.test(t.replace(/`[^`]*`/g,'')),tag+'README names no lane, branch or SHA');
  ok(!/^(Screenshots|Ảnh chụp):.*1\.16/m.test(t),tag+'screenshot caption has no version number');
  ok(/com\.chrome\.beta/.test(t)&&/com\.chrome\.dev/.test(t)&&/com\.chrome\.canary/.test(t),tag+'Chrome Beta, Dev and Canary listed as filtered browsers');
  ok(/work profile|hồ sơ công việc/i.test(t),tag+'work profile limitation present');
  ok(/DNS-over-HTTPS|DoH/.test(t),tag+'DoH blocked limitation present');
  ok(/Wi-?Fi proxy|proxy Wi-?Fi/i.test(t),tag+'Wi-Fi proxy limitation present');
}
const cnt=(t,re)=>(t.match(re)||[]).length;
const _shapeUnused=t=>({h2:cnt(t,/^## /gm),num:cnt(t,/^\d+\. /gm),bul:cnt(t,/^\s*- /gm),row:cnt(t,/^\|/gm),code:cnt(t,/^```/gm),bold:cnt(t,/^\*\*[^*]+\*\*/gm)});
if(fail){console.log(fail+' FAILED');process.exit(1)}console.log('ALL GREEN');
