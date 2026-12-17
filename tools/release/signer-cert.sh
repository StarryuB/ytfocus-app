#!/bin/sh
# Print the signer certificate SHA-256 digest from apksigner's output on stdin.
#
#   apksigner verify --print-certs [--verbose] app.apk | tools/release/signer-cert.sh
#
# apksigner has printed this one field under several different prefixes:
#   Signer #1 certificate SHA-256 digest: <hex>                                   (build-tools <= 34)
#   V3.0 Signer: certificate SHA-256 digest: <hex>                                (build-tools 35/36, v3-only APK)
#   Signer (minSdkVersion=30, maxSdkVersion=...) certificate SHA-256 digest: <hex> (v3 signer with an SDK range)
# so match the field and not the prefix. A prefix-bound pattern turns a new apksigner wording into
# "no signer certificate", which reads like an unsigned APK and stops the caller before it gets to
# the next step.
#
# A line for the key ("Signer #1 public key SHA-256 digest:") does not contain "certificate
# SHA-256 digest:", so it cannot be mistaken for the certificate. Exit 1 when no 64-hex digest is
# found: the caller must report that as an error, never as a pass.
set -u
digest=$(sed -n 's/.*certificate SHA-256 digest:[[:space:]]*\([0-9a-fA-F][0-9a-fA-F]*\).*/\1/p' | head -1)
case "$digest" in
  ''|*[!0-9a-fA-F]*) exit 1 ;;
esac
[ "${#digest}" -eq 64 ] || exit 1
printf '%s\n' "$digest"
