// a11y-setup-progress: the wizard progress bars speak "Step N of M" (stateDescription). Source model, no TalkBack run.
const fs=require('fs'),path=require('path');const root=path.join(__dirname,'..');
const rd=p=>fs.readFileSync(path.join(root,p),'utf8');
const sc=rd('app/src/main/java/com/ytfocus/app/ui/SetupScreen.kt');
const en=rd('app/src/main/res/values/strings.xml'),vi=rd('app/src/main/res/values-vi/strings.xml');
let fail=0;const ck=(n,ok)=>{if(!ok){fail++;console.log('FAIL',n);}else console.log('ok',n);};
ck('EN string "Step %1$d of %2$d"',/<string name="setup_step_of">Step %1\$d of %2\$d<\/string>/.test(en));
ck('VI string "Bước %1$d trong %2$d"',/<string name="setup_step_of">Bước %1\$d trong %2\$d<\/string>/.test(vi));
ck('stateDescription imported',/import androidx\.compose\.ui\.semantics\.stateDescription/.test(sc));
const row=sc.split('testTag("wizard_progress")')[0].split('\n').pop()+'testTag("wizard_progress")';
ck('progress row carries semantics stateDescription',/semantics\(mergeDescendants = true\) \{ stateDescription = /.test(sc.split('wizard_progress')[0].slice(-300)+sc.split('wizard_progress')[1].slice(0,200))||/stateDescription = progressSpoken/.test(sc));
ck('spoken text built from setup_step_of with step capped at SetupFlow.STEPS',/stringResource\(R\.string\.setup_step_of, minOf\(step, SetupFlow\.STEPS\), SetupFlow\.STEPS\)/.test(sc));
ck('no new visible text: the string is only used inside semantics',(sc.match(/setup_step_of/g)||[]).length===1);
console.log(fail?fail+' FAILED':'ALL GREEN');process.exit(fail?1:0);
