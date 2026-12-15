# Release pipeline

One dispatch of `.github/workflows/release.yml` does what RELEASING.md used to spell out by hand:
raise the version, write the changelog and both release notes from the commit log, prove the build
is repeatable, run every gate, sign, and package the APK with its sha256 and build facts.

```
Actions > Release > Run workflow
  bump      next | major | none      (ignored when version is set)
  version   1.50                     explicit versionName, or empty to take it from bump
  scope     repro-only | full        repro-only stops after the two-build proof
  signing   ephemeral | secret       ephemeral makes a throwaway key inside the run
  publish   true | false             create the GitHub release from the artifacts
```

Before this file is on `main`, `workflow_dispatch` is not available yet. Push a branch named
`lane/release-probe*` and both jobs run on it instead - the two-build proof and the full gate set,
with nothing published and a throwaway key. That is how the pipeline is exercised on its own pull
request, and how the gates get measured against a bumped tree before anyone merges.

Free-plan notes: `ubuntu-latest` only, Gradle and the SDK come from the runner cache, and the
two-build proof is one job so a dry run costs a single run. A public repo spends no minutes here.

## What each part does

| file | job |
|---|---|
| `prepare.py` | raises `versionCode`, sets `versionName`, writes the `CHANGELOG.md` section and `docs/RELEASE_NOTES_<ver>.md` from the commit log, and moves `STATUS.md`, `RC_CHECKLIST(.vi).md` and `RC_STATUS.md`. `--check` verifies the seven places without writing. |
| `gates.sh` | runs the gates in order and writes `release-gates.json`: version sync (Python and the repo's own `version-sync-test.js`), the published text is English, the bundled filter list, the node checks, the JVM suite, and the APK gates (signature, version, sha256, certificate continuity). A gate that did not run is a failure unless `--allow-skip`. |
| `english-only.py` | the published text is English: no Vietnamese characters in the release notes or in any file it is given. The app's own Vietnamese UI strings and the code are not in scope. |
| `normalize-apk.py` | rewrites the APK zip container so two builds agree: entries sorted, timestamps pinned to the zip epoch, extra fields and stale signatures dropped, fixed deflate level. `--selftest` proves it on two differently written containers. |
| `package.py` | copies the APK to its release name, writes the `.sha256`, appends the build facts and the gate table to the release notes, and writes `release-manifest.json`. |
| `release-tools-test.js` | the test for the three scripts above; `tools/run-node-checks.sh` picks it up. |

## Why the build is repeatable, and where that stops

The Android packager is not byte-reproducible on its own: entry order, timestamps and the
compressor's choices come from the machine. The workflow therefore builds three times - twice at
the same path and once from a copy of the tree at another path, all with `--rerun-tasks
--no-build-cache` - normalizes every container, aligns it with `zipalign -p`, and signs it with
`apksigner`. All six numbers go into the run summary, and when two builds differ the entry-level
diff is printed (`normalize-apk.py --compare`), so a failure says which entry is not reproducible
instead of only that something is.

The gate is the same-path pair: **the normalized, aligned, signed APK of one commit is
byte-identical between two builds at the same path.** The other-path build is reported separately,
because a difference there means something in the output depends on the build directory - worth
knowing before a sha256 is treated as a fingerprint of the source. It does not claim the raw packager output is
identical, and it does not claim two different runner images or a different build-tools version
produce the same bytes: the deflate implementation and the signing tool are part of the input.
Pin `BUILD_TOOLS` and the JDK in the workflow before treating a sha256 as permanent.

Signing must use an RSA key. An ECDSA key signs with a random nonce, so the signature, and with it
the sha256, changes on every build no matter how deterministic the container is.

## Secrets, when signing with the real keystore

`signing=secret` reads two repo secrets and nothing else. The keystore never enters the tree.

| secret | value |
|---|---|
| `RELEASE_KEYSTORE_B64` | the keystore file, `base64 -w0 keystore.jks` |
| `RELEASE_KS_PASS` | its store password (the key password is the same one) |

Set them once, from a machine that has the keystore:

```
base64 -w0 keystore.jks | gh secret set RELEASE_KEYSTORE_B64 --repo StarryuB/ytfocus-app
gh secret set RELEASE_KS_PASS --repo StarryuB/ytfocus-app
```

An APK signed with `signing=ephemeral` carries a throwaway certificate. It cannot update an install
of any earlier APK, so the release it creates is marked pre-release and its notes say so. Only a
`signing=secret` build is an APK to hand out.

## Published text is English

The app is public, so the text a release publishes is English: `prepare.py` writes only
`docs/RELEASE_NOTES_<ver>.md`, `gates.sh` runs `english-only.py` over it, and `package.py` refuses
to build a release from notes that carry Vietnamese. `english-only.py --public` sweeps README,
CHANGELOG and `docs/*.md` as well, for the repo-wide pass; it is not part of the release gate
because those files are not written by this pipeline.

## Running it by hand

```
python3 tools/release/prepare.py --bump next --dry-run          # what the bump would do
python3 tools/release/prepare.py --bump next                    # do it in this tree
python3 tools/release/prepare.py --check                        # is the tree consistent
sh tools/release/gates.sh --out /tmp/gates.json                 # every gate, this machine
SKIP_JVM=1 sh tools/release/gates.sh --allow-skip               # no Gradle here
python3 tools/release/normalize-apk.py --in app.apk --out n.apk # one container
python3 tools/release/english-only.py                           # published text is English
python3 tools/release/english-only.py --public                  # the repo-wide sweep
```
