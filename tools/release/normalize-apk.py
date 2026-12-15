#!/usr/bin/env python3
"""Rewrite an APK's zip container so two builds of the same source produce the same bytes.

The Android build puts host-side noise into the zip: per-entry modification times, the order the
packager happened to write entries in, extra fields, and the compressor level. None of it is part
of the app, and all of it changes between two builds on two runners. This script rewrites the
container with:

  * entries sorted by name,
  * every entry's timestamp set to 1980-01-01 00:00:00 (the zip epoch),
  * extra fields and comments dropped,
  * deflate at a fixed level (9) for entries that were deflated, stored entries left stored,
  * any previous signature files under META-INF/ removed, so the APK can be signed again,
  * the build's own VCS metadata dropped: it describes the checkout, not the app.

Alignment and signing come after this, in this order: zipalign -p -f 4, then apksigner sign.
Both are deterministic for an RSA key, so the signed APK is byte-identical between builds.

  python3 tools/release/normalize-apk.py --in app-release-unsigned.apk --out normalized.apk
  python3 tools/release/normalize-apk.py --compare build1.apk build2.apk   # which entries differ
  python3 tools/release/normalize-apk.py --selftest
"""
import argparse
import hashlib
import os
import shutil
import sys
import tempfile
import zipfile

EPOCH = (1980, 1, 1, 0, 0, 0)
SIG_SUFFIXES = (".SF", ".RSA", ".DSA", ".EC")
# AGP writes build metadata about the checkout into the APK. It describes where the build ran, not
# what the app is, and it changes with the path and the git state of the tree, so it is dropped:
# META-INF/version-control-info.textproto was the one entry that differed between a build in place
# and a build from a copy of the same tree at another path.
DROPPED = {
    "META-INF/version-control-info.textproto",
}
COMPRESS_LEVEL = 9


def is_signature(name):
    if not name.startswith("META-INF/"):
        return False
    base = name[len("META-INF/"):]
    if "/" in base:
        return False
    if base == "MANIFEST.MF":
        return True
    return base.upper().endswith(SIG_SUFFIXES)


def normalize(src, dst):
    entries = []
    with zipfile.ZipFile(src) as zin:
        for info in zin.infolist():
            if info.is_dir() or is_signature(info.filename) or info.filename in DROPPED:
                continue
            entries.append((info, zin.read(info.filename)))
    entries.sort(key=lambda e: e[0].filename)
    with zipfile.ZipFile(dst, "w", allowZip64=True) as zout:
        for info, data in entries:
            zi = zipfile.ZipInfo(filename=info.filename, date_time=EPOCH)
            zi.compress_type = info.compress_type
            zi.external_attr = info.external_attr
            zi.internal_attr = info.internal_attr
            zi.create_system = 0
            zi.flag_bits = 0
            zi.extra = b""
            zi.comment = b""
            level = COMPRESS_LEVEL if info.compress_type == zipfile.ZIP_DEFLATED else None
            zout.writestr(zi, data, compress_type=info.compress_type, compresslevel=level)
    return sha256(dst)


def entry_digests(path):
    out = {}
    with zipfile.ZipFile(path) as z:
        for info in z.infolist():
            if info.is_dir():
                continue
            out[info.filename] = hashlib.sha256(z.read(info.filename)).hexdigest()
    return out


