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
  w('docs/RC_CHECKLIST.md', '# RC checklist: what to run once, in order, before the APK 1.48 goes out\n\n'
    + '- [ ] DocClaimsTest wants it is 58 at 1.48 written here.\n'
    + '- [ ] No [bracket] is left in docs/RELEASE_NOTES_1.48.md.\n'
    + '- [ ] `app/build.gradle.kts`: `versionName = "1.48"`, `versionCode` above every APK ever shipped.\n'
    + '- [ ] Commit "release 1.48", tag `v1.48`, record the SHA.\n'
    + '- [ ] Clean checkout of tag `v1.48`. Export the keystore path without echoing it.\n'
    + '- [ ] `sha256sum ytfocus-1.48-vc58.apk > ytfocus-1.48-vc58.apk.sha256`, then put the hash in RELEASE_NOTES_1.48.md.\n'
    + '- [ ] aapt2 badging: versionName 1.48 and the new versionCode.\n');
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
  // --bump none must not move the numbers: a tree that already states the build is built as it
  // stands, so one tag has one versionCode and re-running the same commit cannot produce another.
  const gBefore = fs.readFileSync(path.join(root, 'app/build.gradle.kts'), 'utf8');
  const cBefore = fs.readFileSync(path.join(root, 'CHANGELOG.md'), 'utf8');
  let rNone = sh('python3', [prep, '--bump', 'none'], root);
  ok(rNone.status === 0 && /ALREADY 1\.48 vc58/.test(rNone.stdout), '--bump none on a tree that already states the build is a no-op' + (rNone.status ? ': ' + (rNone.stdout + rNone.stderr).slice(-300) : ''));
  ok(fs.readFileSync(path.join(root, 'app/build.gradle.kts'), 'utf8') === gBefore, '--bump none leaves app/build.gradle.kts alone');
  ok(fs.readFileSync(path.join(root, 'CHANGELOG.md'), 'utf8') === cBefore, '--bump none writes no second CHANGELOG section');
  rNone = sh('python3', [prep, '--version', '1.48', '--bump', 'none'], root);
  ok(rNone.status === 0 && /ALREADY 1\.48 vc58/.test(rNone.stdout), 'an explicit --version equal to the tree is a no-op too, not a new versionCode');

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
  ok(/`versionName = "1\.49"`/.test(rd('docs/RC_CHECKLIST.md')), 'the checklist prose versionName literal moved too');
  ok(/Commit "release 1\.49", tag `v1\.49`/.test(rd('docs/RC_CHECKLIST.md')), 'the checklist commit and tag line moved too');
  // The checklist also names the version in sentences prepare.py has no pattern for: the title, the
  // notes file, the tag to check out, the APK file name. A reader following a stale one packages the
  // wrong file name or builds the wrong tag, so no stale version may survive the bump.
  const rcStale = (rd('docs/RC_CHECKLIST.md').match(/^.*1\.48.*$/m) || [''])[0].trim();
  ok(!/1\.48/.test(rd('docs/RC_CHECKLIST.md')), 'no stale 1.48 is left anywhere in the checklist after the bump' + (rcStale ? ': ' + rcStale : ''));
  ok(/\(1\.49 là 59\)/.test(rd('docs/RC_CHECKLIST.vi.md')), 'RC_CHECKLIST.vi.md moved');
  ok(/hiện versionCode 59, versionName 1\.49/.test(rd('docs/RC_STATUS.md')), 'RC_STATUS.md moved');
  ok(/no verification claim|nothing in this section is a verification claim/i.test(cl), 'the generated section says it is not evidence');

  const dist = path.join(root, 'dist');
  const pack = sh('python3', [pkg, '--apk', path.join(root, 'app', 'build.gradle.kts'), '--version', '1.49',
    '--version-code', '59', '--commit', 'deadbeef', '--out-dir', dist], root);
  const assets = pack.status === 0 ? fs.readdirSync(dist).filter(name => /\.apk(?:\.sha256)?$/.test(name)).sort() : [];
  const docAssets = rd('docs/RC_CHECKLIST.md').match(/`sha256sum (\S+) > (\S+)`/);
  ok(assets.length === 2 && docAssets && docAssets[1] === assets[0] && docAssets[2] === assets[1],
    'the generated checklist names the same APK and .sha256 that package.py produces');

  r = sh('node', ['tools/version-sync-test.js'], root);
  ok(r.status === 0 && /ALL GREEN/.test(r.stdout), "the repo's own version gate passes on the tree prepare.py wrote" + (r.status ? ': ' + (r.stdout + r.stderr).slice(-400) : ''));

  r = sh('python3', [prep, '--check'], root);
  ok(r.status === 0 && /VERSION-SYNC OK 1\.49 vc59 in all 7 places/.test(r.stdout), 'prepare --check passes on a consistent tree');

  fs.writeFileSync(path.join(root, 'STATUS.md'), '# YTFocus status\n\n- Current RC: 1.49 vc58 on the premerge lanes.\n');
  r = sh('python3', [prep, '--check'], root);
  ok(r.status !== 0 && /STATUS\.md says 1\.49 vc58/.test(r.stdout), 'prepare --check fails and names the drift when a place disagrees');
  fs.writeFileSync(path.join(root, 'STATUS.md'), '# YTFocus status\n\n- Current RC: 1.49 vc59 on the premerge lanes.\n');

  const rcNow = rd('docs/RC_CHECKLIST.md');
  fs.writeFileSync(path.join(root, 'docs/RC_CHECKLIST.md'), rcNow.replace('`versionName = "1.49"`', '`versionName = "1.48"`'));
  r = sh('python3', [prep, '--check'], root);
  ok(r.status !== 0 && /tells the reader to set versionName = "1\.48"/.test(r.stdout), 'prepare --check fails when the checklist still tells the reader the old versionName');
  fs.writeFileSync(path.join(root, 'docs/RC_CHECKLIST.md'), rcNow);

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
  /* a backtick code span is a literal value, not prose: a quoted Vietnamese keyword is allowed there, and the same
     characters outside a code span still fail. Both halves are asserted so the exemption cannot widen by accident. */
  fs.writeFileSync(path.join(root, 'docs', 'RELEASE_NOTES_1.49.md'),
    '# YTFocus 1.49 release notes (DRAFT)\n\n- An accented keyword matches only its own accents: `mưa` no longer matches `mua`.\n');
  r = sh('python3', [eng], root);
  ok(r.status === 0 && /ENGLISH-ONLY OK/.test(r.stdout), 'english-only.py allows Vietnamese inside a code span');
  fs.writeFileSync(path.join(root, 'docs', 'RELEASE_NOTES_1.49.md'),
    '# YTFocus 1.49 release notes (DRAFT)\n\n- An accented keyword matches only its own accents: mưa no longer matches mua.\n');
  r = sh('python3', [eng], root);
  ok(r.status !== 0 && /RELEASE_NOTES_1\.49\.md:3/.test(r.stdout), 'english-only.py still fails the same words outside a code span');
  r = sh('python3', [pkg, '--apk', path.join(root, 'app', 'build.gradle.kts'), '--version', '1.49', '--version-code', '59',
    '--commit', 'deadbeef', '--notes', path.join(root, 'docs', 'RELEASE_NOTES_1.49.md'), '--out-dir', path.join(root, 'dist')], root);
  ok(r.status !== 0 && /not English-only/.test(r.stdout + r.stderr), 'package.py refuses to build a release from Vietnamese notes');

  r = sh('python3', [norm, '--selftest'], root);
  ok(r.status === 0 && /SELFTEST OK/.test(r.stdout), 'normalize-apk.py --selftest: two differently written containers give one sha256' + (r.status ? ': ' + (r.stdout + r.stderr).slice(-400) : ''));
} finally {
  fs.rmSync(root, { recursive: true, force: true });
}
console.log(bad ? 'FAIL ' + bad : 'ALL GREEN');


