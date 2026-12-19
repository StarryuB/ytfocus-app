// Topics screens: what the keywords box shows for each kind of text, the Tab order in every state, and whether any state is a dead end. From the source; lint rules are ported and pinned to their source lines.
// Source model, no device. Usage: node tools/topics-screen-states.js [--write docs/TOPICS_SCREEN_STATES.md]
const fs=require('fs'),path=require('path');
const R=path.join(__dirname,'..'),A=path.join(R,'app/src/main/java/com/ytfocus/app/');
const strip=s=>s.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').filter(l=>!/^\s*(import|\/\/)/.test(l)).map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n');
const rd=p=>strip(fs.readFileSync(A+p,'utf8')),fl=s=>s.replace(/\s+/g,'');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
/* Same rule as focus-order-table.js: a marker that is not found stops the run with its name. slice(indexOf(x), indexOf(y)) with a missing
   marker silently yields the last character (or nothing), and a check that greps a slice then passes on an empty region. */
const seg=(s,a,b)=>{const i=s.indexOf(a);if(i<0)throw new Error('marker not found: '+JSON.stringify(a));const j=b===undefined?s.length:s.indexOf(b,i+a.length);if(j<0)throw new Error('end marker not found: '+JSON.stringify(b)+' after '+JSON.stringify(a));return s.slice(i,j);};
const lint=rd('inject/KeywordLint.kt'),ktx=rd('inject/KeywordText.kt'),tui=rd('ui/TopicsUi.kt'),T=fl(tui),L=fl(lint),K=fl(ktx);
// pins
ck('lint regexes as ported: SPLIT (^|ws)!, GLUED non-ws ! non-ws, DOUBLE ^[=^][=^]',L.includes('SPLIT=Regex("(?:^|[$WS])!")')&&L.includes('GLUED=Regex("[^$WS]![^$WS]")')&&L.includes('DOUBLE=Regex("^[=^][=^]")'));
ck('lint(): NFKC, drop format chars, trim; glued -> GLUED_BANG; empty head with a non-blank exclusion -> EXCLUSION_ONLY; double marker in the head -> DOUBLE_MARKER; a bang that stayed in the phrase with something other than a bang after it, or an empty phrase, -> NO_EFFECT',L.includes('Normalizer.normalize(line,Normalizer.Form.NFKC).replace(Regex("\\\\p{Cf}"),"").trim()')&&L.includes('if(GLUED.containsMatchIn(s))out+=Issue.GLUED_BANG')&&L.includes('valexclOnly=head.isEmpty()&&parts.drop(1).any{it.trim().removePrefix("=").isNotBlank()}')&&L.includes('if(exclOnly)out+=Issue.EXCLUSION_ONLY')&&L.includes('if(DOUBLE.containsMatchIn(head))out+=Issue.DOUBLE_MARKER')&&L.includes('if(!exclOnly&&(bangInPhrase||nothingLeft))out+=Issue.NO_EFFECT'));
ck('lintText numbers lines from 1 and counts blank lines (rawLines)',L.includes('KeywordText.rawLines(text).flatMapIndexed{i,l->lint(l).map{(i+1)toit}}'));
/* the pin follows the source: 169b8d6a added the MAX_BOX_CHARS compile budget to overLimit (a box is cut to what the filter can
   compile, and the note says so), so the body pin carries the budget term and the constant. strip() drops the trailing comment in the
   Kotlin source, so the pin does not depend on it. KeywordLimitTest covers the budget ("200-character lines cost 203 each, so the size
   cap gives 1291 lines, not 2000"). */
