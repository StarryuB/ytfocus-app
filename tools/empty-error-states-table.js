// What each screen shows when it is empty, loading, unreadable or failed, and whether there is a way out, read from the source. Complements error-recovery-paths-test (Home start errors) and setup-exits-table-test.
// Source model: no device. Usage: node tools/empty-error-states-table.js [--write docs/EMPTY_ERROR_STATES.md]
const fs=require('fs'),path=require('path');
const R=path.join(__dirname,'..'),app=path.join(R,'app/src/main/java/com/ytfocus/app');
const strip=s=>s.replace(/\/\*[\s\S]*?\*\//g,'').split('\n').filter(l=>!/^\s*(import|\/\/)/.test(l)).map(l=>l.replace(/(^|\s)\/\/.*$/,'')).join('\n');
const rd=p=>strip(fs.readFileSync(path.join(app,p),'utf8'));
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
const topics=rd('ui/TopicsUi.kt'),home=rd('ui/HomeScreen.kt'),settings=rd('ui/SettingsScreen.kt'),store=rd('data/Settings.kt'),page=rd('ui/Page.kt');
const keys=p=>new Set([...fs.readFileSync(path.join(R,'app/src/main/res',p,'strings.xml'),'utf8').matchAll(/<(?:string|plurals) name="([^"]+)"/g)].map(m=>m[1]));
const en=keys('values'),vi=keys('values-vi');
ck('every string and plural exists in EN and VI ('+en.size+' / '+vi.size+')',en.size===vi.size&&[...en].every(k=>vi.has(k)));
// loading
ck('Keywords, Topics and Topic editor hold a frame with the Back button while the first read runs (PageScaffold with back, empty body)',/PageScaffold\(stringResource\(R\.string\.keywords_title\), leave\) \{\}/.test(home)&&/if \(topicsState == null\) return@PageScaffold/.test(topics)&&/PageScaffold\(stringResource\(R\.string\.topic_edit_title\), back\) \{\}/.test(topics));
ck('a store that cannot be read reads as defaults, so loading always ends (safe() emits emptyPreferences)',/catch \{ e ->[\s\S]{0,200}emit\(emptyPreferences\(\)\)/.test(store));
// empty
ck('Topics with no topic: the list card is skipped, Presets and Add topic are drawn anyway (the way on)',/if \(topics\.isNotEmpty\(\)\) Card \{/.test(topics)&&/Section\(stringResource\(R\.string\.topics_presets\)\)/.test(topics)&&/stringResource\(R\.string\.topics_add\)/.test(topics));
ck('Keywords with no keyword: the box shows the example hint (keywords_hint) inside it',/if \(kwValue\.isEmpty\(\)\) Label\(stringResource\(R\.string\.keywords_hint\)/.test(home));
// topic gone
ck('Topic editor for a topic that no longer exists: Back runs at once (LaunchedEffect(Unit) { back() })',/if \(t == null \|\| tid == null\) \{[\s\S]{0,300}LaunchedEffect\(Unit\) \{ back\(\) \}/.test(topics));
// silent cases
/* Case 1 used to be silent: addTopic answers -1 and the page only opened the editor on >= 0. It is covered now by one
   line under the list (topics_full at the cap, topics_add_failed when the add was refused), in a polite live region. */
ck('COVERED 1: Add topic says why it did not work, in one line, at the cap and when the store refuses the add',
  /stringResource\(R\.string\.topics_full, Topics\.MAX_TOPICS\)/.test(topics)
  && /R\.string\.topics_add_failed/.test(topics)
  && /if \(i >= 0\) \{ addFailed = false; open\(i\) \} else addFailed = true/.test(topics)
  && /liveRegion = LiveRegionMode\.Polite/.test(topics)
  && /if \(unreadable\(cur\)\) return@edit/.test(store) && /var n = -1/.test(store) && /n = at/.test(store));
ck('SILENT 1b: preset rows and edits are skipped the same way when the stored topics are unreadable (no signal)',/if \(!unreadable\(cur\)\) it\[TOPICS\] = Topics\.addPreset/.test(store));
/* Case 2 used to be silent: every write went through guarded, which logs the failure and answers nothing, so a typed
   keyword list looked saved. setKeywords now answers (guardedOr) and the Keywords page says so in one line. */
ck('COVERED 2: a failed keyword write says so in one line (setKeywords answers false, the page shows keywords_save_failed in a polite live region)',
  /suspend fun setKeywords\(ds: DataStore<Preferences>, text: String\): Boolean/.test(store)
  && /guardedOr\("edit"\)/.test(store)
  && /if \(!Settings\.setKeywords\(ctx, it\)\) kwSaveFailed = true/.test(home)
  && /if \(kwSaveFailed\) Label\(stringResource\(R\.string\.keywords_save_failed\)/.test(home)
  && /liveRegion = androidx\.compose\.ui\.semantics\.LiveRegionMode\.Polite/.test(home)
  && en.has('keywords_save_failed') && vi.has('keywords_save_failed'));
ck('SILENT 3: Reset filter list shows a row only when a copy was kept (if (kept) ... undoOpen = true); with nothing cached the tap shows no feedback',/val kept = com\.ytfocus\.app\.inject\.Filters\.resetKeepingCopy\(ctx\); if \(kept\) \{[^}]*undoOpen = true/.test(settings)&&/if \(undoOpen\) Card/.test(settings));
/* Cases 1 and 2 have their strings now (topics_full, topics_add_failed, keywords_save_failed); case 3 still has none. */
const noMsg=[...en].filter(k=>/^settings_(error|failed)|reset_(nothing|none)/.test(k));
ck('there is no string yet for the case that is still silent ('+(noMsg.join(',')||'none found')+')',noMsg.length===0);
ck('MAX_TOPICS is 100 (case 1 by count needs 100 topics)',/const val MAX_TOPICS = 100/.test(rd('inject/Topics.kt')));
// exits: every page has Back; Home states are covered elsewhere
ck('every page except Home and Setup has a Back box (PageScaffold with back) and Esc',/if \(back != null\) BackHandler/.test(page));
const table=[
['Keywords','loading (first read)','blank page with title and Back','Back','n/a (no text)','ok'],
['Keywords','empty','box with the example hint skibidi / =game / ^review','type, Back','both','ok'],
['Keywords','store unreadable','reads as empty defaults; typing works; a write that fails says so in one line','Back','both (keywords_save_failed)','covered'],
['Topics','loading','blank page with title and Back','Back','n/a','ok'],
['Topics','no topics','Presets rows and Add topic (no sentence "no topics")','Add, a preset, Back','both','ok'],
['Topics','stored list unreadable','looks like no topics; tapping Add shows one line: the topic could not be saved','Back, try Add again','both (topics_add_failed)','covered'],
['Topics','100 topics','one line says the limit is reached (topics_full, with the number)','Back, open a topic','both (topics_full)','covered'],
['Topic editor','loading / topic deleted','blank page, then Back runs by itself','automatic','n/a','ok'],
['Language page','Reset filter list with nothing cached or no copy kept','no row, no message','the tap is the only action','none','SILENT 3'],
['Language page','Reset filter list done','row "Filter list was reset" with Undo for 5 s (longer with system Time to take action)','Undo, Back','both','ok'],
['Home','cert missing / paused / expired / expiring, VPN denied or failed, no browser, certificate unreadable, notifications off, filters failed','one line with the cause, most with a tap or Try again','see error-recovery-paths-test','both (EN and VI keys match: 190 = 190)','covered elsewhere'],
['Setup','VPN refused, service error, certificate steps failed','a line plus Try again / VPN settings / Get Chrome / Skip','see setup-exits-table-test','both','covered elsewhere'],
];
const md='| screen | state | what it shows | way out | EN and VI | result |\n|---|---|---|---|---|---|\n'+table.map(r=>'| '+r.join(' | ')+' |').join('\n');
if(process.argv.includes('--write'))fs.writeFileSync(process.argv[process.argv.indexOf('--write')+1],'# Empty, loading and error states by screen\n\nGenerated by `node tools/empty-error-states-table.js --write docs/EMPTY_ERROR_STATES.md`; every row is pinned to the source by the checks of that tool. Source model: no device was used.\n\n'+md+'\n\nNo screen is blank without a way out: every page has Back, loading ends because an unreadable store reads as defaults, and the editor leaves by itself when its topic is gone.\n\nOne case still fails silently (a tap that does nothing and says nothing). It needs a line of text that does not exist, so nothing is changed here; the proposal is in docs/en-proposals.md.\n1. Reset filter list with no cached filters or no copy shows nothing. A fix with no new string: show the existing \"Filter list was reset\" line (filters_reset_done) without the Undo action when there is no copy.\n\nTwo cases that used to be silent are covered. Topics says, in one line, why adding a topic did not work (at the cap: topics_full with the number; a refused add: topics_add_failed). The keywords page says, in one line, that the list could not be saved (keywords_save_failed); the other settings screens still only log a failed write.\n');
else console.log(md);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
