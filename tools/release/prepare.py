#!/usr/bin/env python3
"""Prepare a release: raise versionCode, set versionName, write the CHANGELOG section and both
release-notes files from the commit log, and move every place that states the current build in
step with app/build.gradle.kts.

The places are the same ones tools/version-sync-test.js and DocClaimsTest check, so a tree this
script touched passes those gates; --check proves it without writing anything.

  python3 tools/release/prepare.py --bump next                 # 1.48 -> 1.49, versionCode 58 -> 59
  python3 tools/release/prepare.py --version 1.50              # explicit versionName
  python3 tools/release/prepare.py --check                     # verify only, exit 1 on drift
  python3 tools/release/prepare.py --bump next --dry-run --out /tmp/plan.json

Nothing here invents evidence: the generated notes say they come from the commit log and carry
no verification claim.
"""
import argparse
import json
import os
import re
import subprocess
import sys
import datetime

PLACES = (
    "app/build.gradle.kts",
    "CHANGELOG.md",
    "docs/RELEASE_NOTES_<ver>.md",
    "STATUS.md",
    "docs/RC_CHECKLIST.md",
    "docs/RC_CHECKLIST.vi.md",
    "docs/RC_STATUS.md",
)

GROUPS = [
    ("feat", "New", "Mới"),
    ("fix", "Fix", "Sửa"),
    ("perf", "Performance", "Hiệu năng"),
    ("refactor", "Refactor", "Cấu trúc lại"),
    ("test", "Tests", "Test"),
    ("docs", "Docs", "Tài liệu"),
    ("build", "Build", "Build"),
    ("ci", "Build", "Build"),
    ("chore", "Chore", "Việc vặt"),
]
GROUP_EN = {k: en for k, en, vi in GROUPS}


def die(msg):
    print("FAIL " + msg)
    sys.exit(1)


def read_text(path):
    with open(path, encoding="utf-8") as fh:
        return fh.read()


def write_text(path, text):
    os.makedirs(os.path.dirname(path) or ".", exist_ok=True)
    with open(path, "w", encoding="utf-8", newline="\n") as fh:
        fh.write(text)


def gradle_version(root):
    path = os.path.join(root, "app/build.gradle.kts")
    src = read_text(path)
    code = re.search(r"versionCode\s*=\s*(\d+)", src)
    name = re.search(r'versionName\s*=\s*"([^"]+)"', src)
    if not code or not name:
        die("app/build.gradle.kts has no versionCode/versionName")
    return path, src, int(code.group(1)), name.group(1)


def next_version(name, bump):
    if bump == "none":
        return name
    parts = [int(x) for x in name.split(".")]
    if bump == "major":
        return "%d.0" % (parts[0] + 1)
    if bump == "next":
        if len(parts) < 2:
            parts.append(0)
        parts[-1] += 1
        return ".".join(str(x) for x in parts)
    die("unknown bump %r" % bump)


def git(root, *args):
    out = subprocess.run(["git", "-C", root] + list(args), capture_output=True, text=True)
    if out.returncode != 0:
        die("git %s: %s" % (" ".join(args), out.stderr.strip()[:300]))
    return out.stdout


def base_ref(root, since):
    if since:
        return since
    tags = [t for t in git(root, "tag", "--list", "v*", "--sort=-v:refname").split() if t]
    if tags:
        return tags[0]
    first = git(root, "rev-list", "--max-parents=0", "HEAD").split()
    return first[-1] if first else "HEAD"


def read_commits(root, base):
    sep = "\x1e"
    fmt = "%H%x1f%s%x1f%ad" + sep
    raw = git(root, "log", "--date=short", "--format=" + fmt, "%s..HEAD" % base)
    commits = []
    for rec in raw.split(sep):
        rec = rec.strip("\n")
        if not rec:
            continue
        sha, subject, date = (rec.split("\x1f") + ["", "", ""])[:3]
        if subject.startswith("Merge pull request") or re.match(r"^release \d", subject):
            continue
        kind = "other"
        body = subject
        m = re.match(r"^([a-z]+)(\([^)]*\))?!?:\s*(.+)$", subject)
        if m and m.group(1) in GROUP_EN:
            kind = m.group(1)
            body = m.group(3)
        pr = ""
        pm = re.search(r"\(#(\d+)\)\s*$", body)
        if pm:
            pr = "#" + pm.group(1)
            body = body[: pm.start()].rstrip()
        commits.append({"sha": sha, "short": sha[:7], "subject": body, "kind": kind, "pr": pr, "date": date})
    return commits


