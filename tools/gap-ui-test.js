// gap-ui: Blocks screen. (1) toggle labels exist in EN and VI and the Toggle wraps them (no title line cap) instead of a one-line character budget; the fit at fontScale 2.0 is measured by LinesAtLargeFontTest;
// (2) toggles grouped under Section captions; (3) TalkBack state via Role.Switch; (4) no helper text on rows.
// Source-text test (gradle paused on rig-a). RED until the lane lands.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..');
const read=p=>fs.readFileSync(path.join(root,p),'utf8');
const en=read('app/src/main/res/values/strings.xml'),vi=read('app/src/main/res/values-vi/strings.xml');
const home=read('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),hex=read('app/src/main/java/com/ytfocus/app/ui/HexAtoms.kt');
let fail=0;const ok=(c,m)=>{if(!c){console.log('FAIL '+m);fail++}else console.log('ok '+m)};
const rd2=p=>fs.readFileSync(path.join(__dirname,'..',p),'utf8');
const val=(s,n)=>{const m=s.match(new RegExp('name="'+n+'">(.*?)</string>'));return m?m[1].replace(/\\"/g,'"'):null};
const pairs=[...home.matchAll(/"(hide\w+|redirectHomeToSubs|disable\w+|filterComments|showOnChannels)" to (R\.string\.t_\w+)/g)];
ok(pairs.length===29,'TOGGLE_LABELS has 29 entries, got '+pairs.length);
for(const[m0,f,r] of pairs){const n=r.slice(9);const e=val(en,n),v=val(vi,n);
 ok(!!e&&e.length>0,n+' EN label present'+(e?'':' (MISSING)'));
 ok(!!v&&v.length>0,n+' VI label present'+(v?'':' (MISSING)'));}
{const tl=/RowTitle\(title, note\)/.test(hex)&&/Label\(title,[^\n]*lines = Int\.MAX_VALUE\)/.test(hex);
 ok(tl,'Toggle wraps its title without a line cap so long labels are not cut at 2.0x');
 const lt=rd2('app/src/test/java/com/ytfocus/app/ui/LinesAtLargeFontTest.kt');
 ok(/fun toggleTitlesFit\w*Lines\(/.test(lt),'LinesAtLargeFontTest measures every toggle label against the Toggle line limit');}
// groups
const groups=['blocks_group_feed','blocks_group_watch','blocks_group_comments','blocks_group_promos','blocks_group_app'];
for(const gname of groups){ok(val(en,gname),'EN caption '+gname);ok(val(vi,gname),'VI caption '+gname);}
ok(/val TOGGLE_GROUPS = listOf\(/.test(home),'TOGGLE_GROUPS defined');
const grpFields=[...home.matchAll(/TOGGLE_GROUPS[\s\S]*?\n\n/g)].map(x=>x[0]).join('');
const refs=[...home.matchAll(/"(hide\w+|redirectHomeToSubs|disable\w+|filterComments|showOnChannels)"/g)].map(m=>m[1]);
const inGroups=refs.filter(x=>pairs.some(p=>p[0]===x));
ok(/Section\(stringResource\(captionRes\)\)/.test(home)||/Section\(stringResource\(g\.first\)\)/.test(home)||/Section\(stringResource\(/.test(home),'BlocksPage uses Section() captions');
// every toggle field appears in TOGGLE_GROUPS exactly once
const grp=home.match(/TOGGLE_GROUPS = listOf\([\s\S]*?\)\)\n/);   /* the list ends with "))" on its last line; the old pattern wanted a line that starts with ")", never matched, and the 29-fields check below was skipped silently */
ok(!!grp,'TOGGLE_GROUPS block found');
if(grp){const f=[...grp[0].matchAll(/"(hide\w+|redirectHomeToSubs|disable\w+|filterComments|showOnChannels)"/g)].map(m=>m[1]);
 ok(f.length===29&&new Set(f).size===29,'TOGGLE_GROUPS covers 29 fields once, got '+f.length+'/'+new Set(f).size);}
// TalkBack state
ok(/role = Role\.Switch/.test(hex),'Toggle keeps role = Role.Switch (TalkBack on/off state)');
// no helper text on Blocks rows
const blockFn=home.match(/fun BlocksPage[\s\S]*?\n}\n/);
ok(blockFn&&/val note = if \(field == "redirectHomeToSubs" && config\.redirectHomeToSubs\) stringResource\(R\.string\.t_redirectNote\) else null\s+Toggle\(title, note,/.test(blockFn[0]),'redirect row keeps the round-3 note line, every other row null');
// --- gap-ui2: Cert and Status at fontScale 2.0 / 320dp (source-text proxies; pixel run stays with LinesAtLargeFontTest) ---
const cert=read('app/src/main/java/com/ytfocus/app/ui/CertScreen.kt');
const certLabels=[...cert.matchAll(/Label\([\s\S]*?lines = (\\d+|Int\\.MAX_VALUE)/g)];
// every Cert label must be uncapped (lines = Int.MAX_VALUE) so nothing is ellipsized at 2.0/320dp
const capped=[...cert.matchAll(/Label\(/g)].length;
const uncapped=[...cert.matchAll(/Label\([\s\S]*?lines = Int\.MAX_VALUE/g)].length;
ok(uncapped===capped,'CertScreen: all '+capped+' Labels uncapped (Int.MAX_VALUE), got '+uncapped);
ok((cert.match(/BigButton\(/g)||[]).length===1,'CertScreen: exactly one BigButton (install) still visible');
ok(/fun BigButton[\s\S]*?heightIn\(min = 48\.dp\)/.test(hex),'BigButton keeps 48dp min height');
// Status: every HomeNoticeLabel branch declares an explicit lines cap
const hn=home.match(/fun HomeNoticeLabel[\s\S]*?\n}\n/);
ok(!!hn,'HomeNoticeLabel found');
if(hn){const segs=[...hn[0].matchAll(/HomeNotice\.(\w+) ->([\s\S]*?)(?=\n\s*HomeNotice\.\w+ ->|$)/g)].filter(m=>m[1]!=='CA');
 ok(segs.length>=8,'HomeNoticeLabel branches found, got '+segs.length);
 const noCap=segs.filter(m=>!/lines = (\d+|Int\.MAX_VALUE)/.test(m[2])).map(m=>m[1]);
 ok(noCap.length===0,'every Status notice branch has a lines cap, missing: '+noCap.join(','));}
// the lockdown message is the Attention row only: no inline note, no always_on_lockdown_* strings
ok(!/always_on_lockdown_note|always_on_lockdown_stopped/.test(home),'no inline lockdown note in HomeScreen');
ok(!val(en,'always_on_lockdown_note')&&!val(vi,'always_on_lockdown_note')&&!val(en,'always_on_lockdown_stopped')&&!val(vi,'always_on_lockdown_stopped'),'always_on_lockdown_* strings removed EN+VI');
// ECH / DoH / proxy strings now exist in values/strings.xml (status_ech plurals, status_doh_blocked, status_doh_hint, attn_proxy): they must stay uncapped (no noteLines = N at their render site). The skip branch below only fires on a base that lacks them.
const extra=['ech','doh','proxy'].map(k=>[k,[...en.matchAll(/name="(\w+)"/g)].map(m=>m[1]).filter(n=>n.toLowerCase().split('_').includes(k))]);
for(const[k,names] of extra){if(!names.length){ok(false,'no '+k+' strings in values/strings.xml (a rename would silently drop the uncapped check)');continue}
 for(const nm of names){const site=home.match(new RegExp(nm+'[\\s\\S]{0,200}noteLines = \\\\d+'));ok(!site,nm+' has no capped render site');}}
// --- gap-ui3: values-vi parity with values; no missing key, no untranslated (identical to EN) or English-mixed VI ---
const enKeys=[...en.matchAll(/<(?:string|plurals) name="(\w+)">/g)].map(m=>m[1]);
const hasKey=(x,k)=>new RegExp('<(?:string|plurals) name="'+k+'">').test(x);
const missingVi=enKeys.filter(k=>!hasKey(vi,k));
ok(missingVi.length===0,'values-vi has every key of values, missing: '+missingVi.join(','));
const properNames=['app_name','language_en','language_vi','language_es','topic_counts']; // brand / language self-names (a language is named the same in every file) / format-only
const identical=enKeys.filter(k=>val(vi,k)!==null&&val(en,k)!==null&&val(vi,k)===val(en,k)&&!properNames.includes(k));
ok(identical.length===0,'no VI string identical to EN outside proper names, identical: '+identical.join(','));
const eng=/\b(the|and|with|your|you|tap|opens?|install(ing|ed)?|blocks?(ed|ing)?|allows?(ed)?|when|while|filter(ed|ing|ing)?|certificate|settings|stop(ped|ping)?|starts?(ed|ing)?|enabled?|disabled?|check(ed|ing)?|changes?(d)?|updates?(d)?|turn(ed)?|hidden|shows?|works?(ing)?)\b/i;
// text inside curly quotes is a literal name the user must find in the browser (a chrome://flags entry, a menu label), so it stays in the language of that screen
const mixed=enKeys.filter(k=>{const v=val(vi,k);return v!==null&&eng.test(v.replace(/&gt;/g,'>').replace(/“[^”]*”/g,''))});
ok(mixed.length===0,'no English function words left in VI strings (technical terms and naturalized loans like video/app/VPN/DNS are fine), mixed: '+mixed.join(','));
if(fail){console.log(fail+' FAILED');process.exit(1)}console.log('ALL GREEN');