// One versionName, one versionCode: a tag that already carries ytfocus-<name>-vc<other>.apk must
// stop a build of the same name with another code. The published side is driven by a fake gh.
{
  const vi = path.join(REPO, 'tools', 'release', 'version-identity.sh');
  const dir = (script) => {
    const d = fs.mkdtempSync(path.join(os.tmpdir(), 'vid-'));
    const p = path.join(d, 'gh');
    fs.writeFileSync(p, script);
    fs.chmodSync(p, 0o755);
    return d;
  };
  const run = (d, name, code, token) => cp.spawnSync('sh', [vi, name, code, 'o/r'], {
    encoding: 'utf8',
    env: Object.assign({}, process.env, { PATH: d + ':' + process.env.PATH, GITHUB_TOKEN: token === undefined ? 'x' : token, GH_TOKEN: '' }),
  });
  const withAssets = dir('#!/bin/sh\ncase "$*" in *"--jq"*) printf "ytfocus-1.1-vc79.apk\\nytfocus-1.1-vc79.apk.sha256\\n" ;; *) printf "{}\\n" ;; esac\n');
  const noRelease = dir('#!/bin/sh\nexit 1\n');
  const halfRead = dir('#!/bin/sh\ncase "$*" in *"--jq"*) exit 1 ;; *) printf "{}\\n" ;; esac\n');
  let v = run(withAssets, '1.1', '79');
  ok(v.status === 0 && /no other versionCode/.test(v.stdout), 'version-identity: the published versionCode is the one being built');
  v = run(withAssets, '1.1', '80');
  ok(v.status === 1 && /already carries ytfocus-1\.1-vc79\.apk/.test(v.stdout), 'version-identity: another versionCode under the same versionName is refused');
  v = run(noRelease, '1.2', '80');
  ok(v.status === 0 && /has no release yet/.test(v.stdout), 'version-identity: a version that was never released passes');
  ok(/vc80/.test(v.stdout), 'version-identity: the no-release line states the versionCode it is building, so the log proves the name and the code');
  v = run(halfRead, '1.1', '80');
  ok(v.status === 2, 'version-identity: a release it cannot read is exit 2, never a pass');
  v = run(withAssets, '1.1', '79', '');
  ok(v.status === 2 && /no gh token/.test(v.stdout), 'version-identity: no token is exit 2, never a pass');
}

