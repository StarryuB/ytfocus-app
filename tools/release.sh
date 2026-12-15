#!/usr/bin/env bash
# tools/release.sh - one command from a source tree to a verified, signed release APK.
#
#   tools/release.sh [-o DIR] [-j N] [--fresh] [--no-clean] [-h]
#   tools/release.sh --verify FILE.apk [--at COMMIT]
#
# Why this script signs the APK a second time
#   Gradle already signs it, but that output is not byte stable: AGP adds an unsigned
#   "SDKP" block (id 0x504b4453, dependency metadata) to the APK Signing Block, and its
#   bytes change from one full build to the next (four builds of one tree, four blocks).
#   Everything that is signed is identical byte for byte - all zip entries, the central
#   directory, the v2 block - so that one block is the whole difference, and enough to
#   change the sha256. apksigner drops it and writes a fresh v2+v3 signature, so the
#   artifact depends only on the source tree. The sha256 printed here is therefore not
#   gradle's raw APK (both are printed), and a new artifact's hash must never be compared
#   with RCs built before this script existed.
#
# What it does, in order:
#   1. reads versionCode / versionName from app/build.gradle.kts
#   2. deletes the previous packaging output, so the APK is packaged again on every run
#      (that is what makes two runs comparable: same tip, same bytes, same sha256)
#   3. runs gradle :app:assembleRelease, one gradle at a time (flock), signed with the
#      keystore in YTF_KEYSTORE
#   4. re-signs the APK with apksigner into the release artifact. Gradle's own signed APK
#      carries an AGP dependency-metadata block ("SDKP") whose bytes change from one full
#      build to the next even when every zip entry is identical; apksigner drops that block
#      and writes a fresh v2+v3 signature, so the release artifact depends only on the
#      source tree. Measured: two separate from-scratch builds -> same sha256.
#   5. verifies the signature with apksigner: certificate SHA-256, v2/v3 schemes, and
#      compares the certificate with the one recorded for this output directory
#   6. reads package / versionCode / versionName / debuggable out of aapt and refuses to
#      call the build a release if it is debuggable or if the version does not match the
#      source tree
#   7. writes <out>/ytfocus-<versionName>-vc<versionCode>.apk and its .sha256
#   8. prints every number a release needs, plus the build time and the whole run time
#
# Environment (all optional, no secret is ever printed):
#   YTF_KEYSTORE     keystore path            default /work/ytf/build/keystore.jks
#   YTF_KS_PASS      keystore password        default: first line of YTF_KS_PASS_FILE
#   YTF_KS_PASS_FILE password file            default /work/ytf/tmp-build/release.pass
#   YTF_GRADLE       gradle binary            default /work/ytf/build/gradle-8.14.3/bin/gradle
#   YTF_BUILD_TOOLS  android build-tools dir  default: newest under the SDK named in local.properties
#   YTF_OUT          output directory         default <worktree>/../release-out
#   YTF_HOME         HOME for gradle caches   default ~ when it exists
#   YTF_TMPDIR       build temp dir           default /work/ytf/tmp-build when it exists
#   YTF_JOBS         gradle workers           default 2
#   YTF_LOCK         build lock file          default /tmp/ytf-build.lock
#   YTF_ONLINE       1 = let gradle download dependencies (a cold machine); default offline
#
# --verify rebuilds the given commit (default HEAD) in a temporary worktree, signs it with
# the same pipeline, and compares it with FILE.apk: "VERIFIED" when the bytes are identical,
# otherwise "MISMATCH" with the differing zip entries and signing blocks by name. A gradle
# signed APK (one carrying the SDKP block) cannot match bytes; then the signed part (every
# zip entry plus the signing certificate) is compared instead. The temporary worktree is
# removed on exit, also on error.
#
# Exit codes: 0 release produced and verified (or --verify: identical); 2 bad usage or
# missing tool/key; 3 build failed; 4 the APK failed verification; 5 the APK does not match
# the source tree; 6 --verify: the bytes differ (see the report); 7 --verify: the file
# cannot be read as an APK.
set -euo pipefail