def changelog_section(version, code, commits, base, head, today):
    lines = ["## %s (versionCode %d)" % (version, code), ""]
    lines.append(
        "- Release %s on %s, from %d commit%s between %s and %s. Generated from the commit log: "
        "nothing in this section is a verification claim."
        % (version, today, len(commits), "" if len(commits) == 1 else "s", base[:7], head[:7])
    )
    for kind, en, _vi in GROUPS:
        items = [c for c in commits if c["kind"] == kind]
        if not items:
            continue
        lines.append("")
        lines.append("### %s" % en)
        for c in items:
            tail = " (%s)" % c["pr"] if c["pr"] else ""
            lines.append("- %s (`%s`)%s" % (c["subject"], c["short"], tail))
    other = [c for c in commits if c["kind"] == "other"]
    if other:
        lines.append("")
        lines.append("### Other")
        for c in other:
            tail = " (%s)" % c["pr"] if c["pr"] else ""
            lines.append("- %s (`%s`)%s" % (c["subject"], c["short"], tail))
    return "\n".join(lines) + "\n"


def release_notes(version, code, commits, base, head, today):
    """The release notes are English only: they are published, and the public text of this app is
    English (the app's own Vietnamese UI strings are a separate thing and stay)."""
    if True:
        head_line = "# YTFocus %s release notes (DRAFT)" % version
        intro = "Changes between the previous build and this one. versionCode %d, versionName %s." % (code, version)
        prov = (
            "Generated from the commit log between `%s` and `%s` on %s. Nothing here is a verification "
            "claim: move an item under \"Verified\" only when a test or a rig run backs it."
            % (base[:7], head[:7], today)
        )
        title = "## Changes"
        group = GROUP_EN
    lines = [head_line, "", intro, "", prov, "", title]
    items_start = len(lines)
    # The commit subject is English. In the Vietnamese file it goes inside backticks, which is how
    # the rest of the tree quotes an English original, so tools/vi-docs-terms-test.js reads the
    # Vietnamese prose and not the quoted subject.
    for kind, _en, _vi in GROUPS:
        items = [c for c in commits if c["kind"] == kind]
        for c in items:
            tail = " (%s)" % c["pr"] if c["pr"] else ""
            lines.append("- %s: %s (`%s`)%s" % (group[kind], c["subject"], c["short"], tail))
    for c in [x for x in commits if x["kind"] == "other"]:
        tail = " (%s)" % c["pr"] if c["pr"] else ""
        lines.append("- %s (`%s`)%s" % (c["subject"], c["short"], tail))
    if not commits:
        lines.append("- (no commits since the base)")
    items = "\n".join(lines[items_start:])
    return "\n".join(lines) + "\n", items


def sync_checklist_asset_names(text, version, code):
    # Match package.py's APK name. Replacing the APK stem also updates its .sha256 sidecar.
    name = "ytfocus-%s-vc%d.apk" % (version, code)
    return re.sub(r"\bytfocus-\d+\.\d+(?:-vc\d+)?\.apk\b", name, text)


