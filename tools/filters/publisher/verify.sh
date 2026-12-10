#!/usr/bin/env bash
# Verifies filters.json.sig against pubkey.pem the way the app does, and refuses what the app refuses even when openssl would accept it:
# a signature that is not one line of plain base64 (the app's decoder rejects wrapped lines, base64 -d does not), longer than 200 characters, a BOM, CR characters.
set -euo pipefail
cd "$(dirname "$0")"
sig=$(cat filters.json.sig)
[ -n "$sig" ] && [ ${#sig} -le 200 ] || { echo "signature is empty or longer than 200 characters" >&2; exit 1; }
case "$sig" in *[!A-Za-z0-9+/=]*) echo "signature must be one line of plain base64 (no spaces, no wrapping)" >&2; exit 1;; esac
[ "$(head -c3 filters.json | od -An -tx1 | tr -d ' \n')" != efbbbf ] || { echo "filters.json starts with a UTF-8 BOM" >&2; exit 1; }
LC_ALL=C grep -q $'\r' filters.json && { echo "filters.json contains CR characters (LF only)" >&2; exit 1; }
tmp=$(mktemp); trap 'rm -f "$tmp"' EXIT
printf %s "$sig" | base64 -d > "$tmp"
openssl dgst -sha256 -verify pubkey.pem -signature "$tmp" filters.json
