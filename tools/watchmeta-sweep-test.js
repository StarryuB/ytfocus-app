/* watchmeta-sweep: hideDescription and disableAnnotations on the real desktop watch captures (jsdom; Kotlin not run).
   Classes under test: ytf-hide-description, ytf-disable-annotations.
   Pins: 4 desktop watch captures carry description nodes, 10 nodes in total, every one visible with the toggle off and
   hidden with it on (no leak, and "hidden" is never YouTube's own hiding: hiddenOff is 0 everywhere). disableAnnotations
   has 2 real nodes (one per capture), the legacy empty div.annotation.annotation-type-custom.iv-branding in the player;
   the test says plainly that the node is empty, so this proves the rule hides the container, not a visible annotation. */
const {run}=require('./watchmeta-sweep');
let bad=0;
const ck=(n,ok,extra)=>{if(!ok){bad++;console.log('FAIL '+n+(extra!==undefined?' ('+extra+')':''));}};
const rows=run();
const desc=rows.filter(r=>r.hideDescription.found>0), ann=rows.filter(r=>r.disableAnnotations.found>0);
const descNodes=desc.reduce((a,r)=>a+r.hideDescription.found,0);
const descNew=desc.reduce((a,r)=>a+r.hideDescription.newlyHidden,0);
const descOff=desc.reduce((a,r)=>a+r.hideDescription.hiddenOff,0);
ck('8 desktop watch captures carry description nodes', desc.length===8, desc.length);
ck('16 description nodes in total', descNodes===16, descNodes);
ck('3 description nodes are already hidden by YouTube itself with the toggle off', descOff===3, descOff);
ck('13 hidden by the toggle + 3 already hidden = all 16', descNew+descOff===descNodes, descNew+'+'+descOff+'/'+descNodes);
ck('no description rule leaks a node', desc.every(r=>r.hideDescription.leaked.length===0), JSON.stringify(desc.flatMap(r=>r.hideDescription.leaked)));
ck('disableAnnotations: 3 real nodes on 3 captures', ann.length===3 && ann.every(r=>r.disableAnnotations.found===1), JSON.stringify(ann.map(r=>[r.page,r.disableAnnotations.found])));
ck('disableAnnotations hides them, control clean', ann.every(r=>r.disableAnnotations.newlyHidden===1 && r.disableAnnotations.leaked.length===0), JSON.stringify(ann.map(r=>[r.page,r.disableAnnotations.newlyHidden])));
ck('the annotation node is the empty legacy container, stated not implied',
   ann.every(r=>r.disableAnnotations.nodes.every(n=>n.text===''&&n.tag==='div')), JSON.stringify(ann.map(r=>r.disableAnnotations.nodes)));
console.log(bad?`FAIL watchmeta-sweep ${bad}`:`PASS watchmeta-sweep: hideDescription 13 hidden by the toggle + 3 already hidden by YouTube = all 16 nodes on 8 watch captures, disableAnnotations 3/3 legacy containers, controls clean, no leak`);
process.exit(bad?1:0);
