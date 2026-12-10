#!/usr/bin/env bash
# Dry run of RELEASING.md section 2 (steps 1-4) in a temp dir, with a THROWAWAY key. Never uses the real key, never pushes, no network.
# Usage: tools/filters/dry-run-release.sh [PATH_TO_YTFOCUS_FILTERS_CLONE]   (default: $YTF_FILTERS_REPO, else ../ytfocus-filters next to this repo)
# It copies this repo's CURRENT HEAD and the filters repo's HEAD, and takes filters/filters.json from this working tree.
# Exit 0 only when every step behaves as RELEASING.md says (including: the throwaway key is refused until pubkey.pem is swapped in the temp copy).
set -u
here=$(cd "$(dirname "$0")" && pwd); R=$(cd "$here/../.." && pwd)
F=${1:-${YTF_FILTERS_REPO:-$R/../ytfocus-filters}}
[ -d "$F/.git" ] || { echo "SKIP: no ytfocus-filters clone at $F (pass the path or set YTF_FILTERS_REPO)"; exit 2; }
F=$(cd "$F" && pwd); T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; fail=0
step(){ local s=$(date +%s%N); echo "\$ $*"; "$@" 2>&1 | sed 's/^/    /'; local rc=${PIPESTATUS[0]}; echo "    [rc=$rc, $(( ($(date +%s%N)-s)/1000000 )) ms]"; return $rc; }
expect(){ local want=$1; shift; step "$@"; local rc=$?; if { [ "$want" = ok ] && [ $rc -ne 0 ]; } || { [ "$want" = bad ] && [ $rc -eq 0 ]; }; then echo "    UNEXPECTED (wanted $want)"; fail=1; fi; }
cd "$T"
git clone -q "$F" ytfocus-filters && git clone -q "$R" YTFocus || { echo "clone failed"; exit 1; }
cp "$R/filters/filters.json" YTFocus/filters/filters.json
cp "$R/tools/filters/"* YTFocus/tools/filters/ 2>/dev/null
cp YTFocus/filters/filters.json ytfocus-filters/filters.json
echo "version: $(python3 -c 'import json;print(json.load(open("YTFocus/filters/filters.json"))["version"])')"
expect ok python3 YTFocus/tools/filters/precheck.py YTFocus/filters/filters.json --same-as ytfocus-filters/filters.json
cd ytfocus-filters
app=$(grep -o 'PUBLIC_KEY_B64 = "[^"]*"' "$R/app/src/main/java/com/ytfocus/app/inject/FilterList.kt" | cut -d'"' -f2)
pem=$(grep -v -- '-----' pubkey.pem | tr -d '\n')
if [ "$app" = "$pem" ]; then echo "app PUBLIC_KEY_B64 == pubkey.pem"; else echo "MISMATCH: app PUBLIC_KEY_B64 != pubkey.pem"; fail=1; fi
expect ok openssl ecparam -name prime256v1 -genkey -noout -out "$T/test-key.pem"
openssl ec -in "$T/test-key.pem" -pubout -out "$T/test-pub.pem" 2>/dev/null
echo "-- throwaway key with the real pubkey.pem in place: must FAIL"
FILTERS_SIGNING_KEY=$T/test-key.pem expect bad ./sign.sh
rm -f filters.json.sig
echo "-- temp copy only: swap pubkey.pem for the throwaway public key"
cp "$T/test-pub.pem" pubkey.pem
FILTERS_SIGNING_KEY=$T/test-key.pem expect ok ./sign.sh
expect ok ./verify.sh
expect ok python3 ../YTFocus/tools/filters/precheck.py filters.json --sig filters.json.sig
git add -A; git -c user.name=dry -c user.email=dry@example.invalid commit -qm dry
cd "$T"; git clone -q ytfocus-filters clean; cd clean
expect ok ./verify.sh
printf ' ' >> filters.json
echo "-- one extra byte: must FAIL"; expect bad ./verify.sh
echo "-- the real published copy still verifies with the real key"; (cd "$F" && expect ok ./verify.sh)
[ $fail -eq 0 ] && echo "DRY RUN OK" || echo "DRY RUN FAILED"
exit $fail