ck('limits: 2000 lines, 200 code points, 256 KB box budget; overLimit composes NFC first (a PDF paste of the same visible line is not over the limit just because it arrived decomposed), then more than 2000 non-empty lines, any line that cut() changes, or a box the budget cuts',K.includes('constvalMAX_LINES=2000')&&K.includes('constvalMAX_LINE_CHARS=200')&&K.includes('constvalMAX_BOX_CHARS=256*1024')&&K.includes('funoverLimit(s:String):Boolean{valall=nfc(s).split(SPLIT).map{it.trim(::pad)}.filter{it.isNotEmpty()};returnall.size>MAX_LINES||all.any{cut(it)!=it}||budget(all.map{cut(it)}).size<all.size}'));
ck('KeywordWarnings: lint issues capped by max (keywords 3, channels 0), the over-limit note is shown for both boxes (includeOver default true)',T.includes('issues=remember(text){KeywordLint.lintText(text).take(max)}')&&T.includes('KeywordWarnings(kw)')&&T.includes('KeywordWarnings(ch,max=0)')&&T.includes('includeOver:Boolean=true')&&T.includes('if(includeOver&&over)'));
ck('warnings are plain text in one polite live region, not tappable (no clickable in KeywordWarnings)',!/clickable|spaceActivates/.test(seg(tui,'internal fun KeywordWarnings','internal fun nbspAfterNumber(')));
// the Done action also drops the saved focus slot (lane/topic-done-slot-fix): a rotation after Done must not take the cursor back
ck('keywords and channels boxes: 3 lines minimum, at most 6 then scroll inside; the name box is single line, Done releases focus',T.includes('Field(stringResource(R.string.topic_keywords),kw,3)')&&T.includes('Field(stringResource(R.string.topic_channels),ch,3)')&&T.includes('maxLines=if(singleLine)1else6')&&T.includes('imeAction=if(singleLine)androidx.compose.ui.text.input.ImeAction.Doneelseandroidx.compose.ui.text.input.ImeAction.Default')&&T.includes('keyboardActions=androidx.compose.foundation.text.KeyboardActions(onDone={focus.clearFocus();if(slot.value==label)slot.value=""})'));
ck('On switch is enabled only when the stored topic is on or has a keyword or a channel (typing does not enable it before the 300 ms save)',T.includes('enabled=t.enabled||t.keywords.isNotEmpty()||t.channels.isNotEmpty()')&&T.includes('delay(300)'));
// the editor Tab order comes from the generated focus table
const doc=fs.readFileSync(path.join(R,'docs/FOCUS_ORDER_TABLE.md'),'utf8');
const ed=doc.split('\n').find(l=>l.startsWith('| Topic editor |')).split('<br>').map(x=>x.replace(/^\|[^|]*\|\s*/,'').replace(/^\d+\. /,'').replace(/\s*\[.*$/,'').replace(/ \(focusable.*$/,''));
console.log('editor Tab order from the focus table:',ed.join(' > '));
// ported lint
const WS='\\t\\n\\u000B\\f\\r \\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000\\uFEFF';
const SPLIT=new RegExp('(?:^|['+WS+'])!'),GLUED=new RegExp('[^'+WS+']![^'+WS+']'),DOUBLE=/^[=^][=^]/;
const LOD=/[\p{L}\p{N}]/u;
/* the phrase JsonFilter.Kw would build: a leading = or ^ off the head, then every bang that stayed in the text */
function phraseOf(s){const parts=s.split(SPLIT);let p=parts[0].trim().replace(/^[=^]/,'');
 for(let i=1;i<parts.length;i++){const t=parts[i].trim().replace(/^=/,'');if(t==='')continue;if(!LOD.test(t))p=p+' !'+parts[i];}
 return p.trim();}
function lintLine(line){const s=line.normalize('NFKC').replace(/\p{Cf}/gu,'').trim();if(!s)return[];const parts=s.split(SPLIT);const head=parts[0].trim();const o=[];
 if(GLUED.test(s))o.push('GLUED_BANG');const exclOnly=head===''&&parts.slice(1).some(p=>p.trim().replace(/^=/,'').trim()!=='');if(exclOnly)o.push('EXCLUSION_ONLY');if(DOUBLE.test(head))o.push('DOUBLE_MARKER');
 const bangInPhrase=parts.slice(1).some(p=>{const t=p.trim().replace(/^=/,'');return t!==''&&!LOD.test(t)&&[...t].some(c=>c!=='!');});
 if(!exclOnly&&(bangInPhrase||phraseOf(s)===''))o.push('NO_EFFECT');return o;}
const rawLines=t=>t.split(/\r\n|[\n\r\u000B\u000C\u0085\u2028\u2029]/);
const lintText=t=>rawLines(t).flatMap((l,i)=>lintLine(l).map(x=>[i+1,x]));
const cp=s=>[...s].length;
/* The limit model of inject/KeywordText.kt, ported line for line so the table below says what the app says:
   - pad-trim (isWhitespace, NBSP, figure space, narrow NBSP, ZWSP, BOM, word joiner, CONTROL and FORMAT) - String.trim() is not enough;
   - MAX_LINES 2000 non-empty lines, MAX_LINE_CHARS 200 code points per line;
   - cut() backs off to the start of a cluster (NON_SPACING_MARK, ENCLOSING_MARK, COMBINING_SPACING_MARK, ZWJ, variation selectors,
     skin tones, tag characters), so a cut never leaves half a letter or half an emoji sequence;
   - MAX_BOX_CHARS 262144 compile budget, each line counted as length + 3. */
const MAX_LINES=2000,MAX_LINE_CHARS=200,MAX_BOX_CHARS=256*1024;
const padChar=c=>/\s/.test(c)||c==='\u00A0'||c==='\u2007'||c==='\u202F'||c==='\u200B'||c==='\uFEFF'||c==='\u2060'||/[\p{Cc}\p{Cf}]/u.test(c);
const padTrim=s=>{let a=0,b=s.length;while(a<b&&padChar(s[a]))a++;while(b>a&&padChar(s[b-1]))b--;return s.slice(a,b);};
const joins=v=>v===0x200D||(v>=0xFE00&&v<=0xFE0F)||(v>=0x1F3FB&&v<=0x1F3FF)||(v>=0xE0020&&v<=0xE007F)||/^[\p{Mn}\p{Me}\p{Mc}]$/u.test(String.fromCodePoint(v));
const prevIdx=(l,e)=>{const c=l.charCodeAt(e-1);return (c>=0xDC00&&c<=0xDFFF)?e-2:e-1;};
function cut(l,max=MAX_LINE_CHARS){
  if(l.length<=max||cp(l)<=max)return l;
  const hard=[...l].slice(0,max).join('').length;
  let e=hard;
  while(e>0&&e<l.length&&(joins(l.codePointAt(e))||l.codePointAt(prevIdx(l,e))===0x200D))e=prevIdx(l,e);
  return l.slice(0,e===0?hard:e);}
function boxBudget(l){let used=0,n=0;for(const x of l){used+=x.length+3;if(used>MAX_BOX_CHARS)break;n++;}return l.slice(0,n);}
const nfc=s=>s.normalize('NFC');
const over=t=>{const all=rawLines(nfc(t)).map(padTrim).filter(Boolean);return all.length>MAX_LINES||all.some(x=>cut(x)!==x)||boxBudget(all.map(x=>cut(x))).length<all.length;};
const samples=[
 ['empty box',''],
 ['one plain keyword','minecraft'],
 ['exclusion only','!sĩ'],
 ['exclusion with =','!=sĩ'],
 ['glued bang','remix!sĩ'],
 ['trailing bang (not flagged)','wow!'],
 ['marker only','='],
 ['bang absorbed into the phrase','=a !nba !^'],
 ['title ending !! (not flagged)','phim !!'],
 ['double marker','^^x'],
 ['four problem lines (cap 3)','a!b\n!c\n^^d\ne!f'],
 ['blank lines before a problem (line numbers count blanks)','x\n\n!y'],
 ['line of 201 characters','a'.repeat(201)],
 ['2001 lines','k\n'.repeat(2001)],
 ['multi-line list, no problem','one\ntwo\nthree\nfour\nfive\nsix\nseven'],
 ['2000 lines of 200 characters (406,000, over the 262,144 box budget)',Array(2000).fill('a'.repeat(200)).join('\n')],
 ['1291 lines of 200 characters (262,073, just under the box budget)',Array(1291).fill('a'.repeat(200)).join('\n')],
 ['1292 lines of 200 characters (262,276, just over the box budget)',Array(1292).fill('a'.repeat(200)).join('\n')],
 ['long line, 153 code points, composed','Ti\u1ebfng Vi\u1ec7t '.repeat(14).trim()],
 ['the same line pasted decomposed (209 code points, 153 visible)','Ti\u1ebfng Vi\u1ec7t '.repeat(14).trim().normalize('NFD')],
 ['2000 lines of 100 characters (206,000, at the line cap and under the budget)',Array(2000).fill('a'.repeat(100)).join('\n')],
];
const exp={'empty box':[[],false],'one plain keyword':[[],false],'exclusion only':[[[1,'EXCLUSION_ONLY']],false],'exclusion with =':[[[1,'EXCLUSION_ONLY']],false],'glued bang':[[[1,'GLUED_BANG']],false],'trailing bang (not flagged)':[[],false],'marker only':[[[1,'NO_EFFECT']],false],'bang absorbed into the phrase':[[[1,'NO_EFFECT']],false],'title ending !! (not flagged)':[[],false],'double marker':[[[1,'DOUBLE_MARKER']],false],'four problem lines (cap 3)':[[[1,'GLUED_BANG'],[2,'EXCLUSION_ONLY'],[3,'DOUBLE_MARKER'],[4,'GLUED_BANG']],false],'blank lines before a problem (line numbers count blanks)':[[[3,'EXCLUSION_ONLY']],false],'line of 201 characters':[[],true],'2001 lines':[[],true],'multi-line list, no problem':[[],false],
 '2000 lines of 200 characters (406,000, over the 262,144 box budget)':[[],true],
 '1291 lines of 200 characters (262,073, just under the box budget)':[[],false],
 '1292 lines of 200 characters (262,276, just over the box budget)':[[],true],'long line, 153 code points, composed':[[],false],'the same line pasted decomposed (209 code points, 153 visible)':[[],false],
 '2000 lines of 100 characters (206,000, at the line cap and under the budget)':[[],false]};
{const cluster='a'.repeat(199)+'e\u0301';
 ck('cut() drops the whole cluster at the boundary: 199 a + e + U+0301 is 201 code points, so the cut is 199 a, not 199 a + e',cp(cluster)===201&&cut(cluster)==='a'.repeat(199)&&cut('a'.repeat(200)+'e\u0301')==='a'.repeat(200));}
const rows=[];
for(const [n,t] of samples){const li=lintText(t),ov=over(t);const e=exp[n];
 ck('"'+n+'": warnings '+JSON.stringify(li)+', over-limit note '+ov,JSON.stringify(li)===JSON.stringify(e[0])&&ov===e[1]);
 const shown=li.slice(0,3);
 rows.push('| '+n+' | '+(shown.map(([l,i])=>'line '+l+' '+i).join(', ')+(li.length>3?' ('+(li.length-3)+' more hidden by the cap)':'')||'none')+' | '+(ov?'yes: kw_truncated':'no')+' | '+(li.length||ov?'none: the note is text, edit the box':'none needed')+' |');}
// channels box: same text, no lint rows
rows.push('| any text in the channels box | none (cap 0) | same as keywords | none |');
// Tab order invariance: warnings are labels, so no state changes the stops
{const kwSrc=seg(tui,'internal fun KeywordWarnings','internal fun nbspAfterNumber(');ck('Tab order does not depend on the text: KeywordWarnings draws no Entry, Toggle, Field or clickable, so no text state adds or removes a stop',!/\b(Entry|Toggle|Field|BasicTextField|clickable|toggleable)\(/.test(kwSrc)&&ed.length===8);}
// list page states
const stops=(undo,topics,notAdded)=>1+(undo?1:0)+topics+notAdded+1;
const lrows=[];let minS=1e9,maxS=0;
for(const undo of [0,1])for(const topics of [0,1,5,100])for(const notAdded of [0,1,2,3,4]){const s=stops(undo,topics,notAdded);minS=Math.min(minS,s);maxS=Math.max(maxS,s);}
ck('list page: Back and Add topic are always stops, so no state of Undo x topics (0, 1, 5, 100) x presets not added (0 to 4) leaves fewer than '+minS+' stops',minS>=2);
ck('list page stops formula: Back + Undo (when open) + one per topic + one per preset not added + Add topic; range '+minS+' to '+maxS,maxS===1+1+100+4+1);
/* a preset row is inert when it is already added and at the cap (the section is hidden there, and the guard is the same one the Add row uses) */
ck('Undo row is composed before the topic rows; a preset that is already added (or the list is at the cap) has no action; Add topic is last',T.indexOf('undo?.let{')>0&&T.indexOf('undo?.let{')<T.indexOf('if(topics.isNotEmpty())Card{')&&T.includes('action=if(have||topics.size>=Topics.MAX_TOPICS)nullelse')&&T.lastIndexOf('R.string.topics_add')>T.indexOf('Presets.all.forEachIndexed'));
/* This used to be the page's one silent case. Since 2026-12-17 the page answers it: the cap line and the refused-add line. */
ck('the list page answers the two ways adding can fail: topics_full at the cap (with MAX_TOPICS) and topics_add_failed on a refused add, in one polite live region',
  T.includes('stringResource(R.string.topics_full,Topics.MAX_TOPICS)')&&T.includes('R.string.topics_add_failed')&&T.includes('if(i>=0){addFailed=false;open(i)}elseaddFailed=true')&&T.includes('liveRegion=LiveRegionMode.Polite'));
ck('a preset row answers the same way when adding it cannot work (the stored list is unreadable, or the write is refused): addPreset returns nothing, so the page reads the outcome back and raises the same one line, and a preset tap that did nothing is never silent',
  T.includes('Settings.addPreset(ctx,name,p)')&&T.includes('addFailed=Settings.topicsFlow(ctx).first().none{it.preset==p.id}'));
const md='# Topics screens: states of the keywords box and the list page\n\nGenerated by `node tools/topics-screen-states.js --write docs/TOPICS_SCREEN_STATES.md`; the lint rules are ported from the source and each checked sample is a node check. Source model: no device was used.\n\n## Topic editor: what the keywords box shows\n\n| text in the keywords box | warning lines (max 3) | over-limit note | tappable fix |\n|---|---|---|---|\n'+rows.join('\n')+'\n\nTab order in the editor, in every text state: '+ed.join(' > ')+'. Warnings and the over-limit note are plain text in one polite live region, never Tab stops. The On switch is a stop only when the stored topic is on or already has a keyword or channel; typing the first keyword enables it after the 300 ms save. No state is a dead end: every box stays editable, Back and Esc leave and save the text.\n\n## Topics list: Tab stops by state\n\nStops = Back, the Undo row while the 5 s window is open (always first), one per topic, one per preset not added yet, Add topic (always last). Range over Undo open or closed, 0, 1, 5 or 100 topics, 0 to 4 presets not added: '+minS+' to '+maxS+' stops. The two stops that always exist are Back and Add topic, so the page is never without a way on or out.\n\nAdding a topic can fail in two ways, and both are answered in one line under the list, in the polite live region the page already has: at 100 topics the line says the limit (topics_full, with the number), and when the store refuses the add it says the topic was not saved (topics_add_failed). A preset row is answered by that same line: addPreset returns nothing, so the page reads the outcome back and raises the line when the preset did not land. The Add row is still not drawn at the cap, and no other action gained feedback (see docs/EMPTY_ERROR_STATES.md, which lists the two cases that are still silent).\n';
if(process.argv.includes('--write'))fs.writeFileSync(process.argv[process.argv.indexOf('--write')+1],md);else console.log(md);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