// --bump none must not be able to introduce a new versionName (that is a bump under another name),
// and the two checklist lines must be mandatory: a tree that drops them is red, not unchecked.
{
  const r2 = fixture();
  let q = sh('python3', [prep, '--bump', 'none', '--version', '1.49'], r2);
  ok(q.status !== 0 && /--bump none does not raise the versionCode/.test(q.stdout + q.stderr), '--bump none refuses to introduce a new versionName');
  const rcPath = path.join(r2, 'docs', 'RC_CHECKLIST.md');
  const rcText = fs.readFileSync(rcPath, 'utf8');
  fs.writeFileSync(rcPath, rcText.split('\n').filter((l) => !l.includes('versionName = "1.48"') && !l.includes('release 1.48')).join('\n'));
  q = sh('python3', [prep, '--check'], r2);
  ok(q.status !== 0 && /has no `versionName = "N\.NN"` line to check/.test(q.stdout), 'prepare --check is red when the checklist drops the versionName line');
  ok(q.status !== 0 && /has no Commit "release N\.NN"/.test(q.stdout), 'prepare --check is red when the checklist drops the release and tag line');

  // A version name in a sentence prepare.py has no pattern for is drift: it sends the reader to the
  // wrong tag or the wrong file name. --check reads every version name in the checklist.
  const r3 = fixture();
  const p3 = path.join(r3, 'docs', 'RC_CHECKLIST.md');
  const clean = fs.readFileSync(p3, 'utf8');
  fs.writeFileSync(p3, clean.replace('Clean checkout of tag `v1.48`', 'Clean checkout of tag `v1.47`'));
  q = sh('python3', [prep, '--check'], r3);
  ok(q.status !== 0 && /RC_CHECKLIST\.md:\d+ names 1\.47, build says 1\.48/.test(q.stdout), 'prepare --check is red when the checklist names another version in prose');
  fs.writeFileSync(p3, clean);
  q = sh('python3', [prep, '--check'], r3);
  ok(q.status === 0, 'the same checklist without the stale name is green' + (q.status ? ': ' + q.stdout.slice(-200) : ''));
  fs.rmSync(r3, { recursive: true, force: true });
}

process.exit(bad ? 1 : 0);
