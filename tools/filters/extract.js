// One-time/maintenance: builds filters/filters.json from the current css + selector lists + Presets.kt.
const fs=require('fs'),path=require('path');
const root=path.join(__dirname,'..','..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8');
const inj=fs.readFileSync(path.join(root,'app/src/main/assets/injection.js'),'utf8');
const arr=(name)=>{const m=inj.match(new RegExp('var '+name+' = \\[([\\s\\S]*?)\\]'));return [...m[1].matchAll(/'([^']*)'/g)].map(x=>x[1]);};
const sel={
  containers:arr('CONTAINERS'), title:arr('TITLE_SEL'), channel:arr('CHANNEL_SEL'),
  shortsLink:['a[href^="/shorts/"]'],
  shortsTags:['YTM-SHORTS-LOCKUP-VIEW-MODEL','YTD-REEL-ITEM-RENDERER'],
  searchResults:['ytm-search ytm-section-list-renderer','ytd-search #contents','ytm-single-column-browse-results-renderer'],
  searchCards:['ytm-video-with-context-renderer','ytd-video-renderer'],
  watchChannel:['.slim-owner-browse','.slim-video-metadata-owner','ytm-slim-video-metadata-section-renderer a[href^="/@"]','yt-channel-bar-header-view-model','ytd-watch-metadata #channel-name a','#owner #channel-name'],
  watchChannelBar:['yt-channel-bar-header-view-model'],
  shortsChannel:['ytm-reel-player-overlay-renderer a[href^="/@"]','yt-reel-channel-bar-view-model a[href^="/@"]','ytm-crawler-description a[href^="/@"]','.reel-player-overlay-renderer a[href^="/@"]','ytm-reel-player-renderer a[href^="/channel/"]'],
  comments:['ytm-comment-thread-renderer','ytd-comment-thread-renderer','ytd-comment-view-model'],
  autonav:['.ytp-autonav-toggle-button[aria-checked="true"]','.ytm-autonav-toggle-button[aria-checked="true"]','.autonav-toggle[aria-checked="true"]'],
  guideTitle:['#guide-section-title'], guideSection:['ytd-guide-section-renderer']
};
const pk=fs.readFileSync(path.join(root,'app/src/main/java/com/ytfocus/app/inject/Presets.kt'),'utf8');
const presets=[...pk.matchAll(/Preset\("(\w+)",\s*(true|false),\s*listOf\(([\s\S]*?)\)\)/g)].map(m=>({id:m[1],show:m[2]==='true',keywords:[...m[3].matchAll(/"([^"]*)"/g)].map(x=>x[1])}));
const out={schema:1,version:1,updated:'2026-12-05',css,selectors:sel,presets};
fs.mkdirSync(path.join(root,'filters'),{recursive:true});
fs.writeFileSync(path.join(root,'filters/filters.json'),JSON.stringify(out,null,1)+'\n');
console.log('selectors',Object.entries(sel).map(([k,v])=>k+':'+v.length).join(' '),'presets',presets.length,'css',css.length);
