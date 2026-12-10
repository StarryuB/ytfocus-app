#!/usr/bin/env python3
"""gradle-config-audit: every Robolectric SDK the tests ask for must already be in the local Maven repo, so a run needs no network.
Usage: python3 tools/check-robolectric-offline.py [M2_REPO]  (default $HOME/.m2/repository). Prints MISSING per SDK; exit 1 if any. Not in run-parity: it depends on the machine."""
import glob, os, re, sys
ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
repo = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.expanduser('~'), '.m2', 'repository')
LEVEL = {'34': '14', '35': '15', '33': '13', '32': '12', '31': '12', '30': '11'}  # api -> Android release in the android-all artifact name
sdks = set()
for p in glob.glob(os.path.join(ROOT, 'app', 'src', 'test', '**', '*.kt'), recursive=True):
    for m in re.finditer(r'@Config\([^)]*sdk\s*=\s*\[([^\]]*)\]', open(p, encoding='utf-8').read()):
        sdks.update(x.strip() for x in m.group(1).split(',') if x.strip())
sdks.add('35')  # tests without @Config: targetSdk 36 is above what Robolectric 4.14.1 supports, it falls back to 35
bad = 0
for s in sorted(sdks):
    rel = LEVEL.get(s)
    hits = glob.glob(os.path.join(repo, 'org', 'robolectric', 'android-all-instrumented', (rel or '?') + '-robolectric-*', '*.jar'))
    print('sdk %s: %s' % (s, hits[0] if hits else 'MISSING in ' + repo)); bad += 0 if hits else 1
sys.exit(1 if bad else 0)