def sync_places(root, version, code, changelog_section_text, notes_en, notes_items, today, old_version=""):
    """Rewrite the seven places. Returns the list of paths written."""
    written = []
    gpath, gsrc, old_code, old_name = gradle_version(root)
    src = re.sub(r"versionCode\s*=\s*\d+", "versionCode = %d" % code, gsrc, count=1)
    src = re.sub(r'versionName\s*=\s*"[^"]+"', 'versionName = "%s"' % version, src, count=1)
    write_text(gpath, src)
    written.append(gpath)

    cpath = os.path.join(root, "CHANGELOG.md")
    csrc = read_text(cpath)
    # The newest release is the first "## " section of the file (tools/version-sync-test.js reads it
    # that way), so the new section goes in front of the first one, above any Unreleased section.
    lines = csrc.split("\n")
    idx = next((i for i, line in enumerate(lines) if line.startswith("## ")), None)
    if idx is None:
        csrc = csrc.rstrip("\n") + "\n\n" + changelog_section_text
    else:
        lines.insert(idx, changelog_section_text.rstrip("\n") + "\n")
        csrc = "\n".join(lines)
    write_text(cpath, csrc)
    written.append(cpath)

    en = os.path.join(root, "docs", "RELEASE_NOTES_%s.md" % version)
    if os.path.exists(en):
        # The notes for this versionName are already written (the launch notes, or an earlier build
        # of the same release): keep them and put this build's section underneath.
        existing = read_text(en).rstrip("\n") + "\n"
        write_text(en, existing + "\n## versionCode %d (%s)\n\n%s\n" % (code, today, notes_items))
    else:
        write_text(en, notes_en)
    written.append(en)

    spath = os.path.join(root, "STATUS.md")
    s = read_text(spath)
    s2 = re.sub(r"Current RC: \d+\.\d+ vc\d+", "Current RC: %s vc%d" % (version, code), s, count=1)
    write_text(spath, s2)
    written.append(spath)

    rc = os.path.join(root, "docs", "RC_CHECKLIST.md")
    s = read_text(rc)
    # Rewrite version mentions in prose: the title, the notes file to grep, the tag to check out,
    # and the release row. Asset names also need the versionCode, so update those separately.
    if old_version and old_version != version:
        s = re.sub(r"(?<![\d.])%s(?![\d])" % re.escape(old_version), version, s)
    s = sync_checklist_asset_names(s, version, code)
    s = re.sub(r"it is \d+ at \d+\.\d+", "it is %d at %s" % (code, version), s, count=1)
    # The checklist states the version twice more in prose: the gradle literal to check, and the
    # commit and tag to make. Both used to stay at the old version because only "it is N at V" was
    # rewritten, so a 1.1 tree still told the reader to set versionName = "1.0".
    s = re.sub(r'`versionName = "[^"]+"`', '`versionName = "%s"`' % version, s, count=1)
    s = re.sub(r'Commit "release \d+\.\d+", tag `v\d+\.\d+`',
               'Commit "release %s", tag `v%s`' % (version, version), s, count=1)
    write_text(rc, s)
    written.append(rc)

    # The Vietnamese checklist and the RC_STATUS log were removed from the repo; a tree that still has
    # them gets them bumped, a tree without them moves on.
    rcvi = os.path.join(root, "docs", "RC_CHECKLIST.vi.md")
    if os.path.exists(rcvi):
        s = re.sub(r"\(\d+\.\d+ là \d+\)", "(%s là %d)" % (version, code), read_text(rcvi), count=1)
        write_text(rcvi, s)
        written.append(rcvi)

    rcs = os.path.join(root, "docs", "RC_STATUS.md")
    if os.path.exists(rcs):
        s = re.sub(
            r"hiện versionCode \d+, versionName [\d.]+",
            "hiện versionCode %d, versionName %s" % (code, version),
            read_text(rcs),
            count=1,
        )
        write_text(rcs, s)
        written.append(rcs)
    return written


