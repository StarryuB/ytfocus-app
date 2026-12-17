// tools/release/prepare.py must move every place that states the current build, and the tree it
// writes must pass the repo's own version gate (tools/version-sync-test.js, run for real inside a
// throwaway copy). tools/release/normalize-apk.py must turn two differently written zip containers
// into the same bytes, because that is the whole reproducibility claim.
const fs = require('fs'), os = require('os'), path = require('path'), cp = require('child_process');
const REPO = path.join(__dirname, '..');
let bad = 0;
const ok = (c, m) => { console.log((c ? 'ok   ' : 'FAIL ') + m); if (!c) bad++; };
const sh = (cmd, args, cwd) => cp.spawnSync(cmd, args, { cwd, encoding: 'utf8' });

function fixture() {
  const root = fs.mkdtempSync(path.join(os.tmpdir(), 'rel-'));
  const w = (p, s) => { fs.mkdirSync(path.dirname(path.join(root, p)), { recursive: true }); fs.writeFileSync(path.join(root, p), s); };
  w('app/build.gradle.kts', 'android {\n    defaultConfig {\n        versionCode = 58\n        versionName = "1.48"\n    }\n}\n');
  w('CHANGELOG.md', '# Changelog\n\nOnly items checked by a test or on the rig are under "Verified".\n\n## Unreleased\n- something in flight\n\n## 1.48 (versionCode 58)\n- older item\n');
  w('docs/RELEASE_NOTES_1.48.md', '# YTFocus 1.48 release notes (DRAFT)\n\nversionCode 58, versionName 1.48.\n');
  w('docs/RELEASE_NOTES_1.48.vi.md', '# YTFocus 1.48 ghi chú phát hành (DRAFT)\n\nversionCode 58, versionName 1.48.\n');
  w('STATUS.md', '# YTFocus status\n\n- Current RC: 1.48 vc58 on the premerge lanes.\n');
  w('docs/RC_CHECKLIST.md', '# RC checklist\n\n- [ ] DocClaimsTest wants it is 58 at 1.48 written here.\n');
  w('docs/RC_CHECKLIST.vi.md', '# RC checklist\n\n- [ ] DocClaimsTest muốn (1.48 là 58) ở đây.\n');
  w('docs/RC_STATUS.md', '| 3. versionName | CHUA | app/build.gradle.kts hiện versionCode 58, versionName 1.48 | coordinator |\n');
  fs.mkdirSync(path.join(root, 'tools'), { recursive: true });
  fs.copyFileSync(path.join(REPO, 'tools', 'version-sync-test.js'), path.join(root, 'tools', 'version-sync-test.js'));
  const g = (...a) => cp.spawnSync('git', a, { cwd: root, encoding: 'utf8' });
  g('init', '-q'); g('config', 'user.name', 'fixture'); g('config', 'user.email', 'fixture@example.invalid');
  const commit = (msg) => { g('add', '-A'); g('commit', '-q', '-m', msg); };
  commit('chore: fixture root');
  fs.writeFileSync(path.join(root, 'feature.txt'), 'a'); commit('feat(keywords): block a channel by name');
  fs.writeFileSync(path.join(root, 'fix.txt'), 'b'); commit('fix(vpn): keep the choice across a consent reset');
  fs.writeFileSync(path.join(root, 'docs.txt'), 'c'); commit('docs: note the limits (#42)');
  return root;
}

