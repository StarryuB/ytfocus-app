'use strict';
/* ON_STOP DataStore flushes must survive composition teardown on a recreate.
   rememberCoroutineScope is cancelled when the composition leaves (dispose on destroy),
   and AndroidUiDispatcher posts every launch to the main handler. On a recreate
   (rotate, language, font scale, dark/light) onStop and onDestroy run in the same
   main-thread task, so a plain scope.launch queued at ON_STOP is cancelled before it
   runs and the write is silently dropped. NonCancellable keeps the write alive.
   Source-text checks; nothing here ran on a device. */
const fs = require('fs'), path = require('path'), assert = require('assert');
const ROOT = path.join(__dirname, '..');
const rd = f => fs.readFileSync(path.join(ROOT, f), 'utf8');
let failed = 0, n = 0;
const T = (name, f) => { n++; try { f(); } catch (e) { failed++; console.log('FAIL ' + name + ' - ' + e.message); } };
const hs = rd('app/src/main/java/com/ytfocus/app/ui/HomeScreen.kt');
const tu = rd('app/src/main/java/com/ytfocus/app/ui/TopicsUi.kt');
const onStopLaunches = src => {
  const out = [];
  src.split('\n').forEach((l, i) => { if (/ON_STOP/.test(l) && /scope\.launch/.test(l)) out.push((i + 1) + ': ' + l.trim()); });
  return out;
};
T('topic editor ON_STOP flush exists', () => assert.ok(onStopLaunches(tu).length >= 1));
T('keywords ON_STOP flush exists', () => assert.ok(onStopLaunches(hs).length >= 1));
T('every ON_STOP launch carries NonCancellable', () => {
  for (const [f, src] of [['HomeScreen.kt', hs], ['TopicsUi.kt', tu]]) {
    for (const l of onStopLaunches(src)) assert.ok(/scope\.launch\(kotlinx\.coroutines\.NonCancellable\)/.test(l), f + ' line ' + l);
  }
});
T('topic editor ON_STOP flush is NonCancellable', () => assert.ok(/ON_STOP\) \{ dropPendingText\(\); scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ latestFlush\(\) \} \}/.test(tu)));
T('keywords ON_STOP flush is NonCancellable (and reads the answer, so a refused write is said on screen)', () => assert.ok(/ON_STOP\) \{ kwCommitted = null; scope\.launch\(kotlinx\.coroutines\.NonCancellable\) \{ keywords\?\.let \{ if \(!Settings\.setKeywords\(ctx, it\)\) kwSaveFailed = true \} \} \}/.test(hs)));
T('checks can fail', () => assert.ok(!/scope\.launch\(kotlinx\.coroutines\.NonCancellable\)/.test('scope.launch { x() }')));
if (failed) { console.log('FAIL ' + failed + ' of ' + n); process.exit(1); } else console.log('ALL GREEN (' + n + ' checks)');
