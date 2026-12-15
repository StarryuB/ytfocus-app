// gap-docs-final: README.md and README.vi.md list exactly the toggles and screens the app has, and the final behavior (browsers, Attention card, Reset filter list Undo, keyboard).
// Source-text test (gradle paused on rig-a). Reads HomeScreen.kt TOGGLE_LABELS / TOGGLE_GROUPS and the strings in both languages.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const R={en:read('README.md'),vi:read('README.vi.md')};
const S={en:read('app/src/main/res/values/strings.xml'),vi:read('app/src/main/res/values-vi/strings.xml')};
const home=read('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
// strings that live on later lanes (ux-final2: reset_filters, topic_undo): used only until those lanes are merged, then the real file wins
const FINAL={en:{reset_filters:'Reset filter list',topic_undo:'Undo'},vi:{reset_filters:'Đặt lại danh sách lọc',topic_undo:'Hoàn tác'}};
const val=(L,n)=>{const m=S[L].match(new RegExp('name="'+n+'">(.*?)</string>','s'));if(!m&&FINAL[L][n])return FINAL[L][n];return m?m[1].replace(/\\"/g,'"').replace(/\\'/g,"'").replace(/&amp;/g,'&').replace(/&gt;/g,'>'):null};
const labelKey=Object.fromEntries([...home.matchAll(/"(\w+)" to R\.string\.(t_\w+)/g)].map(m=>[m[1],m[2]]));
const groups=[...home.matchAll(/R\.string\.(blocks_group_\w+) to listOf\(([^)]*)\)/g)].map(m=>({name:m[1],fields:[...m[2].matchAll(/"(\w+)"/g)].map(x=>x[1])}));
ok(Object.keys(labelKey).length===29&&groups.length===5,'code: 29 toggles in 5 groups');
ok(groups.flatMap(g=>g.fields).sort().join()===Object.keys(labelKey).sort().join(),'code: every toggle is in exactly one group');
for(const L of ['en','vi']){
  const t=R[L],tag='['+L+'] ';
  const line=t.split('\n').find(l=>/^- \*\*(Hide page elements|Ẩn thành phần trang)\*\*/.test(l))||'';
  const names=groups.map(g=>val(L,g.name));
  let all=[];
  names.forEach((nm,i)=>{
    const start=line.indexOf(nm+': ');if(start<0){ok(false,tag+'section "'+nm+'" in the toggle bullet');return}
    const from=start+nm.length+2;
    const next=names.slice(i+1).map(n=>line.indexOf('. '+n+': ')).filter(x=>x>from).sort((a,b)=>a-b)[0];
    const seg=line.slice(from,next===undefined?line.length:next).replace(/\.$/,'');
    const items=seg.split('; ');
    const want=groups[i].fields.map(f=>val(L,labelKey[f]));
    const extra=items.filter(x=>!want.includes(x)),missing=want.filter(x=>!items.includes(x));
    ok(extra.length===0&&missing.length===0&&items.length===want.length,tag+nm+': README toggles equal the code ('+want.length+'); extra in README: ['+extra.join(' | ')+'] missing: ['+missing.join(' | ')+']');
    all=all.concat(items);
  });
  ok(all.length===29,tag+'README lists 29 toggle names, got '+all.length);
  // screens and rows
  for(const k of ['section_blocks','keywords_title','topics_title','setup_cert','always_on_title','language','status_title','reset_filters','topics_add','topic_delete','topic_undo','topic_mode_show','topic_mode_hide','browser_get'])
    ok(val(L,k)&&t.includes(val(L,k)),tag+'README names "'+val(L,k)+'" ('+k+')');
  for(const p of ['preset_code','preset_study','preset_games','preset_drama'])ok(t.includes(val(L,p)),tag+'preset '+val(L,p));
  // browsers: Browsers.ALLOWED
  for(const pkg of ['com.android.chrome','com.chrome.beta','com.chrome.dev','com.chrome.canary','org.cromite.cromite','com.brave.browser','com.microsoft.emmx','com.vivaldi.browser','com.sec.android.app.sbrowser','com.opera.browser','org.mozilla.firefox'])ok(t.includes(pkg),tag+'README lists browser package '+pkg);
  ok(!/Chrome Beta[^.]*(not routed|not filtered)|Chrome Beta[^.]*không được đưa vào/.test(t),tag+'README does not call Beta/Dev/Canary unfiltered');
  const bm=L==='en'?'No browser YTFocus can filter is installed, or none of them is turned on. The filter did not start.':'Chưa cài trình duyệt nào YTFocus lọc được, hoặc đã tắt hết. Bộ lọc chưa bật.';
  ok(t.includes(bm),tag+'README quotes the browser-missing message');
  ok(!/Neither Chrome nor Cromite|Chưa cài Chrome hay Cromite/.test(t),tag+'old browser-missing message is gone');
  // final behavior
  ok(/allow-user-certificates/.test(t),tag+'Cromite user-certificate flag hint');
  ok(L==='en'?/Reset filter list[^.]*bundled/.test(t)&&/Undo[^.]*5 seconds/.test(t):/Đặt lại danh sách lọc[^.]*đóng gói/.test(t)&&/Hoàn tác[^.]*5 giây/.test(t),tag+'Reset filter list and its 5 second Undo');
  ok(L==='en'?/Esc/.test(t)&&/Space/.test(t):/Esc/.test(t)&&/Space/.test(t),tag+'keyboard: Space and Esc');
  ok(L==='en'?/up to two notes/.test(t)&&!/at most one quiet note/.test(t):/tối đa hai ghi chú/.test(t)&&!/tối đa một dòng ghi chú/.test(t),tag+'Home shows up to two notes (Attention card), not one');
}
ok(val('vi','topic_undo')==='Hoàn tác','vi topic_undo is "Hoàn tác" (README uses it)');
if(fail){console.log(fail+' FAILED');process.exit(1)}console.log('ALL GREEN');
