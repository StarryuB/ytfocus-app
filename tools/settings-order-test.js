// settings-order-test: row names and order on the Home, Hide page elements and Language screens (HomeScreen.kt, SettingsScreen.kt, strings.xml)
// match what docs/GUIDE.md says, letter for letter. Text check on the sources; Compose is not compiled or run.
// The Vietnamese twin was removed with the other Vietnamese documents, so only the English guide is pinned.
// usage: node tools/settings-order-test.js [ROOT]
'use strict';
const fs=require('fs'),path=require('path');
const R=process.argv[2]||path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fails=0;const ck=(n,c)=>{if(c)console.log('ok   '+n);else{fails++;console.log('FAIL '+n);}};
const strings=p=>{const o={};for(const m of rd(p).matchAll(/<string name="([^"]+)">([\s\S]*?)<\/string>/g))o[m[1]]=m[2].replace(/\\'/g,"'").replace(/&amp;/g,'&');return o;};
const L={en:{s:strings('app/src/main/res/values/strings.xml'),readme:'docs/GUIDE.md',home:'Home',row:/ row$/}};
const langTags=[...rd('app/src/main/java/com/ytfocus/app/Languages.kt').replace(/\/\*[\s\S]*?\*\//g,'').replace(/\/\/[^\n]*/g,'').matchAll(/Lang\("([a-z]{2,3})"/g)].map(m=>m[1]);
const home=rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt'),sett=rd('app/src/main/java/com/ytfocus/app/ui/SettingsScreen.kt');
// 1. Home rows, in code order (the main screen body: from PageScaffold("YTFocus") to the next top-level fun)
const a=home.search(/PageScaffold\("YTFocus"/),b=home.indexOf('\nfun BlocksPage');
const body=home.slice(a,b);
ck('Home body read: '+body.length+' chars (0 means the slice read nothing, not that no rows are there)',body.length>2000);
const homeRows=[...body.matchAll(/^\s*Entry\(stringResource\(R\.string\.(\w+)\)/gm)].map(m=>m[1]);
const want=['home_hint_no_rules','status_title','section_blocks','keywords_title','whitelist_title','topics_title','browsers_title','setup_cert','always_on_title','language'];
ck('Home rows in code order: '+homeRows.join(', '),JSON.stringify(homeRows)===JSON.stringify(want));
// 2. Language page rows in code order
const langRows=[...sett.matchAll(/Entry\(stringResource\(R\.string\.(\w+)\)/g)].map(m=>m[1]).filter(k=>k!=='filters_reset_done');
const langRowsFull=langRows.flatMap(k=>k==='reset_filters'&&/Languages\.all\.forEachIndexed/.test(sett)?langTags.map(t=>'language_'+t).concat([k]):[k]);
ck('Language page rows: '+langRowsFull.join(', '),JSON.stringify(langRowsFull)===JSON.stringify(['topics_title'].concat(langTags.map(t=>'language_'+t)).concat(['reset_filters'])));
// 3. toggle groups and labels
const labels=Object.fromEntries([...home.matchAll(/"(\w+)" to R\.string\.(t_\w+)/g)].map(m=>[m[1],m[2]]));
const groups=[...home.matchAll(/R\.string\.(blocks_group_\w+) to listOf\(([^)]*)\)/g)].map(m=>[m[1],[...m[2].matchAll(/"(\w+)"/g)].map(x=>x[1])]);
const all=groups.flatMap(g=>g[1]);
const TF=[...rd('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt').match(/val TOGGLE_FIELDS = listOf\(([\s\S]*?)\n        \)/)[1].matchAll(/"(\w+)"/g)].map(m=>m[1]);
/* A toggle whose control lives on its own page (the channel whitelist page, opened from the whitelist_title row) is not in a
   Home group: its label must still be used there, so the switch exists and is named. */
const PAGE_OWNED=['whitelistOn'];
const grouped=TF.filter(f=>!PAGE_OWNED.includes(f));
ck('every toggle is in exactly one group ('+all.length+' of '+grouped.length+')',all.length===grouped.length&&new Set(all).size===grouped.length&&grouped.every(f=>all.includes(f)));
ck('a page-owned toggle is switched and named on its own page: '+PAGE_OWNED.join(','),PAGE_OWNED.every(f=>new RegExp('stringResource\\(R\\.string\\.t_'+f+'\\)').test(home)&&home.includes('setWhitelist')))
for(const [lang,c] of Object.entries(L)){
  const s=c.s,t=rd(c.readme);
  const titleOf=k=>{if(s[k]===undefined)throw new Error('no string '+k);return s[k];};
  // README section line
  const line=t.split('\n').find(l=>/\b\d+ toggles/.test(l))||'';
  let pos=line.indexOf(': ')+1,okOrder=true;
  const caps=groups.map(([g,fs_])=>titleOf(g)+': '+fs_.map(f=>titleOf(labels[f])).join('; '));
  ck(lang+': README toggle line starts with "'+titleOf('section_blocks')+'"',line.includes('**'+titleOf('section_blocks')+'**'));
  let idx=-1;for(const cp of caps){const i=line.indexOf(cp);if(i<0||i<idx){okOrder=false;console.log('  not found or out of order: '+cp.slice(0,70));}idx=i;}
  ck(lang+': README lists the 5 sections and their toggles in code order, names exact',okOrder&&caps.length===5);
  ck(lang+': README says '+TF.length+' toggles',new RegExp('\\b'+TF.length+' toggles').test(line));
  // README "Home > X" paths name existing Home rows
  const homeNames=want.map(titleOf);
  const re=new RegExp(c.home+' > ([^>.:;,\\n)"`]+?)(?= >|[.:;,)\\n"`]| to | and | rồi| và )','g');
  /* a trailing parenthetical is the sentence's explanation, not part of the row name: VI writes "Chứng chỉ (mở phần Cài
     đặt của Android)" where EN writes "Certificate, which opens Android's Settings" */
  const bad=[];for(const m of t.matchAll(re)){let n=m[1].trim().replace(c.row,'').replace(/ \(.*$/,'').trim();if(/ \($/.test(n)||/ đếm chúng|counts them/.test(n))continue;if(!homeNames.includes(n))bad.push(n);}
  ck(lang+': every "'+c.home+' > X" in '+c.readme+' names a Home row'+(bad.length?' (not rows: '+bad.join(' | ')+')':''),bad.length===0);
  ck(lang+': "Language > Reset filter list" path matches the Language page',t.includes(titleOf('language')+' > '+titleOf('reset_filters')));
}
console.log(fails?fails+' FAILED':'ALL GREEN');process.exit(fails?1:0);
