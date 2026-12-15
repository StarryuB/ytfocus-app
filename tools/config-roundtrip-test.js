// config-roundtrip: every Config toggle has ONE name along the whole path Config -> TOGGLE_FIELDS -> valueOf/with -> toJson -> injection.js CFG, and every toggle has a reader.
// Static scan (Kotlin is not run). What it pins:
//  1. data class Config Boolean fields == TOGGLE_FIELDS == toJson puts == valueOf branches == with branches (same set, same spelling, 29), and toJson writes each as o.put("x", x).
//  2. toJson also writes the 5 lists (keywords, whitelist, hideChannels, showKeywords, showChannels) and nothing else.
//  3. injection.js: every CFG.<name> it reads is a name toJson writes (no read without a writer); FLAGS keys are toggles; every FLAGS class has CSS rules in injection.css (no exception).
//  4. every toggle has a reader: a FLAGS class, a CFG.<name> in injection.js, or a Kotlin reader (JsonFilter, Http1, ui). A toggle nobody reads is dead.
//  5. every Kotlin runtime read (cfg.<name> / FilterConfig.current.<name> in JsonFilter.kt, Http1.kt, PageInjector.kt) is a Config field.
const fs=require('fs'),path=require('path');const R=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(R,p),'utf8');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}};
const walk=d=>fs.readdirSync(path.join(R,d),{withFileTypes:true}).flatMap(e=>e.isDirectory()?walk(d+'/'+e.name):[d+'/'+e.name]);
const K=rd('app/src/main/java/com/ytfocus/app/inject/FilterConfig.kt');
const cls=K.match(/data class Config\(([\s\S]*?)\n\) \{/);ck('scan: data class Config found',!!cls);
const fields=[...(cls?cls[1]:'').matchAll(/val (\w+): Boolean = (true|false)/g)].map(m=>[m[1],m[2]==='true']);
const lists=[...(cls?cls[1]:'').matchAll(/val (\w+): List<String>/g)].map(m=>m[1]);
const bools=fields.map(f=>f[0]);
const tf=K.match(/val TOGGLE_FIELDS = listOf\(([\s\S]*?)\n        \)/);ck('scan: TOGGLE_FIELDS found',!!tf);
const TF=[...(tf?tf[1]:'').matchAll(/"(\w+)"/g)].map(m=>m[1]);
const tj=K.match(/fun toJson\(\): String \{([\s\S]*?)return o\.toString/);ck('scan: toJson found',!!tj);
/* a list is written either raw (JSONArray(list)) or parsed (JsonFilter.packForPage(list, chan)); both name their own field */
const puts=[...(tj?tj[1]:'').matchAll(/o\.put\("(\w+)", (?:JSONArray\(|JsonFilter\.packForPage\()?(\w+)(\)|,|;)/g)].map(m=>[m[1],m[2]]);
const vo=K.match(/fun valueOf\(c: Config, field: String\): Boolean = when \(field\) \{([\s\S]*?)else -> false/);ck('scan: valueOf found',!!vo);
const VO=[...(vo?vo[1]:'').matchAll(/"(\w+)" -> c\.(\w+)/g)];
const wi=K.match(/fun with\(c: Config, field: String, v: Boolean\): Config = when \(field\) \{([\s\S]*?)else -> c/);ck('scan: with found',!!wi);
const WI=[...(wi?wi[1]:'').matchAll(/"(\w+)" -> c\.copy\((\w+) = v\)/g)];
const S=a=>[...new Set(a)].sort().join(',');
const diff=(a,b)=>{const A=new Set(a),B=new Set(b);return [...A].filter(x=>!B.has(x)).concat([...B].filter(x=>!A.has(x)).map(x=>'+'+x)).join(' ')};
ck('scan: 30 Boolean fields, no duplicates in TOGGLE_FIELDS ('+bools.length+')',bools.length===30&&new Set(TF).size===TF.length);
ck('Config Boolean fields == TOGGLE_FIELDS: '+diff(bools,TF),S(bools)===S(TF));
/* a format marker is neither a toggle nor a list: it is written with a literal and tells the page the shape of the payload ("kwp": the lists are canonical lines) */
const MARKERS=['kwp'];
const isM=p=>MARKERS.includes(p[0]);
ck('toJson writes the format markers with a literal: '+puts.filter(isM).map(p=>p.join('<-')).join(' '),MARKERS.every(m=>puts.some(p=>p[0]===m&&/^\d+$/.test(p[1]))));
const fp=puts.filter(p=>!isM(p));
ck('toJson writes every toggle: '+diff(fp.map(p=>p[0]).filter(n=>!lists.includes(n)),TF),S(fp.map(p=>p[0]).filter(n=>!lists.includes(n)))===S(TF));
ck('toJson: each key is written from the field of the same name: '+fp.filter(p=>p[0]!==p[1]).map(p=>p.join('<-')).join(' '),fp.every(p=>p[0]===p[1]));
ck('toJson writes the 5 lists: '+lists.join(','),lists.length===5&&lists.every(l=>fp.some(p=>p[0]===l)));
ck('toJson writes nothing else ('+puts.length+' keys)',fp.length===TF.length+lists.length&&new Set(puts.map(p=>p[0])).size===puts.length);
ck('valueOf: every branch reads the field of the same name and covers every toggle: '+diff(VO.map(m=>m[1]),TF),VO.every(m=>m[1]===m[2])&&S(VO.map(m=>m[1]))===S(TF));
ck('with: every branch sets the field of the same name and covers every toggle: '+diff(WI.map(m=>m[1]),TF),WI.every(m=>m[1]===m[2])&&S(WI.map(m=>m[1]))===S(TF));
const J=rd('app/src/main/assets/injection.js'),CSS=rd('app/src/main/assets/injection.css');
const written=new Set(puts.map(p=>p[0]));
const jsReads=[...new Set([...J.matchAll(/\bCFG\.(\w+)/g)].map(m=>m[1]))];
ck('scan: injection.js reads CFG names ('+jsReads.length+')',jsReads.length>=10);
ck('injection.js reads only names toJson writes: '+jsReads.filter(n=>!written.has(n)).join(','),jsReads.every(n=>written.has(n)));
const fm=J.match(/var FLAGS = \{([\s\S]*?)\};/);ck('scan: FLAGS found',!!fm);
const FL=[...(fm?fm[1]:'').matchAll(/(\w+):\s*'([\w-]+)'/g)].map(m=>[m[1],m[2]]);
ck('FLAGS keys are toggles: '+FL.filter(f=>!TF.includes(f[0])).map(f=>f[0]).join(','),FL.every(f=>TF.includes(f[0])));
ck('the FLAGS loop reads CFG[k]',/if \(CFG\[k\]\) root\.classList\.add\(FLAGS\[k\]\)/.test(J));
const NOCSS={};   /* a FLAGS class nobody styles is a dead write onto <html>: a JS-only toggle is read by a CFG.<name> in its function and is not a FLAGS entry */
const nocss=FL.filter(f=>!CSS.includes(f[1])).map(f=>f[0]);
ck('every FLAGS class has a rule in injection.css, except the documented: '+nocss.filter(n=>!NOCSS[n]).join(','),nocss.every(n=>NOCSS[n]));
ck('hideMoreFromYouTube is a JS-only toggle: read by CFG in its function, not a FLAGS class',jsReads.includes('hideMoreFromYouTube')&&!FL.some(f=>f[0]==='hideMoreFromYouTube'));
const kt=walk('app/src/main').filter(f=>f.endsWith('.kt')&&!/inject\/FilterConfig\.kt$/.test(f));
const ktReads=new Set();const rt=['inject/JsonFilter.kt','proxy/Http1.kt','inject/PageInjector.kt'];
for(const f of kt){const s=rd(f);for(const n of TF)if(new RegExp('\\b(cfg|current|config|c|FilterConfig\\.current)\\.'+n+'\\b').test(s))ktReads.add(n);}
const rtRead=new Set();for(const f of rt){const s=rd('app/src/main/java/com/ytfocus/app/'+f);for(const m of s.matchAll(/\b(?:cfg|FilterConfig\.current)\.(\w+)/g))rtRead.add(m[1]);}
const fieldsAll=new Set(bools.concat(lists).concat(['needsJsonFilter','toJson']));
ck('Kotlin runtime reads only Config members: '+[...rtRead].filter(n=>!fieldsAll.has(n)).join(','),[...rtRead].every(n=>fieldsAll.has(n)));
const dead=TF.filter(n=>!FL.some(f=>f[0]===n)&&!jsReads.includes(n)&&!ktReads.has(n));
ck('every toggle has a reader (FLAGS class, CFG read in JS, or Kotlin): dead = '+dead.join(','),dead.length===0);
const defOn=fields.filter(f=>f[1]).map(f=>f[0]);ck('scan: 21 toggles default on ('+defOn.length+')',defOn.length===21);
console.log(fail?fail+' FAILED':'ALL GREEN ('+TF.length+' toggles, '+defOn.length+' default on, '+FL.length+' FLAGS, '+jsReads.length+' CFG reads in JS)');process.exit(fail?1:0);
