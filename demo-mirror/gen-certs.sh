#!/usr/bin/env bash
# Demo CA + leaf for the mirror. The CA goes into the emulator's trust store (the app is a debug
# build, which trusts user-installed CAs), so both Chrome and the app's own upstream connection
# accept the mirror's certificate.
set -euo pipefail
D="$(dirname "$0")/certs"; mkdir -p "$D"
openssl req -x509 -newkey rsa:2048 -nodes -keyout "$D/ca.key" -out "$D/ca.pem" -days 3 \
  -subj "/CN=YTFocus Demo Mirror CA" -addext "basicConstraints=critical,CA:TRUE" \
  -addext "keyUsage=critical,keyCertSign,cRLSign" 2>/dev/null
openssl req -newkey rsa:2048 -nodes -keyout "$D/leaf.key" -out "$D/leaf.csr" \
  -subj "/CN=m.youtube.com" 2>/dev/null
cat > "$D/leaf.ext" <<'EXT'
subjectAltName=DNS:m.youtube.com,DNS:youtube.com,DNS:www.youtube.com,DNS:i.ytimg.com
basicConstraints=CA:FALSE
keyUsage=digitalSignature,keyEncipherment
extendedKeyUsage=serverAuth
EXT
openssl x509 -req -in "$D/leaf.csr" -CA "$D/ca.pem" -CAkey "$D/ca.key" -CAcreateserial \
  -out "$D/leaf.pem" -days 3 -extfile "$D/leaf.ext" 2>/dev/null
openssl x509 -in "$D/ca.pem" -noout -subject
openssl x509 -in "$D/leaf.pem" -noout -subject -ext subjectAltName | head -3
