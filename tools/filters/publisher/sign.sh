#!/usr/bin/env bash
# Signs filters.json with ECDSA P-256 / SHA-256. Usage: FILTERS_SIGNING_KEY=/path/to/private.pem ./sign.sh
# Output: filters.json.sig = base64 (one line) of the DER signature over the exact bytes of filters.json, then ./verify.sh runs.
# ECDSA signatures are randomised: two runs give different .sig files and both verify. The key never lives in the repo.
set -euo pipefail
cd "$(dirname "$0")"
: "${FILTERS_SIGNING_KEY:?set FILTERS_SIGNING_KEY to the private key path}"
tmp=$(mktemp); trap 'rm -f "$tmp"' EXIT
echo "signing filters.json version $(python3 -c 'import json;print(json.load(open("filters.json"))["version"])')"
openssl dgst -sha256 -sign "$FILTERS_SIGNING_KEY" -out "$tmp" filters.json
base64 -w0 "$tmp" > filters.json.sig
./verify.sh
