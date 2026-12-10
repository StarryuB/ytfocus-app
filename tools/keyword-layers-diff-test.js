// DOM layer vs the Kotlin JSON layer for keyword syntax (=word, ^prefix, !exclude, !=exclude).
// injection.js is run in jsdom on synthetic cards; the hidden matrix must equal the one KeywordLayersDifferentialTest.kt expects of JsonFilter
// (that file is the single source: cards and expected matrix are parsed from it, so the two layers cannot drift apart unnoticed).
const fs=require('fs'),path=require('path');const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const root=require('path').join(__dirname,'..');
const src=fs.readFileSync(root+'/app/src/main/assets/injection.js','utf8');
const sel=JSON.stringify(JSON.parse(fs.readFileSync(root+'/filters/filters.json','utf8')).selectors);
const kt=fs.readFileSync(root+'/app/src/test/java/com/ytfocus/app/inject/KeywordLayersDifferentialTest.kt','utf8');
const cards=[...kt.slice(kt.indexOf('private val cards'),kt.indexOf('private val expectedHidden')).matchAll(/Pair\("((?:[^"\\]|\\.)*)",\s*"((?:[^"\\]|\\.)*)"\)/g)].map(m=>[m[1],m[2]]);
const exp={};for(const m of kt.slice(kt.indexOf('private val expectedHidden')).matchAll(/"([^"]+)"\s+to\s+listOf\(([^)]*)\)/g))exp[m[1]]=m[2].split(',').map(x=>x.trim()==='true');
const kws=Object.keys(exp);
(async()=>{let bad=0;const res={};
const fail=m=>{bad++;console.log('FAIL '+m);};
if(cards.length<8)fail('parsed only '+cards.length+' cards from KeywordLayersDifferentialTest.kt (expected 8): the Kotlin test changed shape');
if(kws.length<6)fail('parsed only '+kws.length+' keyword rows from KeywordLayersDifferentialTest.kt (expected 6)');
for(const kw of kws){
 if(exp[kw].length!==cards.length){fail(kw+': expected row has '+exp[kw].length+' values for '+cards.length+' cards');continue;}
 const html='<body>'+cards.map((c,i)=>`<ytd-video-renderer id="c${i}"><a id="video-title">${c[0]}</a><div id="channel-name"><a>${c[1]}</a></div></ytd-video-renderer>`).join('')+'</body>';
 const dom=new JSDOM(html,{url:'https://www.youtube.com/results?search_query=x',runScripts:'outside-only',pretendToBeVisual:true});
 dom.window.eval(src.replace('__YTF_SELECTORS__',sel).replace('__YTF_CONFIG__',JSON.stringify({hideShorts:false,hideMixes:false,hidePlaylist:false,keywords:[kw],showKeywords:[],showOnChannels:true})));
 await new Promise(r=>setTimeout(r,400));
 res[kw]=cards.map((c,i)=>dom.window.document.getElementById('c'+i).classList.contains('ytf-keyword-hidden'));
 const diff=cards.map((c,i)=>res[kw][i]!==exp[kw][i]?`${JSON.stringify(c)} dom=${res[kw][i]} kotlin-expects=${exp[kw][i]}`:null).filter(Boolean);
 if(diff.length)fail(kw+' | '+diff.join(' ; ')); else console.log('PASS '+kw);
 dom.window.close();
}
try{fs.writeFileSync(require('os').tmpdir()+'/dom-matrix.json',JSON.stringify({cards,res}));}catch(e){}
console.log(bad?'FAIL keyword-layers-diff: '+bad+' problem(s)':'PASS keyword-layers-diff: '+kws.length+' keyword rows x '+cards.length+' cards');
process.exit(bad?1:0)})();