const prep = path.join(REPO, 'tools', 'release', 'prepare.py');
const eng = path.join(REPO, 'tools', 'release', 'english-only.py');
const pkg = path.join(REPO, 'tools', 'release', 'package.py');
const norm = path.join(REPO, 'tools', 'release', 'normalize-apk.py');
const root = fixture();
try {
  let r = sh('python3', [prep, '--bump', 'next'], root);
  ok(r.status === 0, 'prepare --bump next exits 0' + (r.status ? ': ' + (r.stdout + r.stderr).slice(-300) : ''));
  ok(/VERSION 1\.49 vc59 \(was 1\.48 vc58\), 3 commits/.test(r.stdout), "prepare reports 1.49 vc59 from 1.48 vc58 and counts the commits after the base");

  const rd = (p) => fs.readFileSync(path.join(root, p), 'utf8');
  ok(/versionCode = 59/.test(rd('app/build.gradle.kts')) && /versionName = "1\.49"/.test(rd('app/build.gradle.kts')), 'app/build.gradle.kts carries the new version');
  const cl = rd('CHANGELOG.md');
  ok(/^## 1\.49 \(versionCode 59\)$/m.test(cl), 'CHANGELOG has the new versioned heading');
  ok(cl.indexOf('## 1.49 (versionCode 59)') < cl.indexOf('## Unreleased'), 'the new section sits above the Unreleased section');
  ok(/feat|New/.test(cl) && cl.includes('block a channel by name'), 'CHANGELOG carries the commit subject');
  ok(/^### New$/m.test(cl) && /^### Fix$/m.test(cl), 'commits are grouped by their conventional-commit prefix');
  ok(/#42/.test(cl), 'a pull-request number survives into the entry');
  ok(rd('docs/RELEASE_NOTES_1.49.md').split('\n')[0].includes('YTFocus 1.49 '), 'EN release notes name 1.49 on the first line');
  ok(!fs.existsSync(path.join(root, 'docs/RELEASE_NOTES_1.49.vi.md')), 'no Vietnamese release notes are written: the published text is English only');
  ok(/Current RC: 1\.49 vc59/.test(rd('STATUS.md')), 'STATUS.md Current RC moved');
  ok(/it is 59 at 1\.49/.test(rd('docs/RC_CHECKLIST.md')), 'RC_CHECKLIST.md moved');
  ok(/\(1\.49 là 59\)/.test(rd('docs/RC_CHECKLIST.vi.md')), 'RC_CHECKLIST.vi.md moved');
  ok(/hiện versionCode 59, versionName 1\.49/.test(rd('docs/RC_STATUS.md')), 'RC_STATUS.md moved');
  ok(/no verification claim|nothing in this section is a verification claim/i.test(cl), 'the generated section says it is not evidence');

  r = sh('node', ['tools/version-sync-test.js'], root);
  ok(r.status === 0 && /ALL GREEN/.test(r.stdout), "the repo's own version gate passes on the tree prepare.py wrote" + (r.status ? ': ' + (r.stdout + r.stderr).slice(-400) : ''));

  r = sh('python3', [prep, '--check'], root);
  ok(r.status === 0 && /VERSION-SYNC OK 1\.49 vc59 in all 7 places/.test(r.stdout), 'prepare --check passes on a consistent tree');

  fs.writeFileSync(path.join(root, 'STATUS.md'), '# YTFocus status\n\n- Current RC: 1.49 vc58 on the premerge lanes.\n');
  r = sh('python3', [prep, '--check'], root);
  ok(r.status !== 0 && /STATUS\.md says 1\.49 vc58/.test(r.stdout), 'prepare --check fails and names the drift when a place disagrees');
  fs.writeFileSync(path.join(root, 'STATUS.md'), '# YTFocus status\n\n- Current RC: 1.49 vc59 on the premerge lanes.\n');

  const before = rd('app/build.gradle.kts');
  r = sh('python3', [prep, '--bump', 'next', '--dry-run'], root);
  ok(r.status === 0 && /WOULD SET versionName 1\.50/.test(r.stdout), '--dry-run says what it would set');
  ok(rd('app/build.gradle.kts') === before, '--dry-run writes nothing');

  r = sh('python3', [prep, '--version', '2.0', '--dry-run'], root);
  ok(r.status === 0 && /WOULD SET versionName 2\.0 versionCode 60/.test(r.stdout), 'an explicit --version is used and versionCode still goes up by one');

  r = sh('python3', [eng], root);
  ok(r.status === 0 && /ENGLISH-ONLY OK/.test(r.stdout), 'english-only.py passes on the release notes the pipeline wrote');
  fs.writeFileSync(path.join(root, 'docs', 'RELEASE_NOTES_1.49.md'),
    '# YTFocus 1.49 release notes (DRAFT)\n\n- Bộ lọc đã sửa xong.\n');
  r = sh('python3', [eng], root);
  ok(r.status !== 0 && /RELEASE_NOTES_1\.49\.md:3/.test(r.stdout), 'english-only.py names the line when Vietnamese reaches the notes');
  r = sh('python3', [pkg, '--apk', path.join(root, 'app', 'build.gradle.kts'), '--version', '1.49', '--version-code', '59',
    '--commit', 'deadbeef', '--notes', path.join(root, 'docs', 'RELEASE_NOTES_1.49.md'), '--out-dir', path.join(root, 'dist')], root);
  ok(r.status !== 0 && /not English-only/.test(r.stdout + r.stderr), 'package.py refuses to build a release from Vietnamese notes');

  r = sh('python3', [norm, '--selftest'], root);
  ok(r.status === 0 && /SELFTEST OK/.test(r.stdout), 'normalize-apk.py --selftest: two differently written containers give one sha256' + (r.status ? ': ' + (r.stdout + r.stderr).slice(-400) : ''));
} finally {
  fs.rmSync(root, { recursive: true, force: true });
}
console.log(bad ? 'FAIL ' + bad : 'ALL GREEN');

// The signer digest must be read by field, not by apksigner's prefix. The classic line is
// "Signer #1 certificate SHA-256 digest:" with no colon after "Signer #1", so a pattern that
// demands one reads a correctly signed APK as "apksigner reported no signer certificate" and
// stops the caller before it reads the badging. These are the three forms apksigner has printed.
{
  const sc = path.join(REPO, 'tools', 'release', 'signer-cert.sh');
  const DIG = 'ddaa4797c51f2385fd70320979ad6e33e682fa73e61dbb98012c121de1a86818';
  const run = (input) => cp.spawnSync('sh', [sc], { input, encoding: 'utf8' });
  const forms = [
    ['v3 block, build-tools 36', 'Verifies\nVerified using v3 scheme (APK Signature Scheme v3): true\nV3.0 Signer: certificate DN: CN=YTFocus, O=YTFocus\nV3.0 Signer: certificate SHA-256 digest: ' + DIG + '\n'],
    ['classic Signer #1, no colon after the signer', 'Verifies\nVerified using v2 scheme (APK Signature Scheme v2): true\nSigner #1 certificate DN: CN=YTFocus, O=YTFocus\nSigner #1 certificate SHA-256 digest: ' + DIG + '\nSigner #1 public key SHA-256 digest: ' + '0'.repeat(64) + '\n'],
    ['v3 signer with an SDK range', 'Verifies\nSigner (minSdkVersion=30, maxSdkVersion=2147483647) certificate SHA-256 digest: ' + DIG + '\n'],
  ];
  for (const [name, input] of forms) {
    const r = run(input);
    ok(r.status === 0 && r.stdout.trim() === DIG, 'signer-cert.sh reads the digest: ' + name);
  }
  const pub = run('Verifies\nSigner #1 public key SHA-256 digest: ' + '0'.repeat(64) + '\n');
  ok(pub.status !== 0 && pub.stdout.trim() === '', 'signer-cert.sh refuses output with no certificate line');
  const short = run('Signer #1 certificate SHA-256 digest: deadbeef\n');
  ok(short.status !== 0, 'signer-cert.sh refuses a digest that is not 64 hex characters');
}

process.exit(bad ? 1 : 0);
