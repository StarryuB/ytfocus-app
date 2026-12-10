// FilterUpdater.update must let a signed list that revokes the cached version through the version floor (else a runaway version, e.g. 1,000,000, can never be replaced).
// Source pin (Kotlin test FilterRollbackTest is not run on this rig). Exit 1 = the floor check ignores revoke.
import fs from 'node:fs'; import path from 'node:path'; import { fileURLToPath } from 'node:url';
const root = path.join(path.dirname(fileURLToPath(import.meta.url)), '../..');
const s = fs.readFileSync(path.join(root, 'app/src/main/java/com/ytfocus/app/inject/FilterList.kt'), 'utf8');
const a = s.indexOf('fun update(current: FilterList'), b = s.indexOf('object Filters');
const body = s.slice(a, b);
const line = body.split('\n').find(l => /parsed\.version <= floor/.test(l)) || '';
const ok = /revoke/.test(line) || /revokesCache/.test(line);
console.log(ok ? 'ok   the floor check looks at revoke' : 'FAIL the floor check (parsed.version <= floor) ignores revoke[]');
process.exit(ok ? 0 : 1);
