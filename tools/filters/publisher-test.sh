#!/usr/bin/env bash
# Test for tools/filters/publisher/{sign,verify}.sh in a temp dir with a throwaway key. Prints "ran N cases" and FAIL lines.
set -u
here=$(cd "$(dirname "$0")" && pwd); P="$here/publisher"; ran=0; bad=0
T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
case_(){ ran=$((ran+1)); if [ "$2" != "$3" ]; then bad=$((bad+1)); echo "FAIL $1 (got $2 want $3)"; fi; }
openssl ecparam -name prime256v1 -genkey -noout -out "$T/k.pem" 2>/dev/null; openssl ec -in "$T/k.pem" -pubout -out "$T/pubkey.pem" 2>/dev/null
mk(){ rm -rf "$T/w"; mkdir "$T/w"; cp "$P"/sign.sh "$P"/verify.sh "$T/w/" 2>/dev/null; cp "$T/pubkey.pem" "$T/w/"; printf '{\n "schema": 1,\n "version": 14\n}\n' > "$T/w/filters.json"; }
rc(){ ( cd "$T/w" && "$@" >/dev/null 2>&1 ); echo $?; }
mk; case_ "sign + verify" "$(FILTERS_SIGNING_KEY=$T/k.pem rc ./sign.sh)" 0
case_ "verify alone" "$(rc ./verify.sh)" 0
case_ "signature is one line" "$(wc -l < "$T/w/filters.json.sig" | tr -d ' ')" 0
printf ' ' >> "$T/w/filters.json"; case_ "one extra byte" "$(rc ./verify.sh)" 1
mk; FILTERS_SIGNING_KEY=$T/k.pem rc ./sign.sh >/dev/null; fold -w 40 "$T/w/filters.json.sig" > "$T/w/s2"; mv "$T/w/s2" "$T/w/filters.json.sig"; case_ "wrapped signature" "$(rc ./verify.sh)" 1
mk; FILTERS_SIGNING_KEY=$T/k.pem rc ./sign.sh >/dev/null; printf '\n' >> "$T/w/filters.json.sig"; case_ "newline after the signature is fine" "$(rc ./verify.sh)" 0
mk; printf '\xef\xbb\xbf' | cat - "$T/w/filters.json" > "$T/w/f2"; mv "$T/w/f2" "$T/w/filters.json"; case_ "BOM refused even when signed" "$(FILTERS_SIGNING_KEY=$T/k.pem rc ./sign.sh)" 1
mk; sed -i 's/$/\r/' "$T/w/filters.json"; case_ "CR refused even when signed" "$(FILTERS_SIGNING_KEY=$T/k.pem rc ./sign.sh)" 1
mk; case_ "no key set" "$(rc ./sign.sh)" 1
mk; openssl ecparam -name prime256v1 -genkey -noout -out "$T/k2.pem" 2>/dev/null; case_ "key does not match pubkey.pem" "$(FILTERS_SIGNING_KEY=$T/k2.pem rc ./sign.sh)" 1
mk; ( cd "$T/w" && FILTERS_SIGNING_KEY=$T/k.pem ./sign.sh >/dev/null 2>&1 ); ls /tmp/filters.sig.der /tmp/filters.sig.check >/dev/null 2>&1; case_ "no fixed /tmp file names" "$?" 2
echo "ran $ran cases"; exit $bad
