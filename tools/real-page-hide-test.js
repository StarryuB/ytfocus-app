// Keyword hiding on the REAL captured pages, not synthetic tags: for each capture, hide by a token taken from one real
// title, then every card whose own title carries that token (diacritics folded the way the app folds them) must be hidden
// and no other card may be. Cards the app hides for its own reasons (Shorts-only shelves, mixes) are counted apart.
// Run: NODE_PATH=<jsdom dir> node tools/real-page-hide-test.js
const fs=require('fs'),path=require('path'),zlib=require('zlib');const {JSDOM}=require(process.env.JSDOM_PATH||'jsdom');
const root=path.join(__dirname,'..'),dir=path.join(__dirname,'fixtures');
const SEL=JSON.parse(fs.readFileSync(path.join(root,'filters','filters.json'),'utf8')).selectors;
const src=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const CONT=SEL.containers.join(','),TITLE=SEL.title.join(',');
/* the containers filters.json hides under html.ytf-hide-inapt (its "Inapt Search Results" block) */
const AD_CONTAINERS='ytd-ad-slot-renderer,ytd-in-feed-ad-layout-renderer,ytd-promoted-sparkles-web-renderer,ytd-display-ad-renderer,ytd-brand-video-singleton-renderer,ytm-ad-slot-renderer,ytm-in-feed-ad-layout-renderer,ytm-promoted-sparkles-web-renderer,ad-slot-renderer,ytm-search-pyv-renderer';
const fold=s=>String(s||'').toLowerCase().normalize('NFKD').replace(/\p{M}+/gu,'').replace(/[đĐ]/g,'d');
const URLS={
 'search-results-mobile.html.gz':'https://m.youtube.com/results?search_query=x',
 'search-results-mix-mobile.html.gz':'https://m.youtube.com/results?search_query=x',
 'search-results-playlist-mobile.html.gz':'https://m.youtube.com/results?search_query=x',
 'search-results-channel-card-mobile.html.gz':'https://m.youtube.com/results?search_query=x',
 'channel-videos-mobile.html.gz':'https://m.youtube.com/@someone/videos',
 'watch-playlist-panel-mobile.html.gz':'https://m.youtube.com/watch?v=abc&list=PL1',
 'desktop-results.html.gz':'https://www.youtube.com/results?search_query=x',
 'desktop-channel-videos.html.gz':'https://www.youtube.com/@someone/videos',
 'desktop-playlist.html.gz':'https://www.youtube.com/playlist?list=PL1',
 'desktop-watch-mix.html.gz':'https://www.youtube.com/watch?v=abc&list=RD1'
};
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
let fails=0;const check=(n,ok,x)=>{console.log((ok?'ok   ':'FAIL ')+n+(x?' '+x:''));if(!ok)fails++;};
(async()=>{
 for(const f of Object.keys(URLS)){
   const p=path.join(dir,f);
   if(!fs.existsSync(p)){check(f+' present',false,'missing');continue;}
   const html=zlib.gunzipSync(fs.readFileSync(p)).toString('utf8');
   /* pick the token from a real title: longest word of the 3rd card, so the card itself is not the first thing on the page */
   const pre=new JSDOM(html).window.document;
   /* only real video cards: a card with a watch/shorts link and a title element. An ad card (googleadservices link, empty
      title) is not something the app matches, so a token taken from one would prove nothing. */
   const cards0=[...pre.querySelectorAll(CONT)].filter(c=>c.querySelector('a[href*="/watch?v="], a[href*="/shorts/"]')&&(c.querySelector(TITLE)||{}).textContent);
   const titles=cards0.map(c=>c.querySelector(TITLE).textContent.trim());
   let kw='';
   for(const t of titles.slice(0,8)){const w=(t.match(/[\p{L}\p{N}]{6,}/gu)||[])[0];if(w&&fold(t).split(/\s+/).filter(x=>fold(x)===fold(w)).length===1){kw=w;break;}}
   if(!kw){check(f+' yields a usable keyword',false,'no token');continue;}
   const dom=new JSDOM(html,{url:URLS[f],runScripts:'outside-only',pretendToBeVisual:true});
   const w=dom.window,d=w.document;
   w.eval(src.replace('__YTF_SELECTORS__',JSON.stringify(SEL)).replace('__YTF_CONFIG__',JSON.stringify({keywords:[kw],hideChannels:[],showKeywords:[],showOnChannels:true})));
   await sleep(900);
   const k=fold(kw);
   let want=0,got=0,miss=[],extra=[],appOwn=0;
   for(const c of d.querySelectorAll(CONT)){
     const t=c.querySelector(TITLE);const txt=fold((t?t.textContent:c.textContent)||'');
     const hid=c.classList.contains('ytf-keyword-hidden');
     if(c.hasAttribute('data-ytf-secs')){appOwn+=hid?1:0;continue;}
     const should=txt.includes(k);
     if(should)want++;
     if(hid)got++;
     if(should&&!hid)miss.push(((t?t.textContent:c.textContent)||'').trim().slice(0,50));
     if(!should&&hid)extra.push(((t?t.textContent:c.textContent)||'').trim().slice(0,50));
   }
   check(f+' ["'+kw+'"] hides every card that carries it',miss.length===0,miss.length+' missed of '+want+(miss.length?' e.g. '+JSON.stringify(miss.slice(0,2)):''));
   check(f+' ["'+kw+'"] hides nothing else',extra.length===0,extra.length?'wrongly hidden '+JSON.stringify(extra.slice(0,2)):'');
   check(f+' ["'+kw+'"] something was hidden at all',got>0,'hidden '+got+(appOwn?' (+'+appOwn+' Shorts-only)':''));
   /* Ads: filters.json hides these containers under html.ytf-hide-inapt (jsdom applies no served CSS, so this checks the
      structure instead of the pixels): every ad link and every "Ad"/"Sponsored" badge must sit INSIDE one of them, or the
      ad survives with the toggle on. */
   const adLinks=[...d.querySelectorAll('a[href*="googleadservices"],a[href*="doubleclick.net"]')];
   const badges=[...d.querySelectorAll('*')].filter(e=>e.children.length===0&&/^(ad|ads|advertisement|được tài trợ|tài trợ|sponsored|quảng cáo)$/i.test((e.textContent||'').trim()));
   const loose=adLinks.filter(a=>!a.closest(AD_CONTAINERS)).length+badges.filter(b=>!b.closest(AD_CONTAINERS)).length;
   check(f+' every ad sits in a container hideInapt hides',loose===0,adLinks.length+' ad links, '+badges.length+' badges, '+loose+' outside');
   dom.window.close();
 }
 console.log(fails?'FAIL real-page-hide':'PASS real-page-hide');process.exit(fails?1:0);
})();