def compare(a, b):
    """Which entries differ between two APKs, and by how much. A report, not a verdict."""
    ea, eb = entry_digests(a), entry_digests(b)
    only_a = sorted(set(ea) - set(eb))
    only_b = sorted(set(eb) - set(ea))
    changed = sorted(n for n in set(ea) & set(eb) if ea[n] != eb[n])
    print("COMPARE %s vs %s: %d entries, %d differ, %d only in the first, %d only in the second"
          % (os.path.basename(a), os.path.basename(b), len(set(ea) | set(eb)), len(changed), len(only_a), len(only_b)))
    for n in only_a:
        print("  only in %s: %s" % (os.path.basename(a), n))
    for n in only_b:
        print("  only in %s: %s" % (os.path.basename(b), n))
    for n in changed:
        with zipfile.ZipFile(a) as za, zipfile.ZipFile(b) as zb:
            sa = za.getinfo(n).file_size
            sb = zb.getinfo(n).file_size
        print("  differs: %s (%d vs %d bytes)" % (n, sa, sb))
    return 0


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def selftest():
    bad = 0

    def ok(cond, msg):
        nonlocal bad
        print(("ok   " if cond else "FAIL ") + msg)
        if not cond:
            bad += 1

    tmp = tempfile.mkdtemp(prefix="norm-")
    try:
        a = os.path.join(tmp, "a.apk")
        b = os.path.join(tmp, "b.apk")
        payload = {n: (n * 500).encode() for n in ("AndroidManifest.xml", "classes.dex", "resources.arsc", "res/x.xml")}
        # build a: order c,a,b with 2001 timestamps, best-speed deflate, extra field, a stale signature
        with zipfile.ZipFile(a, "w") as z:
            for n in ("resources.arsc", "AndroidManifest.xml", "classes.dex", "res/x.xml"):
                zi = zipfile.ZipInfo(n, date_time=(2001, 2, 3, 4, 5, 6))
                # the same entry kinds the Android packager stores vs deflates, written the other way round
                zi.compress_type = zipfile.ZIP_STORED if n == "resources.arsc" else zipfile.ZIP_DEFLATED
                zi.extra = b"\x0a\x04\x00\x00\x00\x00"
                z.writestr(zi, payload[n], compress_type=zi.compress_type, compresslevel=1 if zi.compress_type == zipfile.ZIP_DEFLATED else None)
            z.writestr("META-INF/CERT.SF", b"stale")
            z.writestr("META-INF/CERT.RSA", b"stale")
            z.writestr("META-INF/version-control-info.textproto", b"revision: \"abc\" path: \"/home/one/tree\"")
        # build b: order a,b,c with 2024 timestamps, max deflate, stored entry
        with zipfile.ZipFile(b, "w") as z:
            for n in ("AndroidManifest.xml", "classes.dex", "res/x.xml"):
                zi = zipfile.ZipInfo(n, date_time=(2024, 7, 8, 9, 10, 12))
                zi.compress_type = zipfile.ZIP_DEFLATED
                z.writestr(zi, payload[n], compress_type=zipfile.ZIP_DEFLATED, compresslevel=6)
            zi = zipfile.ZipInfo("resources.arsc", date_time=(1999, 1, 1, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_STORED
            z.writestr(zi, payload["resources.arsc"], compress_type=zipfile.ZIP_STORED)
        na = os.path.join(tmp, "na.apk")
        nb = os.path.join(tmp, "nb.apk")
        ha = normalize(a, na)
        hb = normalize(b, nb)
        ok(ha == hb, "two differently written containers normalize to the same sha256 (%s)" % ha[:16])
        with zipfile.ZipFile(na) as z:
            names = z.namelist()
            infos = z.infolist()
        ok(names == sorted(names), "entries are sorted by name: %s" % ",".join(names))
        ok(all(i.date_time == EPOCH for i in infos), "every entry timestamp is the zip epoch")
        ok(not any(is_signature(n) for n in names), "the stale signature under META-INF is gone")
        ok("META-INF/version-control-info.textproto" not in names,
           "the build's VCS metadata (the one entry that depended on the build path) is gone")
        ok([i.compress_type for i in infos if i.filename == "resources.arsc"] == [zipfile.ZIP_STORED],
           "a stored entry stays stored")
        ok(not any(i.extra for i in infos), "no extra fields survive")
        # determinism of the normalizer itself
        na2 = os.path.join(tmp, "na2.apk")
        ok(normalize(a, na2) == ha, "normalizing the same input twice gives the same sha256")
    finally:
        shutil.rmtree(tmp, ignore_errors=True)
    print("SELFTEST %s" % ("OK" if bad == 0 else "FAIL %d" % bad))
    return 1 if bad else 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--in", dest="src")
    ap.add_argument("--out", dest="dst")
    ap.add_argument("--selftest", action="store_true")
    ap.add_argument("--compare", nargs=2, metavar=("A", "B"))
    a = ap.parse_args()
    if a.selftest:
        sys.exit(selftest())
    if a.compare:
        sys.exit(compare(a.compare[0], a.compare[1]))
    if not a.src or not a.dst:
        ap.error("--in and --out are required")
    digest = normalize(a.src, a.dst)
    print("NORMALIZED %s sha256=%s" % (a.dst, digest))


if __name__ == "__main__":
    main()
