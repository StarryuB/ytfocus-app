#!/usr/bin/env bash
# Maintainer path from start to end with a THROWAWAY key (never the real key, never pushes, no network):
# bump the version -> precheck -> filters-publish-check -> sign (publisher scripts) -> precheck --sig -> app model of FilterVerifier -> negatives.
# Usage: tools/filters/dry-run-e2e.sh        Exit 0 only when every step behaves as RELEASING.md says. Prints "E2E OK".
set -u
here=$(cd "$(dirname "$0")" && pwd); R=$(cd "$here/../.." && pwd); T=$(mktemp -d); trap 'rm -rf "$T"' EXIT; fail=0
step(){ echo "\$ $*"; "$@" 2>&1 | sed 's/^/    /'; return "${PIPESTATUS[0]}"; }
expect(){ local want=$1; shift; step "$@"; local rc=$?; if { [ "$want" = ok ] && [ $rc -ne 0 ]; } || { [ "$want" = bad ] && [ $rc -eq 0 ]; }; then echo "    UNEXPECTED (wanted $want, rc=$rc)"; fail=1; fi; }
live=$(python3 -c "import json;print(json.load(open('$R/filters/filters.json'))['version'])")
mkdir -p "$T/pub"; cp "$here/publisher/sign.sh" "$here/publisher/verify.sh" "$T/pub/"; cp "$here/publisher/gitattributes" "$T/pub/.gitattributes"
python3 - "$R/filters/filters.json" "$T/pub/filters.json" "$live" <<'PY'
import re, sys
s = open(sys.argv[1], encoding='utf-8').read(); v = int(sys.argv[3]) + 1
open(sys.argv[2], 'w', encoding='utf-8', newline='').write(re.sub(r'("version":\s*)\d+', r'\g<1>%d' % v, s, count=1))
PY
cp "$T/pub/filters.json" "$T/bundled.json"
echo "live version $live, candidate $((live+1))"
echo "-- step 1 and 2: precheck, then the publish check (bundled copy = the candidate, as in step 7)"
expect ok python3 "$here/precheck.py" "$T/pub/filters.json" --same-as "$T/bundled.json"
expect ok python3 "$R/tools/filters-publish-check.py" "$T/pub/filters.json" --live "$R/filters/filters.json" --floor "$live" --bundled "$T/bundled.json"
echo "-- the unbumped list must be refused by the publish check"
expect bad python3 "$R/tools/filters-publish-check.py" "$R/filters/filters.json" --live "$R/filters/filters.json" --floor "$live" --bundled "$R/filters/filters.json"
echo "-- step 3: sign with a throwaway key"
openssl ecparam -name prime256v1 -genkey -noout -out "$T/k.pem" 2>/dev/null; openssl ec -in "$T/k.pem" -pubout -out "$T/pub/pubkey.pem" 2>/dev/null
(cd "$T/pub" && FILTERS_SIGNING_KEY=$T/k.pem expect ok ./sign.sh)
expect ok python3 "$here/precheck.py" "$T/pub/filters.json" --sig "$T/pub/filters.json.sig"
echo "-- the app model of FilterVerifier accepts the pair"
expect ok node "$here/app-verify-model.js" "$T/pub/filters.json" "$T/pub/filters.json.sig" "$T/pub/pubkey.pem"
echo "-- negatives"
cp "$T/pub/filters.json" "$T/tam.json"; printf ' ' >> "$T/tam.json"
expect bad node "$here/app-verify-model.js" "$T/tam.json" "$T/pub/filters.json.sig" "$T/pub/pubkey.pem"
fold -w 40 "$T/pub/filters.json.sig" > "$T/wrap.sig"
echo "-- a wrapped signature: plain openssl accepts it, the app model, precheck and the publisher verify.sh refuse it"
( base64 -d "$T/wrap.sig" > "$T/wrap.der" 2>/dev/null; expect ok openssl dgst -sha256 -verify "$T/pub/pubkey.pem" -signature "$T/wrap.der" "$T/pub/filters.json" )
expect bad node "$here/app-verify-model.js" "$T/pub/filters.json" "$T/wrap.sig" "$T/pub/pubkey.pem"
expect bad python3 "$here/precheck.py" "$T/pub/filters.json" --sig "$T/wrap.sig"
mkdir -p "$T/w2"; cp "$T/pub/"{verify.sh,filters.json,pubkey.pem} "$T/w2/"; cp "$T/wrap.sig" "$T/w2/filters.json.sig"; (cd "$T/w2" && expect bad ./verify.sh)
openssl ecparam -name prime256v1 -genkey -noout -out "$T/k2.pem" 2>/dev/null
openssl dgst -sha256 -sign "$T/k2.pem" -out "$T/o.der" "$T/pub/filters.json"; base64 -w0 "$T/o.der" > "$T/o.sig"
echo "-- a list signed by another key"; expect bad node "$here/app-verify-model.js" "$T/pub/filters.json" "$T/o.sig" "$T/pub/pubkey.pem"
[ $fail -eq 0 ] && echo "E2E OK" || echo "E2E FAILED"
exit $fail
