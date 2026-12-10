'use strict';
// Source pin: every text box whose text is cut when saved (2000 lines, 200 characters per line) shows the kw_truncated note before the cut.
// Reads the Kotlin and the string files as text; Compose is not compiled or run.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..'),rd=p=>fs.readFileSync(path.join(root,p),'utf8').replace(/\s+/g,' ');
const bad=[];const ck=(n,c)=>{if(!c)bad.push(n);};
const home=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),topics=rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),kt=rd('app/src/main/java/com/ytfocus/app/inject/KeywordText.kt');
const en=rd('app/src/main/res/values/strings.xml'),vi=rd('app/src/main/res/values-vi/strings.xml');
// keyword page: note from overLimit on the text being typed, with the real limits as arguments
ck('keywords page computes overLimit from the typed text',/val kwText = remember\(rawKw, keywords\) \{ keywords \?: rawKw!!\.joinToString\("\\n"\) \}/.test(home)&&/val kwOver = remember\(kwText\) \{ com\.ytfocus\.app\.inject\.KeywordText\.overLimit\(kwText\) \}/.test(home));
ck('keywords page shows kw_truncated with MAX_LINES and MAX_LINE_CHARS',/if \(kwOver\) Label\(nbspAfterNumbers\(stringResource\(R\.string\.kw_truncated, com\.ytfocus\.app\.inject\.KeywordText\.MAX_LINES, com\.ytfocus\.app\.inject\.KeywordText\.MAX_LINE_CHARS\)\)/.test(home));
// topic editor: keywords box and channels box both call KeywordWarnings, whose over-limit note is on by default
ck('topic keywords box has the note',/Field\(stringResource\(R\.string\.topic_keywords\), kw, 3\).{0,160}?KeywordWarnings\(kw\)/.test(topics));
ck('topic channels box has the note',/Field\(stringResource\(R\.string\.topic_channels\), ch, 3\).{0,160}?KeywordWarnings\(ch, max = 0\)/.test(topics));
ck('KeywordWarnings shows kw_truncated when includeOver',/includeOver: Boolean = true/.test(topics)&&/if \(includeOver && over\) BasicText\(nbspAfterNumbers\(stringResource\(R\.string\.kw_truncated, com\.ytfocus\.app\.inject\.KeywordText\.MAX_LINES, com\.ytfocus\.app\.inject\.KeywordText\.MAX_LINE_CHARS\)\)/.test(topics));
// the note goes through nbspAfterNumbers (U+00A0 rule): number and noun never split across lines. Port of the Kotlin helper (SIMULATION), applied to the real EN and VI strings.
ck('nbspAfterNumbers is the digits+space -> U+00A0 helper in TopicsUi',/internal fun nbspAfterNumbers\(s: String\): String = Regex\("\(\\\\d\+\) "\)\.replace\(s, "\\\$1\\u00A0"\)/.test(topics));
for(const [n,s0] of [['en',en],['vi',vi]]){const m=s0.match(/<string name="kw_truncated">([^<]*)</);const t=m[1].replace('%1$d','2000').replace('%2$d','200').replace(/(\d+) /g,'$1\u00A0');ck(n+' kw_truncated: no digit is followed by a plain space after the helper',!/\d /.test(t));}
// the note and the cut use the same limits
ck('limits are 2000 and 200',/const val MAX_LINES = 2000/.test(kt)&&/const val MAX_LINE_CHARS = 200/.test(kt));
ck('clamp is lines() and overLimit tests the same limits',/fun clamp\(s: String\): String = lines\(s\)\.joinToString/.test(kt)&&/all\.size > MAX_LINES \|\| all\.any \{ cut\(it\) != it/.test(kt));
// both languages carry both placeholders
for(const [n,s] of [['en',en],['vi',vi]]){const m=s.match(/<string name="kw_truncated">([^<]*)</);ck(n+' kw_truncated has %1$d and %2$d',!!m&&m[1].includes('%1$d')&&m[1].includes('%2$d'));}
if(bad.length){console.log('FAIL: '+bad.join(' | '));process.exit(1);}console.log('ok keyword-limit parity ('+8+' checks)');
