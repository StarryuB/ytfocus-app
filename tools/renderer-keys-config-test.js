/* The JSON renderer keys are configurable (filters.json "renderers") with the Kotlin sets as the floor. This test keeps the two
   sides honest, statically (Kotlin is not run here):
     1. every group filters.json names is a group RendererKeys knows, and each list is exactly the built-in set of that group,
        so a shipped list that silently narrows a group fails here instead of at runtime;
     2. RendererKeys carries the built-in sets and a group a list does not name falls back to them (applyFrom's `?:` chain);
     3. FilterList really parses the optional key and Filters really applies it to the active list;
     4. JsonFilter reads the sets through RendererKeys instead of keeping its own literals, so the applied list takes effect.
   Usage: node tools/renderer-keys-config-test.js */
const fs = require('fs'), path = require('path');
const root = path.join(__dirname, '..');
const rd = (p) => fs.readFileSync(path.join(root, p), 'utf8');
let bad = 0;
const t = (n, v, extra) => { console.log((v ? 'PASS ' : 'FAIL ') + n + (extra !== undefined ? ' (' + extra + ')' : '')); if (!v) bad++; };

const RK = rd('app/src/main/java/com/ytfocus/app/inject/RendererKeys.kt');
const FL = rd('app/src/main/java/com/ytfocus/app/inject/FilterList.kt');
const JF = rd('app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt');
const cfg = JSON.parse(rd('filters/filters.json'));

function defaultSet(name) {
  const m = RK.match(new RegExp('val ' + name + ': Set<String> = setOf\\(([\\s\\S]*?)\\)\\n'));
  if (!m) return null;
  return (m[1].match(/"([^"]+)"/g) || []).map((s) => s.slice(1, -1));
}
const DEFAULTS = {
  shorts: defaultSet('DEFAULT_SHORTS'),
  plainVideo: defaultSet('DEFAULT_PLAIN_VIDEO'),
  shortsLeaf: defaultSet('DEFAULT_SHORTS_LEAF'),
  video: defaultSet('DEFAULT_VIDEO'),
};
const GROUPS = (RK.match(/val GROUPS = listOf\(([^)]*)\)/) || [null, ''])[1].match(/"([^"]+)"/g).map((s) => s.slice(1, -1));

t('RendererKeys declares four built-in sets', Object.values(DEFAULTS).every((v) => Array.isArray(v) && v.length > 0));
t('RendererKeys.GROUPS names exactly the four groups', GROUPS.length === 4 && Object.keys(DEFAULTS).every((g) => GROUPS.indexOf(g) !== -1), GROUPS.join(','));

const shipped = cfg.renderers || {};
t('filters.json ships a renderers object', !!cfg.renderers && Object.keys(shipped).length > 0);
for (const g of GROUPS) {
  const a = shipped[g], b = DEFAULTS[g];
  const same = Array.isArray(a) && Array.isArray(b) && a.length === b.length && b.every((x) => a.indexOf(x) !== -1);
  t('filters.json ' + g + ' is the built-in set (' + (Array.isArray(a) ? a.length : 'missing') + ' keys)', same);
}
t('no group in filters.json that RendererKeys does not know', Object.keys(shipped).every((g) => GROUPS.indexOf(g) !== -1));

t('applyFrom falls back to the built-in set for every group', GROUPS.every((g) => RK.indexOf('m["' + g + '"]') !== -1));
t('FilterList parses the optional renderers object', FL.indexOf('o.has("renderers")') !== -1);
t('FilterList validates against RendererKeys.GROUPS', FL.indexOf('for (g in RendererKeys.GROUPS)') !== -1);
t('FilterList rejects a key that is not a renderer name', FL.indexOf('RENDERER_KEY.matches(s)') !== -1);
t('Filters applies the groups of the list it activates', FL.indexOf('RendererKeys.applyFrom(') !== -1);
const ASSIGNS = (FL.match(/current = /g) || []).length;
const APPLIED = (FL.match(/RendererKeys\.applyFrom\(/g) || []).length;
t('every activation of current re-applies the renderer groups', ASSIGNS > 0 && APPLIED === ASSIGNS, ASSIGNS + ' assignment(s), ' + APPLIED + ' applyFrom call(s)');

t('JsonFilter reads the shorts set through RendererKeys', JF.indexOf('get() = RendererKeys.shorts') !== -1);
t('JsonFilter reads the plain-video set through RendererKeys', JF.indexOf('get() = RendererKeys.plainVideo') !== -1);
t('JsonFilter reads the shorts-leaf set through RendererKeys', JF.indexOf('get() = RendererKeys.shortsLeaf') !== -1);
t('JsonFilter reads the video set through RendererKeys', JF.indexOf('get() = RendererKeys.video') !== -1);
t('JsonFilter keeps no renderer-key literal of its own', JF.indexOf('"reelItemRenderer"') === -1 && JF.indexOf('"videoWithContextRenderer", "playlistVideoRenderer"') === -1);

console.log(bad ? 'FAIL renderer-keys-config ' + bad : 'PASS renderer-keys-config');
process.exit(bad ? 1 : 0);