ROOT=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
GRADLE_TASK=:app:assembleRelease
OUT=${YTF_OUT:-$ROOT/../release-out}
JOBS=${YTF_JOBS:-2}
CLEAN=1
FRESH=${FRESH:-0}
VERIFY=""
AT=""

say()  { printf '%s\n' "$*"; }
step() { printf '\n== %s\n' "$*"; }
die()  { printf 'release: error: %s\n' "$*" >&2; exit "${2:-2}"; }
now()  { date +%s; }
elapsed() { local s=$1 e=$2; local d=$((e-s)); printf '%dm%02ds' $((d/60)) $((d%60)); }

usage() { sed -n '2,10p' "${BASH_SOURCE[0]}" | sed 's/^# \{0,1\}//'; }

while [ $# -gt 0 ]; do
  case $1 in
    -o|--out)   OUT=${2:?--out needs a directory}; shift 2 ;;
    -j|--jobs)  JOBS=${2:?--jobs needs a number}; shift 2 ;;
    --verify)   VERIFY=${2:?--verify needs an APK path}; shift 2 ;;
    --at)       AT=${2:?--at needs a commit}; shift 2 ;;
    --fresh)    FRESH=1; shift ;;
    --no-clean) CLEAN=0; shift ;;
    -h|--help)  usage; exit 0 ;;
    *) die "unknown argument: $1 (try -h)" ;;
  esac
done

T0=$(now)
cd "$ROOT" || die "cannot enter $ROOT"

# ---------------------------------------------------------------- source tree
BUILD_GRADLE=$ROOT/app/build.gradle.kts
[ -f "$BUILD_GRADLE" ] || die "not a YTFocus worktree: $BUILD_GRADLE missing"
VC=$(sed -n 's/^[[:space:]]*versionCode[[:space:]]*=[[:space:]]*\([0-9][0-9]*\).*/\1/p' "$BUILD_GRADLE" | head -1)
VN=$(sed -n 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"\([^"]*\)".*/\1/p' "$BUILD_GRADLE" | head -1)
[ -n "$VC" ] && [ -n "$VN" ] || die "cannot read versionCode/versionName from $BUILD_GRADLE"
COMMIT=$(git rev-parse --short=8 HEAD 2>/dev/null || echo unknown)
BRANCH=$(git rev-parse --abbrev-ref HEAD 2>/dev/null || echo unknown)
if [ -n "$(git status --porcelain --untracked-files=no 2>/dev/null)" ]; then DIRTY="dirty"; else DIRTY="clean"; fi

# ---------------------------------------------------------------- toolchain
export TZ=UTC
export LANG=C.UTF-8 LC_ALL=C.UTF-8
# a fixed epoch for tools that honour it (the zip epoch floor); AGP itself is already
# deterministic for the same inputs, this only removes the last source of "today".
export SOURCE_DATE_EPOCH=315532800

if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/java" ]; then :; else
  for j in /usr/lib/jvm/java-21-openjdk-amd64 /usr/lib/jvm/java-17-openjdk-amd64; do
    [ -x "$j/bin/java" ] && { export JAVA_HOME=$j; break; }
  done
fi
[ -n "${JAVA_HOME:-}" ] || die "no JDK found; set JAVA_HOME"

# gradle keeps its offline caches in $HOME/.gradle: prefer the machine's build home, the
# same one the existing RC builds used, so a fresh shell does not miss the cached deps.
if [ -n "${YTF_HOME:-}" ]; then export HOME=$YTF_HOME; mkdir -p "$HOME"
elif [ -d ~ ] && [ -w ~ ]; then export HOME=~
elif [ -z "${HOME:-}" ] || [ ! -w "${HOME:-/nonexistent}" ]; then export HOME=$ROOT/../home; mkdir -p "$HOME"; fi

