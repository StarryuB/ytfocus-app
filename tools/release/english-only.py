#!/usr/bin/env python3
"""Nothing Vietnamese goes out in a release.

The app is published publicly and its release-facing text is English. Code, tests and the app's
own Vietnamese UI strings keep their Vietnamese; this checks only what a release hands to the
public: the release notes that become the release body, and any file passed on the command line.

  python3 tools/release/english-only.py                 # the notes for the version in the tree
  python3 tools/release/english-only.py dist/release-notes-1.49.md
  python3 tools/release/english-only.py --public        # also README, CHANGELOG and docs/*.md
                                                        # (for the repo-wide sweep, not the release gate)

A backtick code span is a literal value, not prose: the release notes may quote the keyword a user
types, and a Vietnamese keyword in backticks is exactly the example a Vietnamese reader needs to
understand a rule about accents or emoji. Vietnamese OUTSIDE a code span is prose and still fails.
The rule is the same everywhere this runs, including --public.

Exit 1 if a line carries Vietnamese characters outside a code span, printing file:line so the line
can be fixed.
"""
import argparse
import glob
import os
import re
import sys

# Vietnamese letters: the Latin Extended Additional block (precomposed tone marks), the vowels that
# only Vietnamese uses (ă â đ ê ô ơ ư and their capitals) and combining marks. Plain accents that
# other languages share (é, ñ, ü) are not flagged.
# inline code spans: a value quoted verbatim, not prose (see the docstring)
CODE = re.compile(r"`[^`]*`")

VI = re.compile(
    "[\u1ea0-\u1ef9\u0102\u0103\u00c2\u00e2\u0110\u0111\u00ca\u00ea\u00d4\u00f4\u01a0\u01a1\u01af\u01b0\u0300-\u0323]"
)


def current_version(root):
    src = open(os.path.join(root, "app/build.gradle.kts"), encoding="utf-8").read()
    m = re.search(r'versionName\s*=\s*"([^"]+)"', src)
    return m.group(1) if m else None


def targets(root, public, extra):
    out = list(extra)
    if not extra:
        version = current_version(root)
        if version:
            notes = os.path.join(root, "docs", "RELEASE_NOTES_%s.md" % version)
            if os.path.exists(notes):
                out.append(notes)
    if public:
        for name in ("README.md", "CHANGELOG.md"):
            p = os.path.join(root, name)
            if os.path.exists(p):
                out.append(p)
        for p in sorted(glob.glob(os.path.join(root, "docs", "*.md"))):
            if p.endswith(".vi.md"):
                continue
            out.append(p)
    return out


def scan(paths):
    bad = 0
    for p in paths:
        with open(p, encoding="utf-8") as fh:
            for i, line in enumerate(fh, 1):
                m = VI.search(CODE.sub("", line))
                if m:
                    bad += 1
                    print("%s:%d: %s" % (os.path.relpath(p), i, line.strip()[:160]))
    return bad


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("files", nargs="*")
    ap.add_argument("--root", default=".")
    ap.add_argument("--public", action="store_true")
    a = ap.parse_args()
    root = os.path.abspath(a.root)
    paths = targets(root, a.public, [os.path.abspath(f) for f in a.files])
    if not paths:
        print("ENGLISH-ONLY FAILED: no file to check (is the version in app/build.gradle.kts right?)")
        return 1
    bad = scan(paths)
    if bad:
        print("ENGLISH-ONLY FAILED: %d line(s) with Vietnamese outside a code span, in %d file(s)" % (bad, len(paths)))
        return 1
    print("ENGLISH-ONLY OK: %d file(s), no Vietnamese characters" % len(paths))
    return 0


if __name__ == "__main__":
    sys.exit(main())
