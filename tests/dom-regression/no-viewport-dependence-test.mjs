// Pin: hiding (ytf-keyword-hidden, data-ytf-sec) does not depend on viewport width, font scale or media queries.
// jsdom has no layout, so the pin is on the source: no width/zoom API in injection.js, and the hide css has no @media.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '../..');
const js = fs.readFileSync(path.join(root, 'app/src/main/assets/injection.js'), 'utf8');
const fj = JSON.parse(fs.readFileSync(path.join(root, 'filters/filters.json'), 'utf8'));
const css = JSON.stringify(fj);
let pass = 0, fail = 0;
function t(name, ok) { console.log((ok ? ' PASS ' : ' FAIL ') + name); ok ? pass++ : fail++; }
t('injection.js is the real 62 KB script (an empty one passes all absence checks vacuously)', js.length > 40000 && js.includes('ytf-keyword-hidden'));
for (const api of ['innerWidth', 'outerWidth', 'matchMedia', 'devicePixelRatio', 'visualViewport', 'textZoom', 'clientWidth', 'screen.width'])
  t('injection.js does not read ' + api, js.indexOf(api) === -1);
t('filters.json has the hide rule', /\.ytf-keyword-hidden \{ display: none !important; \}/.test(css));
t('filters.json has no @media', css.indexOf('@media') === -1);
t('filters.json has no @container / @supports around the hide rule', !/@(container|supports)/.test(css));
console.log('ran ' + (pass + fail) + ' cases: ' + pass + ' pass, ' + fail + ' fail');
process.exit(fail ? 1 : 0);
