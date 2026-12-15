#!/usr/bin/env python3
"""Rebuild app/src/main/res/font/inter_variable.ttf from the full Inter variable font.

Why this exists: the app shipped the whole Inter variable font (876,576 bytes, 457,800 of them in
the APK) to draw about 170 characters. Inter 4.001 carries Greek, Cyrillic, arrows, box drawing and
a dozen stylistic sets the app never asks for. This script pins the optical-size axis at its default
and subsets the rest to what the app can render, which is 232,692 bytes on disk and 115,721 bytes in
the APK. Nothing is dropped that the UI uses; tools/font-coverage-test.js pins that.

What the subset keeps, and why:
  * opsz pinned at 14 - Theme.kt never sets the optical-size axis, so 14 is what every screen renders
    today; pinning it removes the per-axis deltas for a value nothing asks for.
  * wght 100-900 stays variable - Theme.kt instantiates 400/500/600/700 through FontVariation.weight.
  * layout features ccmp,locl,mark,mkmk,kern,liga,clig,calt,rlig,tnum,curs - the first six are what
    Vietnamese diacritics need (Inter composes base + mark), and tnum is required because
    Theme.kt sets fontFeatureSettings = "tnum". Features that are off by default in HarfBuzz
    (ss01-ss08, cv01-cv14, aalt, salt, dlig, frac, numr, dnom, sinf, subs, sups, ordn, zero, pnum,
    case) are dropped: the app never enables them.
  * the character set is read from the sources on every run (res/values*/**.xml and
    app/src/main/java/**/*.kt), plus the Latin, Latin Extended, Vietnamese, punctuation, currency and
    check-mark blocks, so a string added later pulls its characters in when the font is rebuilt.

Usage (repo root, needs fonttools):
  pip install fonttools
  python3 tools/release/subset-font.py --in /path/to/InterVariable.ttf
  python3 tools/release/subset-font.py --in InterVariable.ttf --out /tmp/try.ttf   # measure first

Source font: Inter 4.001 (name table: "Version 4.001;git-66647c0bb"), https://github.com/rsms/inter,
SIL Open Font License 1.1. Subsetting is a modification the OFL allows; Inter declares no Reserved
Font Name, so the family keeps its name. The licence notice stays in assets/licenses/third-party.txt.
"""
import argparse
import glob
import os
import subprocess
import sys
import tempfile
import zlib

BLOCKS = [
    (0x0020, 0x007E),  # Basic Latin
    (0x00A0, 0x024F),  # Latin-1, Latin Extended-A and -B (Vietnamese uses 0x01A0, 0x01AF)
    (0x0300, 0x036F),  # combining diacritics
    (0x1E00, 0x1EFF),  # Latin Extended Additional (Vietnamese precomposed)
    (0x2000, 0x206F),  # general punctuation: quotes, dashes, ellipsis, bullet, single guillemet
    (0x20A0, 0x20BF),  # currency, including the dong sign U+20AB
    (0x2190, 0x2193),  # arrows
    (0x2713, 0x2717),  # check and ballot X
]
FEATURES = 'ccmp,locl,mark,mkmk,kern,liga,clig,calt,rlig,tnum,curs'


def app_characters(root):
    chars = set()
    paths = (glob.glob(os.path.join(root, 'app/src/main/res/values*/**/*.xml'), recursive=True)
             + glob.glob(os.path.join(root, 'app/src/main/java/**/*.kt'), recursive=True))
    for p in paths:
        try:
            with open(p, encoding='utf-8') as fh:
                chars |= set(fh.read())
        except (OSError, UnicodeDecodeError):
            continue
    return chars


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--in', dest='src', required=True, help='full Inter variable TTF (Inter 4.001)')
    ap.add_argument('--out', default=os.path.join(os.path.dirname(os.path.abspath(__file__)),
                                                 '../../app/src/main/res/font/inter_variable.ttf'))
    ap.add_argument('--root', default=os.path.join(os.path.dirname(os.path.abspath(__file__)), '../..'))
    args = ap.parse_args()
    if not os.path.exists(args.src):
        sys.exit('missing source font: %s' % args.src)
    chars = app_characters(os.path.abspath(args.root))
    unicodes = ['%04X-%04X' % (a, b) for a, b in BLOCKS]
    unicodes.append(','.join('%04X' % ord(c) for c in sorted(chars) if ord(c) > 0x20))
    with tempfile.TemporaryDirectory() as tmp:
        pinned = os.path.join(tmp, 'opsz14.ttf')
        subprocess.run([sys.executable, '-m', 'fontTools.varLib.instancer', args.src,
                        'opsz=14', '-o', pinned], check=True, capture_output=True)
        subprocess.run([sys.executable, '-m', 'fontTools.subset', pinned,
                        '--output-file=' + args.out,
                        '--unicodes=' + ','.join(unicodes),
                        '--layout-features=' + FEATURES,
                        '--name-IDs=1,2,3,4,6', '--name-legacy'],
                       check=True, capture_output=True)
    before, after = os.path.getsize(args.src), os.path.getsize(args.out)
    zb = len(zlib.compress(open(args.src, 'rb').read(), 9))
    za = len(zlib.compress(open(args.out, 'rb').read(), 9))
    print('wrote %s' % args.out)
    print('  on disk   %7d -> %7d bytes' % (before, after))
    print('  in the APK %7d -> %7d bytes (deflate level 9)' % (zb, za))
    print('  characters from the sources: %d' % len([c for c in chars if ord(c) > 0x20]))
    print('  now run: node tools/font-coverage-test.js')


if __name__ == '__main__':
    main()