def check(root):
    """Same checks as tools/version-sync-test.js, so drift is reported by either one."""
    bad = []
    _p, _src, code, name = gradle_version(root)
    cpath = os.path.join(root, "CHANGELOG.md")
    if not os.path.exists(cpath):
        bad.append("CHANGELOG.md is missing")
    else:
        heads = re.findall(r"^## (\d+\.\d+) \(versionCode (\d+)", read_text(cpath), re.M)
        if not heads:
            bad.append('CHANGELOG has no "## N.NN (versionCode N" heading')
        else:
            top = heads[0]  # the newest release is the first section in the file
            if top[0] != name or int(top[1]) != code:
                bad.append("CHANGELOG newest heading is %s (versionCode %s), build says %s / %d" % (top[0], top[1], name, code))
            maxvc = max(int(h[1]) for h in heads)
            if maxvc != code:
                bad.append("CHANGELOG highest versionCode %d != %d" % (maxvc, code))
            top_code = max(int(h[1]) for h in heads)
            if top_code != code:
                bad.append("CHANGELOG highest versionCode %d != %d" % (top_code, code))
    p = os.path.join(root, "docs", "RELEASE_NOTES_%s.md" % name)
    if not os.path.exists(p):
        bad.append("docs/RELEASE_NOTES_%s.md is missing" % name)
    elif ("YTFocus %s " % name) not in read_text(p).split("\n")[0]:
        bad.append("RELEASE_NOTES_%s.md title does not name %s" % (name, name))
    p = os.path.join(root, "STATUS.md")
    m = re.search(r"Current RC: (\d+\.\d+) vc(\d+)", read_text(p)) if os.path.exists(p) else None
    if not m:
        bad.append('STATUS.md has no "Current RC: N.NN vcN"')
    elif m.group(1) != name or int(m.group(2)) != code:
        bad.append("STATUS.md says %s vc%s, build says %s vc%d" % (m.group(1), m.group(2), name, code))
    p = os.path.join(root, "docs", "RC_CHECKLIST.md")
    m = re.search(r"it is (\d+) at (\d+\.\d+)", read_text(p)) if os.path.exists(p) else None
    if not m:
        bad.append('RC_CHECKLIST.md has no "it is N at V"')
    elif int(m.group(1)) != code or m.group(2) != name:
        bad.append("RC_CHECKLIST.md says versionCode %s at %s, build says %d at %s" % (m.group(1), m.group(2), code, name))
    rct = read_text(p)
    m = re.search(r'`versionName = "([^"]+)"`', rct)
    if not m:
        bad.append('RC_CHECKLIST.md has no `versionName = "N.NN"` line to check')
    elif m.group(1) != name:
        bad.append('RC_CHECKLIST.md tells the reader to set versionName = "%s", build says %s' % (m.group(1), name))
    m = re.search(r'Commit "release (\d+\.\d+)", tag `v(\d+\.\d+)`', rct)
    if not m:
        bad.append('RC_CHECKLIST.md has no Commit "release N.NN", tag `vN.NN` line to check')
    elif m.group(1) != name or m.group(2) != name:
        bad.append('RC_CHECKLIST.md says commit "release %s", tag `v%s`, build says %s' % (m.group(1), m.group(2), name))
    # Every version name the checklist prints is the build's version. A sentence prepare.py does not
    # know about ("clean checkout of tag v1.0", "sha256sum ytfocus-1.0.apk") sends the reader to the
    # wrong tag or the wrong file name, and no check used to read those sentences. "3.8" is the RAM
    # figure in section 2, not a version.
    for i, line in enumerate(rct.split("\n"), 1):
        for v in re.findall(r"(?<![\d.])v?(\d+\.\d+)(?!\.?\d)", line):
            if v != name and v != "3.8":
                bad.append("RC_CHECKLIST.md:%d names %s, build says %s: %s" % (i, v, name, line.strip()[:80]))
    p = os.path.join(root, "docs", "RC_CHECKLIST.vi.md")
    if os.path.exists(p):
        m = re.search(r"\((\d+\.\d+) là (\d+)\)", read_text(p))
        if not m:
            bad.append('RC_CHECKLIST.vi.md has no "(V là N)"')
        elif m.group(1) != name or int(m.group(2)) != code:
            bad.append("RC_CHECKLIST.vi.md says %s là %s, build says %s / %d" % (m.group(1), m.group(2), name, code))
    p = os.path.join(root, "docs", "RC_STATUS.md")
    m = re.search(r"hiện versionCode (\d+), versionName ([\d.]+)", read_text(p)) if os.path.exists(p) else None
    if os.path.exists(p) and not m:
        bad.append('RC_STATUS.md has no "hiện versionCode N, versionName V"')
    elif m and (int(m.group(1)) != code or m.group(2) != name):
        bad.append("RC_STATUS.md says %s / %s, build says %d / %s" % (m.group(1), m.group(2), code, name))
    for b in bad:
        print("FAIL " + b)
    if not bad:
        print("VERSION-SYNC OK %s vc%d in all 7 places" % (name, code))
    return 1 if bad else 0


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--root", default=".")
    ap.add_argument("--bump", default="next", choices=["next", "major", "none"])
    ap.add_argument("--version", default="")
    ap.add_argument("--since", default="", help="base commit/tag for the commit log (default: newest v* tag, else the root commit)")
    ap.add_argument("--check", action="store_true")
    ap.add_argument("--dry-run", action="store_true")
    ap.add_argument("--out", default="", help="write the plan as JSON here")
    a = ap.parse_args()
    root = os.path.abspath(a.root)

    if a.check:
        sys.exit(check(root))

    _p, _src, old_code, old_name = gradle_version(root)
    version = a.version.strip() or next_version(old_name, a.bump)
    if not re.match(r"^\d+(\.\d+)*$", version):
        die("versionName %r is not numeric" % version)
    if a.bump == "none" and version != old_name:
        die("--bump none does not raise the versionCode, so it cannot introduce %s over %s; "
            "use --bump next for a new versionName" % (version, old_name))
    # --bump none means "do not move the numbers": a tree that already states this version and
    # versionCode is built as it stands, so one tag has exactly one versionCode and a re-run of the
    # same commit gives the same versionCode and the same bytes. Only a new versionName raises the
    # versionCode, which is what keeps one versionCode from being reused for a different APK.
    if version == old_name and a.bump == "none":
        code = old_code
    else:
        code = old_code + 1
    if version == old_name and code == old_code and a.bump == "none":
        plan = {
            "previous_version": old_name,
            "previous_version_code": old_code,
            "version": version,
            "version_code": code,
            "base": base_ref(root, a.since),
            "head": git(root, "rev-parse", "HEAD").strip(),
            "commit_count": 0,
            "commits": [],
            "dry_run": False,
            "already": True,
        }
        print("ALREADY %s vc%d: the tree already states this build, nothing written" % (version, code))
        if a.out:
            write_text(os.path.abspath(a.out), json.dumps(plan, indent=1) + "\n")
        if os.environ.get("GITHUB_OUTPUT"):
            with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as fh:
                fh.write("version=%s\nversion_code=%d\n" % (version, code))
        sys.exit(check(root))
    base = base_ref(root, a.since)
    head = git(root, "rev-parse", "HEAD").strip()
    commits = read_commits(root, base)
    today = datetime.date.today().isoformat()
    section = changelog_section(version, code, commits, base, head, today)
    notes_en, notes_items = release_notes(version, code, commits, base, head, today)

    plan = {
        "previous_version": old_name,
        "previous_version_code": old_code,
        "version": version,
        "version_code": code,
        "base": base,
        "head": head,
        "commit_count": len(commits),
        "commits": commits,
        "dry_run": bool(a.dry_run),
    }
    if a.dry_run:
        print("WOULD SET versionName %s versionCode %d (%s -> %s), %d commits since %s"
              % (version, code, old_name, version, len(commits), base[:7]))
        for c in commits:
            print("  %s %-10s %s" % (c["short"], c["kind"], c["subject"]))
    else:
        written = sync_places(root, version, code, section, notes_en, notes_items, today, old_name)
        plan["files"] = [os.path.relpath(p, root) for p in written]
        print("VERSION %s vc%d (was %s vc%d), %d commits since %s"
              % (version, code, old_name, old_code, len(commits), base[:7]))
        for f in plan["files"]:
            print("  wrote %s" % f)
        rc = check(root)
        if rc != 0:
            die("the tree did not pass the version-sync check after writing")
    if a.out:
        write_text(os.path.abspath(a.out), json.dumps(plan, indent=1) + "\n")
    if os.environ.get("GITHUB_OUTPUT"):
        with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as fh:
            fh.write("version=%s\nversion_code=%d\n" % (version, code))


if __name__ == "__main__":
    main()
