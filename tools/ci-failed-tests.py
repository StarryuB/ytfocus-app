#!/usr/bin/env python3
"""Print every failed JUnit test in a test-results directory as a GitHub annotation.

Used by .github/workflows/ci.yml after a red shard, so the failing test can be read from
the run page (or the check-runs API) without opening the log. Reads the XML Gradle writes
under app/build/test-results/testDebugUnitTest.

  python3 tools/ci-failed-tests.py DIR
"""
import glob
import os
import sys
import xml.etree.ElementTree as ET


def main(argv):
    if len(argv) != 1:
        sys.stderr.write('usage: tools/ci-failed-tests.py DIR\n')
        return 2
    paths = sorted(glob.glob(os.path.join(argv[0], 'TEST-*.xml')))
    if not paths:
        print('::error::no test results under %s, so no failing test can be named' % argv[0])
        return 1
    named = 0
    for path in paths:
        try:
            root = ET.parse(path).getroot()
        except ET.ParseError as exc:
            print('::error::cannot read %s: %s' % (os.path.basename(path), exc))
            continue
        for tc in root.iter('testcase'):
            for bad in list(tc.findall('failure')) + list(tc.findall('error')):
                msg = (bad.get('message') or bad.text or '').strip().splitlines()
                print('::error::%s.%s: %s' % (tc.get('classname'), tc.get('name'), (msg[0] if msg else 'failed')[:300]))
                named += 1
    if not named:
        print('::error::the test task failed but no testcase carries a failure (compile error or a dead worker)')
        return 1
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
