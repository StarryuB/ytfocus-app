// Keyword and topic text boxes: edit keys, keyboard options, autofill, clipboard, size limits. Computed from source text; not run on a phone or with a real keyboard.
// Run: node tools/text-box-input-model-test.js [repo-root]
const fs=require('fs'),path=require('path');const root=process.argv[2]||path.join(__dirname,'..');
const J=path.join(root,'app/src/main/java/com/ytfocus/app/');
const files=[];(function w(d){for(const f of fs.readdirSync(d)){const p=path.join(d,f);fs.statSync(p).isDirectory()?w(p):/\.kt$/.test(f)&&files.push(p)}})(J);
const strip=t=>t.split('\n').filter(l=>!/^\s*(\/\/|\/\*|\*)/.test(l)).join('\n');
const all=files.map(f=>[f,strip(fs.readFileSync(f,'utf8'))]);
const ui=n=>strip(fs.readFileSync(J+'ui/'+n,'utf8'));
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const fields=[['HomeScreen.kt (keywords box)',ui('HomeScreen.kt'),0],['TopicsUi.kt (topic Field)',ui('TopicsUi.kt'),0],['HomeScreen.kt (whitelist box)',ui('HomeScreen.kt'),1]];
ok(all.reduce((n,[,t])=>n+(t.match(/BasicTextField\(/g)||[]).length,0)===3,'exactly 3 text boxes in the app: keyword box (Home), topic Field (Topics) and the channel whitelist box (Home)');
for(const [f,t,nth] of fields){
 const at=nth?t.indexOf('BasicTextField(',t.indexOf('BasicTextField(')+1):t.indexOf('BasicTextField(');
 const blk=t.slice(at,at+1800);
 ok(/autoCorrectEnabled = false/.test(blk)&&/KeyboardCapitalization\.None/.test(blk),f+': auto-correct off, no auto-capitalisation (a keyword is stored as typed)');
 ok(!/keyboardType|KeyboardType\./.test(blk),f+': keyboard type left at text, so Telex composition is untouched (a password type may switch composing off in some keyboards, not measured here)');
 ok(/fieldKeys\(/.test(blk),f+': Tab and Esc handled by fieldKeys');
 ok(/ImeCommit\.onValue\(it\)/.test(blk)&&/BoundedTextFieldValueSaver/.test(t),f+': composing text is not saved until committed; saved state is bounded');
}
// edit keys: fieldKeys swallows only Tab and Escape on KeyDown, so Ctrl+A, C, X, V, Z reach the box
const fk=ui('FocusRing.kt');const fkb=fk.slice(fk.indexOf('fun Modifier.fieldKeys'),fk.indexOf('fun Modifier.fieldKeys')+600);
ok(/Key\.Tab ->/.test(fkb)&&/Key\.Escape ->/.test(fkb)&&/else -> false/.test(fkb)&&!/isCtrlPressed|Key\.(A|C|X|V|Z)\b/.test(fkb),'fieldKeys handles only Tab and Escape: select all, copy, cut, paste and undo keys are left to the box');
// autofill and capture: nothing marks the boxes for autofill, no content type, no custom context menu
ok(!all.some(([,t])=>/ContentType|contentType\s*=|autofill|Autofill|importantForAutofill|TextToolbar|LocalTextToolbar|ContextMenu/.test(t.replace(/optString\("contentType"\)/g,''))),'no autofill content type, no custom text toolbar or context menu: the system menu (select all, cut, copy, paste) and no autofill hint');
// clipboard: the app never writes to it and never reads it by itself (paste is the user\'s own action in the box)
ok(!all.some(([,t])=>/ClipboardManager|ClipData|LocalClipboard|primaryClip|clipboardManager/.test(t)),'the app does not read or write the clipboard');
// paste size: the box scrolls inside itself, text is capped when saved and the saved-state bytes are bounded
const st=ui('SavedText.kt');
ok(/SAVED_TEXT_MAX_CHARS = 50_000/.test(st),'saved instance state holds at most 50,000 chars of box text');
const home=ui('HomeScreen.kt');
ok(/maxLines = 12/.test(home)&&/maxLines = if \(singleLine\) 1 else 6/.test(ui('TopicsUi.kt')),'box heights are capped (12 lines Home, 6 lines topic): a huge paste scrolls inside the box');
ok(/KeywordText\.overLimit\(/.test(home)&&/kw_truncated/.test(home),'over the line/char cap, the note is shown (cut happens when saved)');
console.log(fail?fail+' FAILED':'ALL OK');process.exit(fail?1:0);
