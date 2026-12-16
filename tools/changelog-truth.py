#!/usr/bin/env python3
"""CHANGELOG truth check for the 1.39 line. Every SHA cited in CHANGELOG.md above the 1.38 heading must resolve, lie in BASE..HEAD (a lane-branch SHA that never reached the tip does not), and the 1.39 areas in tools/changelog-themes.json must each appear verbatim in the 1.39 section and cite product commits (a commit touching app/src/main, filters/ or injection.js, not a test-only one). Every bullet above the 1.38 heading must cite a SHA unless listed in NO_SHA_OK. Run: python3 tools/changelog-truth.py [--self-test]"""
import json, os, re, subprocess, sys
ROOT = os.path.normpath(os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
BASE = 'c236eee3'   # bump 1.38 vc48
NO_SHA_OK = ('Not in this build:', 'Release candidate:', 'Only items checked')
def git(*a):
    r = subprocess.run(['git', '-C', ROOT] + list(a), capture_output=True, text=True)
    return r.returncode, r.stdout
def check(cl, themes, rng=None, product=None):
    bad = []
    if rng is None:
        rng = set(git('rev-list', BASE + '..HEAD')[1].split())
    def resolve(s):
        rc, out = git('rev-parse', '-q', '--verify', s + '^{commit}')
        return out.strip() if rc == 0 else None
    def is_product(full):
        if product is not None: return full in product
        return bool(git('diff-tree', '--no-commit-id', '--name-only', '-r', full + '^!', '--', 'app/src/main', 'filters', 'app/src/main/assets')[1].strip())
    top = cl.split('\n## 1.38')[0]
    for s in sorted(set(re.findall(r'\b[0-9a-f]{7,12}\b', top))):
        if not re.search(r'[a-f]', s) or not re.search(r'\d', s): continue
        full = resolve(s)
        if not full: bad.append('cited SHA %s does not exist' % s)
        elif full not in rng: bad.append('cited SHA %s is not in %s..HEAD (a lane SHA that did not reach the tip?)' % (s, BASE))
    for ln in top.split('\n'):
        if ln.startswith('- ') and not re.search(r'\b[0-9a-f]{7,12}\b', ln) and not ln.startswith(NO_SHA_OK):
            bad.append('bullet cites no commit: ' + ln[:90])
    sec = cl.split('## 1.39')[1].split('\n## 1.38')[0] if '## 1.39' in cl else ''
    for text, shas in themes:
        line = '- %s (%s).' % (text, ', '.join(shas))
        if line not in sec: bad.append('1.39 section lacks the line for: ' + text[:60])
        for s in shas:
            full = resolve(s)
            if not full: bad.append('theme SHA %s does not exist (%s)' % (s, text[:40]))
            elif full not in rng: bad.append('theme SHA %s is not in %s..HEAD' % (s, BASE))
            elif not is_product(full): bad.append('theme SHA %s touches no product path (%s)' % (s, text[:40]))
    return bad
def load():
    th = json.load(open(os.path.join(ROOT, 'tools', 'changelog-themes.json')))
    return [(t, s.split()) for t, s in th]
def base_present():
    rc, out = git('rev-parse', '-q', '--verify', BASE + '^{commit}')
    return rc == 0 and bool(out.strip())

def snapshot_skip():
    """BASE is the 1.38 release commit. A squashed public snapshot does not carry it, so every SHA
    CHANGELOG.md cites is unresolvable here and the check can only be red. That is a run this gate
    cannot do, not a pass: say so and exit 3 (the runner counts 3 as SKIPPED, never as a pass).
    Only the unresolvable BASE is skipped: if BASE is here and a cited SHA is not, that is a real red."""
    print('SKIPPED: base %s is not in this history (a squashed snapshot: %d commit(s) reachable); '
          'the CHANGELOG SHA citations can only be checked where those commits exist'
          % (BASE, int(git('rev-list', '--count', 'HEAD')[1].strip() or 0)))
    return 3

def main():
    cl = open(os.path.join(ROOT, 'CHANGELOG.md'), encoding='utf-8').read()
    themes = load(); bad = check(cl, themes)
    if '--self-test' in sys.argv:
        if not base_present(): return snapshot_skip()
        rng = set(git('rev-list', BASE + '..HEAD')[1].split())
        t0 = themes[0]; full = git('rev-parse', t0[1][0])[1].strip()
        assert not check(cl, themes, rng), 'baseline must be clean'
        assert any('does not exist' in b for b in check(cl + '\n', themes + [('x', ['deadbeef0'])], rng)), 'missing sha not caught'
        assert any('not in' in b for b in check(cl.replace('## 1.38', '- a (%s)\n## 1.38' % git('rev-parse', '--short=8', BASE)[1].strip(), 1), themes, rng)), 'out-of-range sha not caught'
        assert any('cites no commit' in b for b in check(cl.replace('## 1.38', '- a bullet with no commit\n\n## 1.38', 1), themes, rng)), 'bare bullet not caught'
        assert any('lacks the line' in b for b in check(cl.replace(t0[0], 'changed', 1), themes, rng)), 'missing theme line not caught'
        assert any('touches no product path' in b for b in check(cl, themes, rng, product=set())), 'test-only sha not caught'
        print('changelog-truth self-test: ok')
        return 0
    if not base_present(): return snapshot_skip()
    for b in bad: print('FAIL ' + b)
    print('changelog-truth: %s' % ('FAILED (%d)' % len(bad) if bad else 'ok'))
    return 1 if bad else 0
sys.exit(main())