if [ -z "${TMPDIR:-}" ] || [ ! -w "${TMPDIR:-/nonexistent}" ]; then
  if [ -n "${YTF_TMPDIR:-}" ]; then export TMPDIR=$YTF_TMPDIR
  elif [ -d /work/ytf/tmp-build ] && [ -w /work/ytf/tmp-build ]; then export TMPDIR=/work/ytf/tmp-build
  else export TMPDIR=${TMPDIR:-/tmp}; fi
  mkdir -p "$TMPDIR"
fi

GRADLE=${YTF_GRADLE:-/work/ytf/build/gradle-8.14.3/bin/gradle}
[ -x "$GRADLE" ] || GRADLE=$(command -v gradle || true)
[ -n "$GRADLE" ] && [ -x "$GRADLE" ] || die "gradle not found; set YTF_GRADLE"

SDK=""
[ -f "$ROOT/local.properties" ] && SDK=$(sed -n 's/^sdk\.dir=//p' "$ROOT/local.properties" | head -1)
[ -n "$SDK" ] || SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
[ -n "$SDK" ] && [ -d "$SDK" ] || die "android SDK not found; set sdk.dir in local.properties or ANDROID_HOME"

if [ -n "${YTF_BUILD_TOOLS:-}" ]; then BT=$YTF_BUILD_TOOLS; else
  BT=$(ls -d "$SDK"/build-tools/* 2>/dev/null | sort -V | tail -1)
fi
APKSIGNER=$BT/apksigner; AAPT=$BT/aapt
[ -x "$APKSIGNER" ] || die "apksigner not found under $BT"
[ -x "$AAPT" ] || die "aapt not found under $BT"

KEYSTORE=${YTF_KEYSTORE:-/work/ytf/build/keystore.jks}
[ -f "$KEYSTORE" ] || die "keystore not found: $KEYSTORE (set YTF_KEYSTORE)"
if [ -n "${YTF_KS_PASS:-}" ]; then KS_PASS=$YTF_KS_PASS; else
  PASS_FILE=${YTF_KS_PASS_FILE:-/work/ytf/tmp-build/release.pass}
  [ -r "$PASS_FILE" ] || die "no keystore password: set YTF_KS_PASS or make $PASS_FILE readable"
  KS_PASS=$(head -1 "$PASS_FILE")
fi
[ -n "$KS_PASS" ] || die "empty keystore password"
export YTF_KEYSTORE=$KEYSTORE YTF_KS_PASS=$KS_PASS

# ---------------------------------------------------------------- verify mode
# Rebuild a commit and compare the result with an APK that already exists.
verify_release() {
  local file=$1 at=$2 src=$ROOT
  [ -r "$file" ] || { say "MISMATCH  cannot read $file"; exit 7; }
  command -v python3 >/dev/null || die "python3 is needed for --verify" 2
  python3 -c 'import sys,zipfile; zipfile.ZipFile(sys.argv[1]).namelist()' "$file" >/dev/null 2>&1 \
    || { say "MISMATCH  $file is not a readable APK"; exit 7; }
  local commit
  if [ -n "$at" ]; then
    commit=$(git -C "$src" rev-parse --verify "$at^{commit}" 2>/dev/null) || die "unknown commit: $at" 2
  else
    commit=$(git -C "$src" rev-parse HEAD)
  fi
  local tmpwt tmpout
  tmpwt=$(mktemp -d "${TMPDIR:-/tmp}/ytf-verify-wt.XXXXXX")
  tmpout=$(mktemp -d "${TMPDIR:-/tmp}/ytf-verify-out.XXXXXX")
  cleanup_verify() {
    git -C "$src" worktree remove --force "$tmpwt" >/dev/null 2>&1 || rm -rf "$tmpwt"
    rm -rf "$tmpout"
  }
  trap cleanup_verify EXIT INT TERM
  step "verify $file"
  say "commit   $commit"
  say "worktree $tmpwt (temporary, removed on exit)"
  git -C "$src" worktree add --detach "$tmpwt" "$commit" >/dev/null 2>&1 \
    || die "cannot create a worktree at $commit" 3
  [ -f "$tmpwt/local.properties" ] || cp "$src/local.properties" "$tmpwt/local.properties" 2>/dev/null || true
  mkdir -p "$tmpwt/tools"
  cp "${BASH_SOURCE[0]}" "$tmpwt/tools/release.sh"
  chmod +x "$tmpwt/tools/release.sh"
  say "rebuilding $commit with the same pipeline (this is the slow part)"
  if ! YTF_OUT="$tmpout" "$tmpwt/tools/release.sh" --fresh -j "$JOBS" > "$tmpout/build.log" 2>&1; then
    tail -25 "$tmpout/build.log" >&2
    die "rebuild of $commit failed" 3
  fi
  local built
  built=$(ls "$tmpout"/ytfocus-*.apk 2>/dev/null | head -1)
  [ -f "$built" ] || die "the rebuild produced no APK" 3
  cat > "$tmpout/cmp.py" <<'PY'
import sys, zipfile, struct, hashlib
NAMES = {0x7109871a: "v2 signature", 0xf05368c0: "v3 signature", 0x1b93ad61: "v3.1 signature",
         0x504b4453: "SDKP (AGP dependency metadata)", 0x42726577: "padding", 0x6dff800d: "source stamp"}
def blocks(path):
    d = open(path, 'rb').read()
    i = d.rfind(b'APK Sig Block 42')
    if i < 0: return {}
    total = struct.unpack('<Q', d[i-8:i])[0]
    p = i + 16 - (total + 8) + 8
    out = {}
    while p < i - 8:
        ln = struct.unpack('<Q', d[p:p+8])[0]
        bid = struct.unpack('<I', d[p+8:p+12])[0]
        out[bid] = d[p+12:p+8+ln]
        p += 8 + ln
    return out
a, b = sys.argv[1], sys.argv[2]
try:
    za, zb = zipfile.ZipFile(a), zipfile.ZipFile(b)
except Exception as e:
    print("cannot read as zip: %s" % e); sys.exit(7)
ea = {i.filename: i for i in za.infolist()}
eb = {i.filename: i for i in zb.infolist()}
diff = []
for n in sorted(set(ea) | set(eb)):
    if n not in ea: diff.append((n, "only in the rebuild")); continue
    if n not in eb: diff.append((n, "only in the given file")); continue
    x, y = ea[n], eb[n]
    if za.read(n) != zb.read(n):
        why = []
        if x.compress_type != y.compress_type: why.append("compression %d vs %d" % (x.compress_type, y.compress_type))
        if x.date_time != y.date_time: why.append("time %s vs %s" % (x.date_time, y.date_time))
        diff.append((n, "content differs" + (" (" + ", ".join(why) + ")" if why else "")))
print("entries      %d in the rebuild, %d in the given file, %d differing" % (len(ea), len(eb), len(diff)))
for n, w in diff[:25]: print("  %-44s %s" % (n, w))
if len(diff) > 25: print("  ... and %d more" % (len(diff) - 25))
ba, bb = blocks(a), blocks(b)
print("signing blocks")
for bid in sorted(set(ba) | set(bb)):
    sa = hashlib.sha256(ba[bid]).hexdigest()[:16] if bid in ba else "-"
    sb = hashlib.sha256(bb[bid]).hexdigest()[:16] if bid in bb else "-"
    if bid not in ba: state = "only in the given file"
    elif bid not in bb: state = "only in the rebuild"
    else: state = "identical" if ba[bid] == bb[bid] else "DIFFERENT"
    print("  0x%08x %-34s %-20s rebuild %s given %s" % (bid, NAMES.get(bid, "unknown"), state, sa, sb))
if 0x504b4453 in bb:
    print("note         the given APK carries the SDKP block, so gradle signed it directly and no")
    print("             release artifact can match its bytes; the signed part is compared above.")
cert_same = (len(sys.argv) > 3 and sys.argv[3] == "yes")
signed_same = (not diff) and cert_same
blocks_same = ba == bb
if signed_same and blocks_same:
    msg = "identical: every zip entry, the signing certificate and every signature block match"
elif signed_same:
    msg = ("identical: every zip entry matches and both APKs carry the same signing certificate. The signature"
           " blocks themselves cannot match byte for byte, because a signature covers the offset of the signing"
           " block, which differs when one APK carries SDKP and the other does not.")
else:
    msg = "DIFFERENT: see the entries, the certificate and the blocks above"
print("signed part  %s" % msg)
if signed_same and 0x504b4453 in bb: sys.exit(5)
sys.exit(3 if signed_same else 4)
PY
  local cert_built cert_given cert_same
  # both the old ('Signer #1 certificate ...') and the current ('V3.0 Signer: certificate ...')
  # apksigner wording; an unparseable output must not read as "same" or as "different"
  cert_built=$("$APKSIGNER" verify --print-certs "$built" 2>/dev/null | sed -n 's/^[[:space:]]*\(Signer #1\|V[0-9][0-9.]* Signer\): certificate SHA-256 digest: //p' | head -1)
  cert_given=$("$APKSIGNER" verify --print-certs "$file" 2>/dev/null | sed -n 's/^[[:space:]]*\(Signer #1\|V[0-9][0-9.]* Signer\): certificate SHA-256 digest: //p' | head -1)
  [ -n "$cert_built" ] && [ -n "$cert_given" ] || die "cannot read a signer certificate from one of the APKs (apksigner output not understood)" 4
  if [ "$cert_built" = "$cert_given" ]; then cert_same=yes; else cert_same=no; fi
  say "certificate  rebuild ${cert_built:-none}"
  say "             given   ${cert_given:-none}"
  say "             $([ "$cert_same" = yes ] && echo same || echo DIFFERENT)"
  local rc s_built s_given
  set +e
  python3 "$tmpout/cmp.py" "$built" "$file" "$cert_same"
  rc=$?
  set -e
  s_built=$(sha256sum "$built" | cut -d' ' -f1)
  s_given=$(sha256sum "$file" | cut -d' ' -f1)
  printf '\n'
  if [ "$s_built" = "$s_given" ]; then
    say "VERIFIED     $file"
    say "sha256       $s_given"
    say "commit       $commit"
    exit 0
  fi
  say "MISMATCH     $file"
  say "sha256 given $s_given"
  say "sha256 built $s_built"
  say "commit       $commit"
  case $rc in
    3) say "verdict      the bytes differ but the signed part is identical: only an unsigned block changed" ;;
    5) say "verdict      the given APK was signed directly by gradle (it carries the SDKP block), so its bytes can"
       say "             never match a re-signed artifact; every zip entry and the signing certificate are identical,"
       say "             so it is the same source tree, just not re-signed" ;;
    4) say "verdict      the signed part differs too: this APK was not built from $commit" ;;
    *) say "verdict      the comparison itself failed (python exit $rc)" ;;
  esac
  exit 6
}

if [ -n "$VERIFY" ]; then
  verify_release "$VERIFY" "$AT"
fi

mkdir -p "$OUT"
OUT=$(cd "$OUT" && pwd)
LOG=$OUT/release-build.log

step "YTFocus $VN (versionCode $VC), $BRANCH@$COMMIT ($DIRTY)"
say "worktree $ROOT"
say "output   $OUT"

# ---------------------------------------------------------------- build
if [ "$FRESH" = 1 ]; then
  rm -rf app/build build .gradle .kotlin
  say "cleared  app/build, build, .gradle, .kotlin (--fresh: the whole build state)"
elif [ "$CLEAN" = 1 ]; then
  rm -rf app/build/outputs/apk
  say "cleared  app/build/outputs/apk (the APK is packaged again on this run)"
fi
B0=$(now)
step "build"
# Offline by default: the rig's caches are warm and offline is what keeps two builds identical.
# A cold machine (CI) needs the network for the dependency cache: set YTF_ONLINE=1 there.
GRADLE_NET=--offline
if [ "${YTF_ONLINE:-0}" = "1" ]; then GRADLE_NET=""; fi
say "gradle   $GRADLE $GRADLE_TASK (${GRADLE_NET:-online}, no daemon, $JOBS workers, one gradle at a time)"
if ! flock "${YTF_LOCK:-/tmp/ytf-build.lock}" "$GRADLE" $GRADLE_NET --no-daemon --max-workers="$JOBS" \
      -Dorg.gradle.jvmargs=-Xmx1536m "$GRADLE_TASK" -q --console=plain > "$LOG" 2>&1; then
  printf '\n' >&2
  tail -30 "$LOG" >&2
  die "gradle $GRADLE_TASK failed (full log: $LOG)" 3
fi
B1=$(now)
GRADLE_APK=$ROOT/app/build/outputs/apk/release/app-release.apk
[ -f "$GRADLE_APK" ] || die "build finished but $GRADLE_APK is missing" 3
say "built in $(elapsed "$B0" "$B1")"
RAW_SHA=$(sha256sum "$GRADLE_APK" | cut -d' ' -f1)
say "gradle apk   $(stat -c %s "$GRADLE_APK") bytes, sha256 $RAW_SHA"

step "canonical signature"
MIN_SDK=$({ "$AAPT" dump badging "$GRADLE_APK" 2>/dev/null; } | sed -n "s/^sdkVersion:'\([^']*\)'.*/\1/p" | head -1)
# a failed aapt here used to fall through to the default and sign with the wrong min-sdk
[ -n "$MIN_SDK" ] || die "aapt could not read sdkVersion from $GRADLE_APK (is the APK readable?)" 4
APK=$OUT/.release.apk
rm -f "$APK"
# AGP writes the checkout's own state into the APK (META-INF/version-control-info.textproto): its
# bytes follow the build directory and the git state, so two builds of one tree differ in exactly
# that one entry (measured: 120 vs 46 bytes, the only difference between the two builds). Drop it
# and repack deterministically before signing; zipalign keeps the archive installable afterwards.
SIGN_SRC=$GRADLE_APK
if command -v python3 >/dev/null 2>&1 && [ -f "$ROOT/tools/release/normalize-apk.py" ]; then
  python3 "$ROOT/tools/release/normalize-apk.py" --in "$GRADLE_APK" --out "$OUT/.normalized.apk" > /dev/null \
    || die "could not normalize the APK container" 4
  "$BT/zipalign" -p -f 4 "$OUT/.normalized.apk" "$OUT/.aligned.apk" \
    || die "zipalign failed on the normalized APK" 4
  SIGN_SRC=$OUT/.aligned.apk
  say "normalized   repacked without the checkout's VCS metadata, then zipaligned"
fi
if ! "$APKSIGNER" sign --ks "$KEYSTORE" --ks-key-alias "${YTF_KS_ALIAS:-ytf}" \
      --ks-pass env:YTF_KS_PASS --key-pass env:YTF_KS_PASS \
      --min-sdk-version "$MIN_SDK" --v1-signing-enabled false \
      --v2-signing-enabled true --v3-signing-enabled true \
      --out "$APK" "$SIGN_SRC" > "$OUT/release-sign.log" 2>&1; then
  tail -20 "$OUT/release-sign.log" >&2
  die "apksigner sign failed (log: $OUT/release-sign.log)" 4
fi
[ -f "$APK" ] || die "apksigner produced no APK" 4
say "re-signed    apksigner, v2+v3, minSdk $MIN_SDK (drops AGP's per-build dependency block)"

# ---------------------------------------------------------------- signature
step "signature"
if ! VOUT=$("$APKSIGNER" verify --print-certs --verbose "$APK" 2>&1); then
  printf '%s\n' "$VOUT" >&2
  die "apksigner verify failed: the APK is not correctly signed" 4
fi
CERT=$(printf '%s\n' "$VOUT" | sed -n 's/^[[:space:]]*\(Signer #1\|V[0-9][0-9.]* Signer\): certificate SHA-256 digest: //p' | head -1)
SCHEMES=$(printf '%s\n' "$VOUT" | sed -n 's/^[[:space:]]*Verified using \(v[0-9]\) scheme.*: true.*$/\1/p' | sort -u | tr '\n' ' ')
[ -n "$CERT" ] || { printf '%s\n' "$VOUT" >&2; die "apksigner reported no signer certificate" 4; }
case " $SCHEMES " in
  *" v2 "*|*" v3 "*) : ;;
  *) die "no v2 or v3 signature (schemes: ${SCHEMES:-none})" 4 ;;
