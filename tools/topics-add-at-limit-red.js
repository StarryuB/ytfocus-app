'use strict';
// RED: at 100 topics, tapping "add topic" (or a preset "+") must give feedback that is seen and read out. Today Settings.addTopic returns -1 and the
// screen does nothing. The wanted behaviour is stated as source checks on TopicsUi.kt and the strings files; it fails until a note exists.
// Not named *-test.js on purpose: run-parity runs every *-test.js and this one is red by design. Run it by hand: node tools/topics-add-at-limit-red.js
// Proposed strings (EN and VI) are in docs/vi-proposals.md section O. No product code and no string was added.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..'),rd=p=>fs.readFileSync(path.join(root,p),'utf8').replace(/\s+/g,' ');
const ui=rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt'),en=rd('app/src/main/res/values/strings.xml'),vi=rd('app/src/main/res/values-vi/strings.xml'),tp=rd('app/src/main/java/com/ytfocus/app/inject/Topics.kt');
const bad=[];const ck=(n,c)=>{if(!c)bad.push(n);};
ck('the cap is 100 (the note says it with this number)',/const val MAX_TOPICS = 100/.test(tp));
for(const [n,s] of [['en',en],['vi',vi]]){const m=s.match(/<string name="topics_full">([^<]*)</);ck(n+' string topics_full exists and takes the limit as %1$d',!!m&&m[1].includes('%1$d'));}
ck('TopicsUi shows topics_full with Topics.MAX_TOPICS',/stringResource\(R\.string\.topics_full, Topics\.MAX_TOPICS\)/.test(ui));
ck('it is shown when the list is full',/if \(topics\.size >= Topics\.MAX_TOPICS\)[^]{0,300}?R\.string\.topics_full/.test(ui));
const i=ui.indexOf('R.string.topics_full');
ck('it is a polite live region, so a screen reader says it',i>=0&&/liveRegion = LiveRegionMode\.Polite/.test(ui.slice(Math.max(0,i-400),i+400)));
const a=ui.indexOf('Presets.all.forEachIndexed'),b=ui.indexOf('R.string.topics_add');
ck('the preset rows know about the cap (not a silent "+")',a>=0&&b>a&&/MAX_TOPICS/.test(ui.slice(a,b)));
if(bad.length){console.log('FAIL: '+bad.join(' | '));process.exit(1);}console.log('ok: add-at-limit feedback exists');
