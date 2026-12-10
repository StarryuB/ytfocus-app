// Builds docs/a11y-device-checks.md and docs/a11y-device-checks.vi.md from the spec below and the two strings.xml files, so every quoted line is the real app text.
// Usage: node tools/a11y-device-checklist.js            writes both docs
//        require('./a11y-device-checklist.js').build()  returns {en, vi, steps} (used by the test)
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');const res=p=>path.join(root,'app/src/main/res',p);
const S=(k,...a)=>({k,a}), sys=w=>({sys:w}), alt=(...ks)=>({alt:ks.map(k=>S(k))}), lit=k=>({k,a:[]});
const K=k=>({k}); const H=sys('heading'),B=sys('button');
const screens=['Setup','Home','Settings','Topics','Status'];
const steps=[
 {n:'Setup',src:['SetupScreen.kt'],
  do:{en:'Clear the app data (phone Settings, Apps, YTFocus, Storage) and open YTFocus. Swipe right from the top.',vi:'Xóa dữ liệu ứng dụng (Cài đặt điện thoại, Ứng dụng, YTFocus, Bộ nhớ) rồi mở YTFocus. Vuốt phải từ trên xuống.'},
  auto:[],says:[[S('setup_t1'),H],[S('setup_step_of',1,4)],[S('setup_b1')],[S('setup_allow'),B],[S('setup_skip'),B]]},
 {n:'Setup',src:['SetupScreen.kt'],
  do:{en:'Double tap {setup_allow} and allow notifications. Then swipe right through the new step.',vi:'Nhấn đúp {setup_allow} và cho phép thông báo. Sau đó vuốt phải qua bước mới.'},
  auto:[[S('setup_b2')]],says:[[S('setup_t2'),H],[S('setup_step_of',2,4)],[S('setup_open_settings'),B],[S('setup_skip'),B]]},
 {n:'Setup',src:['SetupScreen.kt'],
  do:{en:'Install the certificate (or tap {setup_skip}), come back to the app and swipe right through the step.',vi:'Cài chứng chỉ (hoặc chạm {setup_skip}), quay lại ứng dụng và vuốt phải qua bước này.'},
  auto:[[S('setup_b3')]],says:[[S('setup_t3'),H],[S('setup_step_of',3,4)],[S('setup_start'),B]]},
 {n:'Setup',src:['SetupScreen.kt'],
  do:{en:'Double tap {setup_start}, then Cancel on the Android VPN dialog. Swipe right.',vi:'Nhấn đúp {setup_start}, rồi chọn Hủy trên hộp thoại VPN của Android. Vuốt phải.'},
  auto:[[S('vpn_denied')]],says:[[S('vpn_try_again'),B]]},
 {n:'Setup',src:['SetupScreen.kt'],
  do:{en:'Double tap {vpn_try_again} and tap OK on the Android dialog. Swipe right through the battery step.',vi:'Nhấn đúp {vpn_try_again} và chạm OK trên hộp thoại Android. Vuốt phải qua bước pin.'},
  auto:[],says:[[S('setup_t4'),H],[S('setup_step_of',4,4)],[S('setup_allow_unrestricted'),B],[S('setup_skip'),B]]},
 {n:'Setup',src:['SetupScreen.kt'],
  do:{en:'Tap {setup_skip} (or finish battery settings and come back). Swipe right on the last step.',vi:'Chạm {setup_skip} (hoặc làm xong cài đặt pin rồi quay lại). Vuốt phải ở bước cuối.'},
  auto:[[S('setup_b5')]],says:[[S('setup_t5'),H],[S('setup_step_of',4,4)],[S('setup_finish'),B]]},
 {n:'Home',src:['HomeScreen.kt'],
  do:{en:'Double tap {setup_finish}. On Home, swipe right from the top.',vi:'Nhấn đúp {setup_finish}. Ở màn hình chính, vuốt phải từ trên xuống.'},
  auto:[],says:[[lit('app_name')],[alt('vpn_stopped','vpn_running')],[alt('start_filter','stop_filter'),B]]},
 {n:'Home',src:['HomeScreen.kt'],
  do:{en:'Keep swiping right through the rows. The number after a name is a count.',vi:'Tiếp tục vuốt phải qua các hàng. Số sau tên là số đếm.'},
  auto:[],says:[[S('section_blocks'),{sys:'a number'},B],[S('keywords_title'),{sys:'a number'},B],[S('topics_title'),{sys:'a number'},B],[S('setup_cert'),B],[S('always_on_title'),alt('always_on_off','always_on_on'),B],[S('language'),alt('language_en','language_vi'),B]]},
 {n:'Home',src:['HomeScreen.kt','Page.kt'],
  do:{en:'Double tap the first row. Swipe right from the top.',vi:'Nhấn đúp hàng đầu tiên. Vuốt phải từ trên xuống.'},
  auto:[],says:[[S('back_label'),B],[S('section_blocks'),H]]},
 {n:'Settings',src:['SettingsScreen.kt','Page.kt'],
  do:{en:'Go Back, double tap the {language} row, swipe right from the top.',vi:'Quay lại, nhấn đúp hàng {language}, vuốt phải từ trên xuống.'},
  auto:[],says:[[S('back_label'),B],[S('language'),H],[S('language_en'),sys('selected, on the active language')],[S('language_vi'),sys('selected, on the active language')],[S('reset_filters'),B]]},
 {n:'Settings',src:['SettingsScreen.kt'],
  do:{en:'This changes your filters, so tap {topic_undo} right after. Double tap {reset_filters}.',vi:'Việc này đổi bộ lọc của bạn, nên chạm {topic_undo} ngay sau đó. Nhấn đúp {reset_filters}.'},
  auto:[],says:[[S('filters_reset_done'),S('topic_undo'),B]]},
 {n:'Topics',src:['TopicsUi.kt','Page.kt'],
  do:{en:'Go Back to Home, double tap the {topics_title} row, swipe right from the top. Your own topics come before Presets.',vi:'Quay lại màn hình chính, nhấn đúp hàng {topics_title}, vuốt phải từ trên xuống. Các chủ đề của bạn nằm trước {topics_presets}.'},
  auto:[],says:[[S('back_label'),B],[S('topics_title'),H],[S('topics_presets'),H],[S('preset_only_show',K('preset_code')),S('topic_mode_show'),alt('preset_state_add','preset_state_added')],[S('topics_add'),B]]},
 {n:'Topics',src:['TopicsUi.kt','Page.kt'],
  do:{en:'Double tap {topics_add}. Swipe right through the editor from the top. The editor order is: name, Show only, Hide, the switch, Delete, Keywords, Channels, then the syntax row.',vi:'Nhấn đúp {topics_add}. Vuốt phải qua trình sửa từ trên xuống. Thứ tự trong trình sửa: tên, hai hàng chế độ, công tắc, nút xóa, từ khóa, kênh, rồi hàng cú pháp.'},
  auto:[],says:[[S('back_label'),B],[S('topic_edit_title'),H],[S('topic_name'),H],[sys('edit box, with no name of its own')],[S('topic_mode_show'),sys('radio button, selected on the active one')],[S('topic_mode_hide'),sys('radio button, selected on the active one')],[S('topic_on_named',K('topic_new_name')),sys('switch')],[S('topic_on_disabled')],[S('topic_delete'),B],[S('topic_keywords'),H],[sys('edit box, with no name of its own')],[S('topic_channels'),H],[sys('edit box, with no name of its own')]]},
 {n:'Topics',src:['TopicsUi.kt'],
  do:{en:'Swipe right to the box under {topic_keywords}, double tap it and type remix!x. Do not move focus.',vi:'Vuốt phải tới ô dưới {topic_keywords}, nhấn đúp và gõ remix!x. Đừng di chuyển focus.'},
  auto:[[S('kw_warn_glued_bang',1)]],says:[]},
 {n:'Topics',src:['TopicsUi.kt'],
  do:{en:'Swipe left up to the switch (the keyword is saved now), then swipe right to the last row and double tap it.',vi:'Vuốt trái lên công tắc (từ khóa đã được lưu), rồi vuốt phải tới hàng cuối và nhấn đúp.'},
  auto:[],says:[[S('topic_on_named',K('topic_new_name')),sys('switch'),sys('on or off')],[S('topic_syntax_title'),alt('a11y_collapsed','a11y_expanded'),B]]},
 {n:'Topics',src:['TopicsUi.kt'],
  do:{en:'Swipe left to the name box and type Test. Then swipe right to {topic_delete} (it comes before Keywords) and double tap it.',vi:'Vuốt trái tới ô tên và gõ Test. Sau đó vuốt phải tới {topic_delete} (nằm trước từ khóa) và nhấn đúp.'},
  auto:[[S('topic_deleted','Test')]],says:[[S('topic_undo'),B]]},
 {n:'Status',src:['HomeScreen.kt','Page.kt'],
  do:{en:'Turn the filter on and do not open YouTube. On Home double tap the {status_title} row (it shows when there are notices). Swipe right from the top.',vi:'Bật bộ lọc và đừng mở YouTube. Ở màn hình chính nhấn đúp hàng {status_title} (hàng này chỉ hiện khi có ghi chú). Vuốt phải từ trên xuống.'},
  auto:[],says:[[S('back_label'),B],[S('status_title'),H],[S('attn_no_pages')]]},
];
function unx(s){return s.replace(/&lt;/g,'<').replace(/&gt;/g,'>').replace(/&quot;/g,'"').replace(/&amp;/g,'&').replace(/\\n/g,'\n').replace(/\\'/g,"'").replace(/\\"/g,'"');}
function load(en,vi){const f=x=>{const o={};for(const m of x.matchAll(/<string name="(\w+)"[^>]*>([^<]*)<\/string>/g))o[m[1]]=unx(m[2]);return o;};return {en:f(en),vi:f(vi)};}
function say(str,k,a){a=a.map(x=>x&&x.k?say(str,x.k,[]):x);const t=str[k];if(t==null)throw new Error('missing string '+k);const n=new Set([...t.matchAll(/%(\d)\$[sd]/g)].map(m=>m[1])).size;if(n!==a.length)throw new Error(k+': '+n+' placeholders, '+a.length+' args');return t.replace(/%(\d)\$[sd]/g,(_,i)=>String(a[i-1]));}
function item(str,it){if(it.sys)return '*'+it.sys+'*';if(it.alt)return it.alt.map(x=>'"'+say(str,x.k,x.a)+'"').join(' or ');return '"'+say(str,it.k,it.a)+'"';}
function keysOf(it){const ak=x=>(x.a||[]).filter(y=>y&&y.k).map(y=>y.k);return it.alt?it.alt.flatMap(x=>[x.k,...ak(x)]):it.k?[it.k,...ak(it)]:[];}
function doText(str,t){return t.replace(/\{(\w+)\}/g,(_,k)=>{if(str[k]==null)throw new Error('missing string '+k);return '"'+str[k]+'"';});}
function doKeys(s){return [...(s.do.en+' '+s.do.vi).matchAll(/\{(\w+)\}/g)].map(m=>m[1]);}
function group(str,g){return g.map(i=>item(str,i)).join(', ');}
function cell(str,s,lang){const out=[];if(s.auto.length)out.push((lang==='vi'?'Tự đọc: ':'Said by itself: ')+s.auto.map(g=>group(str,g)).join(' / '));if(s.says.length)out.push((lang==='vi'?'Vuốt: ':'Swipe: ')+s.says.map(g=>group(str,g)).join(' / '));return out.join('<br>').replace(/\|/g,'/');}
const T={en:{h:'# Phone check with TalkBack',intro:['Check by hand on a real phone. No computer needed.','1. Turn on TalkBack: phone Settings, Accessibility, TalkBack. Swipe right for the next item, swipe left for the previous one, double tap to press.','2. Do each row in order. The two columns show what the app should say with the app language set to English, then to Vietnamese (Home, Language row).','3. Words in *italics* (button, heading, edit box, switch, selected) are said by TalkBack itself, in the phone language. Everything in quotes is the app text.','4. If you hear something different, write it in the last column. Silence is a fail.'],cols:['#','Do','App in English says','App in Vietnamese says','What I heard'],scr:{Setup:'Setup',Home:'Home',Settings:'Settings',Topics:'Topics',Status:'Status'},note:'Not heard on a phone yet. Every quoted line is read from the app strings when this page is built.'},
 vi:{h:'# Kiểm tra bằng TalkBack trên điện thoại',intro:['Kiểm tra bằng tay trên điện thoại thật. Không cần máy tính.','1. Bật TalkBack: Cài đặt điện thoại, Hỗ trợ tiếp cận, TalkBack. Vuốt phải để sang mục kế tiếp, vuốt trái để về mục trước, nhấn đúp để bấm.','2. Làm từng hàng theo thứ tự. Hai cột cho thấy ứng dụng phải đọc gì khi ngôn ngữ ứng dụng là tiếng Anh, rồi tiếng Việt (màn hình chính, hàng Ngôn ngữ).','3. Chữ *in nghiêng* (button, heading, edit box, switch, selected) do chính TalkBack đọc, theo ngôn ngữ của điện thoại. Mọi chữ trong ngoặc kép là chữ của ứng dụng.','4. Nếu nghe khác, ghi lại vào cột cuối. Im lặng là không đạt.'],cols:['#','Làm','Ứng dụng tiếng Anh đọc','Ứng dụng tiếng Việt đọc','Tôi nghe thấy'],scr:{Setup:'Cài đặt ban đầu',Home:'Màn hình chính',Settings:'Cài đặt',Topics:'Chủ đề',Status:'Trạng thái'},note:'Chưa nghe thử trên điện thoại. Mọi dòng trong ngoặc kép được đọc từ chuỗi của ứng dụng khi tạo trang này.'}};
function render(lang,str){const t=T[lang];const L=[t.h,'',...t.intro.map(x=>x),'',t.note,''];let n=0,cur='';
 for(const s of steps){n++;if(s.n!==cur){cur=s.n;L.push('','## '+t.scr[cur],'','| '+t.cols.join(' | ')+' |','| '+t.cols.map(()=>'---').join(' | ')+' |');}
  L.push('| '+n+' | '+doText(str[lang],s.do[lang]).replace(/\|/g,'/')+' | '+cell(str.en,s,lang)+' | '+cell(str.vi,s,lang)+' |  |');}
 return L.join('\n')+'\n';}
function build(strings){const str=strings||load(fs.readFileSync(res('values/strings.xml'),'utf8'),fs.readFileSync(res('values-vi/strings.xml'),'utf8'));return {en:render('en',str),vi:render('vi',str),steps,str};}
module.exports={build,load,steps,keysOf,doKeys};
if(require.main===module){const b=build();fs.writeFileSync(path.join(root,'docs/a11y-device-checks.md'),b.en);fs.writeFileSync(path.join(root,'docs/a11y-device-checks.vi.md'),b.vi);console.log('wrote 2 docs,',steps.length,'steps');}