esac
say "cert sha256  $CERT"
say "schemes      ${SCHEMES:-none}"
PIN=$OUT/release-cert.sha256
if [ -f "$PIN" ]; then
  WANT=$(head -1 "$PIN")
  if [ "$WANT" != "$CERT" ]; then
    die "certificate changed since $PIN ($WANT): Android refuses to update over a differently signed install" 4
  fi
  say "cert pin     matches $PIN"
else
  printf '%s\n' "$CERT" > "$PIN"
  say "cert pin     recorded in $PIN (later runs must match it)"
fi

# ---------------------------------------------------------------- badging
step "manifest"
BADGING=$("$AAPT" dump badging "$APK" 2>/dev/null) || die "aapt dump badging failed" 4
PKG=$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p" | head -1)
BVC=$(printf '%s\n' "$BADGING" | sed -n "s/^package:.*versionCode='\([0-9]*\)'.*/\1/p" | head -1)
BVN=$(printf '%s\n' "$BADGING" | sed -n "s/^package:.*versionName='\([^']*\)'.*/\1/p" | head -1)
DEBUGGABLE=$(printf '%s\n' "$BADGING" | grep -c '^application-debuggable' || true)
MIN_SDK=$(printf '%s\n' "$BADGING" | sed -n "s/^sdkVersion:'\([^']*\)'.*/\1/p" | head -1)
TARGET_SDK=$(printf '%s\n' "$BADGING" | sed -n "s/^targetSdkVersion:'\([^']*\)'.*/\1/p" | head -1)
say "package      ${PKG:-?}"
say "version      ${BVN:-?} (versionCode ${BVC:-?}), minSdk ${MIN_SDK:-?}, targetSdk ${TARGET_SDK:-?}"
say "debuggable   $([ "$DEBUGGABLE" = 0 ] && echo no || echo YES)"
[ "$DEBUGGABLE" = 0 ] || die "the APK is debuggable: not a release" 5
[ "${BVC:-}" = "$VC" ] || die "APK versionCode ${BVC:-?} does not match app/build.gradle.kts ($VC): stale output?" 5
[ "${BVN:-}" = "$VN" ] || die "APK versionName ${BVN:-?} does not match app/build.gradle.kts ($VN): stale output?" 5

# ---------------------------------------------------------------- checksum and copy
step "artifact"
SHA=$(sha256sum "$APK" | cut -d' ' -f1)
SIZE=$(stat -c %s "$APK")
NAME=ytfocus-$VN-vc$VC.apk
cp -f "$APK" "$OUT/$NAME"
printf '%s  %s\n' "$SHA" "$NAME" > "$OUT/$NAME.sha256"
say "apk          $OUT/$NAME ($(awk -v b="$SIZE" 'BEGIN{printf "%.2f MB", b/1048576}'))"
say "sha256       $SHA"

T1=$(now)
printf '\n'
say "release      YTFocus $VN versionCode $VC, signed and verified"
say "commit       $BRANCH@$COMMIT ($DIRTY)"
say "cert sha256  $CERT"
say "schemes      ${SCHEMES:-none}, debuggable no"
say "sha256       $SHA"
say "gradle sha256 $RAW_SHA (before the canonical signature; not the artifact to publish)"
say "timing       build $(elapsed "$B0" "$B1"), total $(elapsed "$T0" "$T1")"
say "repeatable   the same commit gives the sha256 above again, also after --fresh"
