#!/usr/bin/env bash
# Makes jsdom resolvable for tests/dom-regression/*.mjs and the node tests. No network unless JSDOM_DIR is unset and jsdom is missing.
# JSDOM_DIR: a directory that contains node_modules/jsdom (it is linked) or that IS the jsdom package (JSDOM_PATH is then set by the caller).
# JSDOM_VERSION: version npm installs when JSDOM_DIR is unset (default: whatever npm resolves; pin it here once measured: not measured).
set -e
cd "$(dirname "$0")/.."
T=tests/dom-regression/node_modules
[ -e "$T/jsdom" ] && exit 0
if [ -n "$JSDOM_DIR" ]; then
  if [ -d "$JSDOM_DIR/node_modules/jsdom" ]; then rm -f "$T" 2>/dev/null || true; ln -s "$JSDOM_DIR/node_modules" "$T"; exit 0; fi
  echo "setup-node-modules: JSDOM_DIR=$JSDOM_DIR has no node_modules/jsdom" >&2; exit 1
fi
command -v npm >/dev/null || { echo "setup-node-modules: no JSDOM_DIR and no npm; set JSDOM_DIR" >&2; exit 1; }
rm -f "$T" 2>/dev/null || true
npm install --no-save --no-audit --no-fund --prefix tests/dom-regression "jsdom${JSDOM_VERSION:+@$JSDOM_VERSION}" >/dev/null
[ -e "$T/jsdom" ]
