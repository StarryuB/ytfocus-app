// header-search: with hideHeader on, the search box and the search button of the real mobile pages must stay usable (jsdom, committed captures; Kotlin not run).
// "Usable" here = neither the element nor any ancestor matches a rule of html.ytf-hide-header (the CSS cascade of YouTube's own sheet is not loaded, so this is the effect of OUR rules only).
// Real finding behind it: on every mobile capture the search box, the search button and the results query bar live INSIDE ytm-mobile-topbar-renderer, and on Home the one outside entry point
// (ytm-search-bar-entry-point-view-model) sits inside ytm-rich-section-renderer, which hideHome (default on) already hides: no second search path.
// Also pins: the logo, the page title and the Open App button ARE hidden (that is what the toggle is for).
const fs=require('fs'),zlib=require('zlib'),path=require('path');const {JSDOM}=require('jsdom');
const root=path.join(__dirname,'..');
const css=fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8').replace(/\/\*[\s\S]*?\*\//g,'');
const hh=[];for(const m of css.matchAll(/([^{}]+)\{[^}]*\}/g))for(const p of m[1].split(','))if(p.trim().startsWith('html.ytf-hide-header '))hh.push(p.trim().slice('html.ytf-hide-header '.length));
const hidden=e=>{for(let x=e;x;x=x.parentElement)for(const s of hh){try{if(x.matches(s))return true}catch(_){}}return false};
let bad=0;const ck=(n,ok)=>{if(!ok){bad++;console.log('FAIL',n);}};
const PAGES=['home','m-search','search','watch','watch-playlist-hydrated','channel','channel-shorts','channel-videos','channel-videos-real','shorts','subscriptions'];
const KEEP=['yt-searchbox','button.topbar-button-search-button','button.ytSearchboxComponentSearchButton','div.search-bar'];
const GO=['ytm-home-logo','.mobile-topbar-title','.mobile-topbar-header-sign-in-button:has(a[href*="mweb_c3_open_app"])'];
let nKeep=0,nGo=0;
for(const p of PAGES){
  const d=new JSDOM(zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures',p+'.html.gz'))).toString()).window.document;
  const kept=KEEP.flatMap(s=>[...d.querySelectorAll(s)]);
  ck(p+': the page has a search element in the top bar ('+kept.length+')',kept.length>0);
  for(const e of kept){nKeep++;ck(p+': '+e.tagName.toLowerCase()+'.'+String(e.className).split(' ')[0]+' stays (not hidden by hideHeader)',!hidden(e));}
  for(const s of GO)for(const e of d.querySelectorAll(s)){nGo++;ck(p+': '+s+' is hidden by hideHeader',hidden(e));}
}
{const d=new JSDOM(zlib.gunzipSync(fs.readFileSync(path.join(root,'tests/dom-regression/fixtures/home.html.gz'))).toString()).window.document;
 const e=d.querySelector('ytm-search-bar-entry-point-view-model');ck('home: the outside search entry point exists',!!e);
 ck('home: it sits inside ytm-rich-section-renderer, which hideHome hides (so it is no second path)',!!e&&!!e.closest('ytm-rich-section-renderer'));
 ck('hideHome has a rule for ytm-rich-section-renderer on the home page',/html\.ytf-hide-home\[data-ytf-page="home"\] ytm-browse ytm-rich-section-renderer/.test(fs.readFileSync(path.join(root,'app/src/main/assets/injection.css'),'utf8')));}
/* SYNTH, not a capture: the slot's class name is the sign-in slot, and no committed capture carries the Sign in
   variant (all 107 real slot elements in the captures hold the Open App anchor). On a phone with no Google account the
   same slot carries the Sign in button, and hiding the slot hid the only way to sign in (2026-12-19). This page pins
   both halves: the Sign in button stays, the Open App button still goes. */
{const html='<html><body><ytm-mobile-topbar-renderer><div class="mobile-topbar-header-sign-in-button"><a href="https://accounts.google.com/ServiceLogin?continue=x">Sign in</a></div><div class="mobile-topbar-header-sign-in-button"><a href="/watch?v=abc&amp;feature=mweb_c3_open_app_1">Open App</a></div></ytm-mobile-topbar-renderer></body></html>';
 const d=new JSDOM(html).window.document;
 const si=d.querySelector('.mobile-topbar-header-sign-in-button a[href*="ServiceLogin"]');
 const oa=d.querySelector('.mobile-topbar-header-sign-in-button a[href*="mweb_c3_open_app"]');
 ck('synthetic: the page has one Sign in button and one Open App button',!!si&&!!oa);
 ck('synthetic: the Sign in button stays visible with hideHeader on',!!si&&!hidden(si));
 ck('synthetic: the Open App button is still hidden with hideHeader on',!!oa&&hidden(oa));}
console.log(bad?bad+' FAILED':'ALL GREEN (11 mobile pages: '+nKeep+' search elements stay, '+nGo+' logo/title/Open App elements are hidden)');process.exit(bad?1:0);
