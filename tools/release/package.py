#!/usr/bin/env python3
"""Assemble the release bundle: the APK under its release name, its .sha256, the release-notes body
with the build facts appended, and release-manifest.json with everything a later check needs
(commit, sha256, certificate fingerprint, gate results).

  python3 tools/release/package.py --apk out/app.apk --version 1.49 --version-code 59 \
      --commit $(git rev-parse HEAD) --cert-fp <sha256 fingerprint> \
      --gates release-gates.json --notes docs/RELEASE_NOTES_1.49.md \
      --out-dir dist --signing ephemeral
"""
import argparse
import datetime
import hashlib
import json
import os
import platform
import shutil
import subprocess
import sys


def sha256(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--apk", required=True)
    ap.add_argument("--version", required=True)
    ap.add_argument("--version-code", required=True, type=int)
    ap.add_argument("--commit", required=True)
    ap.add_argument("--cert-fp", default="")
    ap.add_argument("--gates", default="")
    ap.add_argument("--notes", default="")
    ap.add_argument("--out-dir", default="dist")
    ap.add_argument("--signing", default="ephemeral", choices=["ephemeral", "secret"])
    ap.add_argument("--run-url", default="")
    a = ap.parse_args()

    os.makedirs(a.out_dir, exist_ok=True)
    name = "ytfocus-%s-vc%d.apk" % (a.version, a.version_code)
    apk_out = os.path.join(a.out_dir, name)
    shutil.copyfile(a.apk, apk_out)
    digest = sha256(apk_out)
    size = os.path.getsize(apk_out)
    sha_path = apk_out + ".sha256"
    with open(sha_path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("%s  %s\n" % (digest, name))

    gates = {"gates": [], "failed": 0, "skipped": 0}
    if a.gates and os.path.exists(a.gates):
        with open(a.gates, encoding="utf-8") as fh:
            gates = json.load(fh)

    notes = ""
    if a.notes and os.path.exists(a.notes):
        with open(a.notes, encoding="utf-8") as fh:
            notes = fh.read().rstrip() + "\n"
        # the release body is public text: English only, same rule as the gate
        check = subprocess.run(
            [sys.executable, os.path.join(os.path.dirname(os.path.abspath(__file__)), "english-only.py"), a.notes],
            capture_output=True, text=True,
        )
        if check.returncode != 0:
            sys.exit("package: the release notes are not English-only\n" + check.stdout)

    now = datetime.datetime.now(datetime.timezone.utc).replace(microsecond=0).isoformat()
    build_lines = [
        "",
        "## Build",
        "",
        "| field | value |",
        "|---|---|",
        "| versionName | %s |" % a.version,
        "| versionCode | %d |" % a.version_code,
        "| commit | `%s` |" % a.commit,
        "| APK | `%s` (%d bytes) |" % (name, size),
        "| sha256 | `%s` |" % digest,
        "| signing | %s |" % (
            "throwaway RSA key generated inside this run" if a.signing == "ephemeral" else "the release keystore"
        ),
        "| certificate SHA-256 | `%s` |" % (a.cert_fp or "not read"),
        "| built | %s |" % now,
        "| runner | %s |" % platform.platform(),
    ]
    if a.run_url:
        build_lines.append("| run | %s |" % a.run_url)
    if a.signing == "ephemeral":
        build_lines += [
            "",
            "**This build is signed with a throwaway key.** It does not update an install of any earlier",
            "APK and must not be given to anyone to install. It exists to prove the pipeline builds and",
            "signs the same bytes twice.",
        ]
    if gates.get("gates"):
        build_lines += ["", "## Gates", "", "| gate | result | seconds | detail |", "|---|---|---|---|"]
        for g in gates["gates"]:
            build_lines.append(
                "| %s | %s | %s | %s |"
                % (g.get("gate", ""), g.get("status", ""), g.get("seconds", ""),
                   str(g.get("detail", "")).replace("|", "/")[:200])
            )
    body = notes + "\n".join(build_lines) + "\n"
    body_path = os.path.join(a.out_dir, "release-notes-%s.md" % a.version)
    with open(body_path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(body)

    manifest = {
        "version": a.version,
        "version_code": a.version_code,
        "commit": a.commit,
        "apk": name,
        "apk_bytes": size,
        "sha256": digest,
        "signing": a.signing,
        "installable_over_existing": a.signing == "secret",
        "cert_sha256": a.cert_fp,
        "built_at": now,
        "runner": platform.platform(),
        "run_url": a.run_url,
        "gates": gates,
    }
    man_path = os.path.join(a.out_dir, "release-manifest.json")
    with open(man_path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(json.dumps(manifest, indent=1) + "\n")

    print("APK %s" % apk_out)
    print("APK-SHA256 %s" % digest)
    print("APK-BYTES %d" % size)
    print("MANIFEST %s" % man_path)
    print("NOTES %s" % body_path)
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as fh:
            fh.write("apk=%s\nsha256=%s\nnotes=%s\nmanifest=%s\n" % (apk_out, digest, body_path, man_path))


if __name__ == "__main__":
    main()
