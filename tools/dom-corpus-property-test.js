/* CI entry: the DOM-corpus property test on a deterministic sample of real pages.
 * Checks that no toggle hides the player, the search box, the app root or a card it
 * does not own, and that the keyword layer removes exactly the cards whose own text
 * carries the keyword. Full corpus: node tests/dom-corpus/property.js --full */
const { spawnSync } = require('child_process');
const path = require('path');
const script = path.join(__dirname, '..', 'tests', 'dom-corpus', 'property.js');
const r = spawnSync(process.execPath, [script, '--per-type', process.env.YTF_CORPUS_PER_TYPE || '3', '--settle', '250'], { stdio: 'inherit' });
if (r.error) { console.log('FAIL dom-corpus-property: ' + r.error.message); process.exit(1); }
if (r.status !== 0) { console.log('FAIL dom-corpus-property (exit ' + r.status + ')'); process.exit(1); }
