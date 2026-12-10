/* dump the final hidden set (nth-child path of every element carrying ytf-keyword-hidden or ytf-inapt-hidden) per fixture x config. Usage: NODE_PATH=<jsdom> node hd.js <repo dir>  (reads <dir>/app/src/main/assets/injection.js and <dir>/tests/dom-regression/fixtures/*.html.gz) */
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require('jsdom');
const dir=process.argv[2];const js=fs.readFileSync(path.join(dir,'app/src/main/assets/injection.js'),'utf8');
const SELJ=JSON.stringify(JSON.parse(fs.readFileSync(path.join(dir,'filters/filters.json'),'utf8')).selectors);
const fx=path.join(dir,'tests/dom-regression/fixtures');const files=fs.readdirSync(fx).filter(f=>/\.html(\.gz)?$/.test(f)).sort();
const CF=[{hideMixes:true},{hideShorts:true},{hidePlaylist:true},{keywords:['lofi','music','mix','official','live','vevo','remix']},{hideMixes:true,hideShorts:true,hidePlaylist:true,keywords:['lofi','music','official']}];
const urls={'search':'https://m.youtube.com/results?search_query=lofi'};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
const p=e=>{const a=[];for(;e&&e.parentElement;e=e.parentElement)a.push(e.tagName.toLowerCase()+':'+Array.prototype.indexOf.call(e.parentElement.children,e));return a.reverse().join('>')};
(async()=>{for(const f of files){const raw=fs.readFileSync(path.join(fx,f));const html=/\.gz$/.test(f)?zlib.gunzipSync(raw).toString('utf8'):raw.toString('utf8');
 for(let ci=0;ci<CF.length;ci++){const u=/watch/.test(f)?'https://m.youtube.com/watch?v=abc':/channel|chan/.test(f)?'https://m.youtube.com/@x':/search|results/.test(f)?urls.search:'https://m.youtube.com/';
  const w=new JSDOM(html,{url:u,runScripts:'outside-only',pretendToBeVisual:true}).window;
  try{w.eval(js.replace('__YTF_SELECTORS__',()=>SELJ).replace('__YTF_CONFIG__',()=>JSON.stringify(Object.assign({keywords:[],hideChannels:[],showKeywords:[],showChannels:[]},CF[ci]))));}catch(e){console.log(f,ci,'EVALERR',e.message);w.close();continue}
  await sleep(1800);
  const hid=[...w.document.querySelectorAll('.ytf-keyword-hidden,.ytf-inapt-hidden')].map(p).sort();
  console.log(f+' cfg'+ci+' hidden='+hid.length+' sha='+require('crypto').createHash('sha1').update(hid.join('|')).digest('hex').slice(0,12));
  w.close()}}
 process.exit(0)})();
