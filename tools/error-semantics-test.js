// a11y-error-semantics: error/warning lines are words (never colour alone), announced politely, and disabled controls say why. Source model, no TalkBack run.
const {fnSlice}=require('./src-slice.js');
const fs=require('fs'),path=require('path');
const ui=path.join(__dirname,'..','app/src/main/java/com/ytfocus/app/ui');
const files=fs.readdirSync(ui).filter(f=>f.endsWith('.kt'));
const src=Object.fromEntries(files.map(f=>[f,fs.readFileSync(path.join(ui,f),'utf8')]));
const L=f=>src[f].split('\n');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const live=/liveRegion = (androidx\.compose\.ui\.semantics\.)?LiveRegionMode\.Polite/;
const line=(f,re)=>{const l=L(f).find(x=>re.test(x));return l||'';};
ck('Home start error line is a polite live region',live.test(line('HomeScreen.kt',/startError\?\.let \{ Label/)));
ck('Status start error line is a polite live region',live.test(line('HomeScreen.kt',/statusError\?\.let \{ Label/)));
ck('Setup service error line is a polite live region',/if \(serviceError != null\) \{\s*Label\(stringResource\(serviceError\)[^\n]*\n[^\n]*liveRegion = LiveRegionMode\.Polite/.test(src['SetupScreen.kt']));
for(const k of ['cert_install_failed','cert_export_failed'])ck('Cert '+k+' is polite live',live.test(line('CertScreen.kt',new RegExp(k))));
ck('Cert status line is polite live',live.test(line('CertScreen.kt',/if \(line != null\) Label/)));
ck('keyword warnings: one polite live column',/Column\(Modifier\.fillMaxWidth\(\)\.semantics \{ liveRegion = LiveRegionMode\.Polite \}\)/.test(fnSlice(src['TopicsUi.kt'],'KeywordWarnings')));
ck('Home keyword "truncated" line is polite live and the column omits it there (no double read)',live.test(line('HomeScreen.kt',/if \(kwOver\) Label/))&&/KeywordWarnings\(kwText, max = 1, includeOver = false\)/.test(src['HomeScreen.kt']));
ck('every attention row sits in AttentionLive (2 callers)',(src['HomeScreen.kt'].match(/AttentionLive\(/g)||[]).length===3);
// colour is never the only signal
const warnUse=files.flatMap(f=>L(f).map((l,i)=>({f,i,l})).filter(x=>/R\.color\.warn/.test(x.l)&&!/^\s*import/.test(x.l)));
ck('R.color.warn is used only in TopicsUi KeywordWarnings ('+warnUse.length+' sites)',warnUse.length===2&&warnUse.every(x=>x.f==='TopicsUi.kt'));
ck('both warn texts are BasicText(stringResource(...)) in KeywordWarnings',(src['TopicsUi.kt'].match(/BasicText\((?:nbspAfterNumbers\()?stringResource\([\s\S]{0,520}?color = colorResource\(R\.color\.warn\)/g)||[]).length===2);
ck('no colour-only status: no Box/Canvas background on R.color.warn',!/background\(colorResource\(R\.color\.warn/.test(Object.values(src).join('\n')));
// error always has a next step
ck('errorAction maps vpn_failed, ca_failed, browser_missing',/vpn_failed -> ErrorAction\.RETRY/.test(src['HomeAttention.kt'])&&/ca_failed -> ErrorAction\.OPEN_CERT/.test(src['HomeAttention.kt'])&&/browser_missing -> /.test(src['HomeAttention.kt']));
// disabled controls
const en=files.flatMap(f=>L(f).map((l,i)=>({f,i:i+1,l})).filter(x=>/enabled: Boolean|enabled = /.test(x.l)&&!/^\s*(import|\/\/|\*)/.test(x.l)&&/fun |toggleable|Toggle\(|Entry\(|BigButton|Action\(/.test(x.l)));
ck('only Toggle has an enabled parameter (buttons/entries are never disabled, so no focus is stranded on a dead button)',!/fun (Entry|BigButton|Action)\([^)]*enabled/.test(src['HexAtoms.kt'])&&/fun Toggle\([^)]*enabled: Boolean = true/.test(src['HexAtoms.kt']));
ck('disabled Toggle: toggleable(enabled=) gives the disabled semantics, alpha 0.5, Space guarded',/alpha\(if \(enabled\) 1f else 0\.5f\)\.spaceActivates\(\{ if \(enabled\) change\(!on\) \}\)\.toggleable\(on, enabled = enabled,/.test(src['HexAtoms.kt']));
ck('disabled Toggle speaks its reason (stateDescription)',/if \(!enabled && disabledReason != null\) stateDescription = disabledReason/.test(src['HexAtoms.kt']));
const dis=files.flatMap(f=>L(f).filter(x=>/Toggle\(/.test(x)&&/enabled = /.test(x)||false));
ck('2 call sites pass enabled=, both with a disabledReason',(src['HomeScreen.kt'].match(/enabled = !ignored, disabledReason = /g)||[]).length===1&&/enabled = t\.enabled \|\| t\.keywords\.isNotEmpty\(\) \|\| t\.channels\.isNotEmpty\(\),\s*disabledReason = /.test(src['TopicsUi.kt']));
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
