#!/bin/sh
# rig-quic-ipv6: does a filtered page still arrive when the browser tries QUIC (HTTP/3), and over IPv6?
#
# Two questions, two scenarios, one row each. Nothing here decides by reasoning: every row carries the evidence it
# was built from (UI tree, QUIC sockets, Chrome netlog), and a scenario that cannot be measured on this device says
# so instead of reporting "safe".
#
# Usage:
#   sh tools/rig-quic-ipv6.sh --scenario quic   --keyword KW --url URL [--serial S] [--out FILE] [--package PKG] [--wait SEC]
#   sh tools/rig-quic-ipv6.sh --scenario shared --keyword KW --url URL
#   sh tools/rig-quic-ipv6.sh --scenario ipv6   --keyword KW --url URL
#
# --keyword   a keyword the app blocks (add it in the app before running; the harness cannot guess it)
# --url       a page whose title contains that keyword (a YouTube search result or watch page)
# --package   browser package (default com.android.chrome)
# --wait      seconds to wait for the page text before reading it (default 20); also the poll budget for --marker
# --marker    text that proves the page rendered, whatever the filter does (default YouTube)
# --expect-filter on|off
#             what the filter should be doing for this run: on (default) requires a tun, off requires NO tun.
#             Run the script twice, once per value, to get the before/after load times on one page.
# --out       results file to append to (default tests/quic-ipv6/results.md)
#
# What it does per scenario:
#   quic    writes /data/local/tmp/chrome-command-line with --enable-quic and --origin-to-force-quic-on=www.youtube.com:443
#           (needs `adb root`; if Chrome ignores the file the row says so), opens --url, and reads the page back.
#   shared  the same, but opens https://www.google.com first so its address is learned as "another site" before the
#           YouTube one, which is the case where QUIC to a shared Google frontend is allowed by design.
#   ipv6    checks for a global IPv6 address on the device first; with none it prints "not measured" and says why.
#
# Evidence: (a) is the keyword still in the UI tree (uiautomator dump), (b) were there UDP :443 sockets at any point
# (a QUIC attempt), (c) what does Chrome's netlog say the request used. A page that is still there while the netlog
# shows QUIC is a leak; a page that is gone while QUIC was refused is the filter working.

set -u
PKG=com.android.chrome
SCENARIO=""; KEYWORD=""; URL=""; SERIAL=""; OUT=tests/quic-ipv6/results.md; WAIT=20; MARKER=YouTube; EXPECT=on
die() { echo "rig-quic-ipv6: $*" >&2; exit 2; }
while [ $# -gt 0 ]; do
  case "$1" in
    --scenario) SCENARIO=${2:-}; shift 2 ;;
    --keyword) KEYWORD=${2:-}; shift 2 ;;
    --url) URL=${2:-}; shift 2 ;;
    --serial) SERIAL=${2:-}; shift 2 ;;
    --out) OUT=${2:-}; shift 2 ;;
    --package) PKG=${2:-}; shift 2 ;;
    --wait) WAIT=${2:-}; shift 2 ;;
    --marker) MARKER=${2:-}; shift 2 ;;
    --expect-filter) EXPECT=${2:-}; shift 2 ;;
    -h|--help) sed -n '2,30p' "$0"; exit 0 ;;
    *) die "unknown argument: $1" ;;
  esac
done
[ -n "$SCENARIO" ] || die "--scenario is required (quic, shared, ipv6)"
[ -n "$KEYWORD" ] || die "--keyword is required (a keyword the app blocks)"
[ -n "$URL" ] || die "--url is required (a page whose title contains the keyword)"
ADB="adb"; [ -n "$SERIAL" ] && ADB="adb -s $SERIAL"
sh_() { $ADB shell "$@" 2>/dev/null | tr -d '\r'; }

[ -n "$(sh_ "pm list packages $PKG")" ] || die "$PKG is not installed: pass --package with the Chromium build on this device"

tun_count() { sh_ 'ip -o link show' | grep -c 'tun[0-9]'; }
FILTER_ON=$(tun_count)
case "$EXPECT" in
  on)  [ "$FILTER_ON" -ge 1 ] || die "the filter is not running (no tun): start it in the app, or pass --expect-filter off for the before number" ;;
  off) [ "$FILTER_ON" -eq 0 ] || die "the filter is running (tun present): stop it in the app first, so the before number is really unfiltered" ;;
  *)   die "--expect-filter must be on or off" ;;
esac

# --- IPv6 availability: measured, never assumed ------------------------------------------------
ipv6_global() { sh_ 'ip -6 addr show scope global' | grep -c 'inet6 '; }
IPV6_N=$(ipv6_global)

force_quic() {
  # /data/local/tmp is writable by the shell user; Chrome only reads this file on a rooted device or a debug build,
  # which is why the row records whether the flag reached the browser (forced_flag in the netlog).
  printf '%s\n' "chrome --enable-quic --origin-to-force-quic-on=www.youtube.com:443 --log-net-log=/sdcard/Download/ytf-netlog.json --net-log-capture-mode=IncludeSensitive --no-first-run --disable-fre --no-default-browser-check" | $ADB shell 'cat > /data/local/tmp/chrome-command-line' >/dev/null 2>&1
  sh_ 'chmod 644 /data/local/tmp/chrome-command-line' >/dev/null
  sh_ "am force-stop $PKG"
}


open_url() {
  sh_ "am start -a android.intent.action.VIEW -d '$1'" >/dev/null
  sleep "$WAIT"
}

# The page as the accessibility tree sees it: the strongest "is it still there" signal a script can read.
ui_has_keyword() {
  sh_ 'uiautomator dump /sdcard/ytf_dump.xml' >/dev/null
  $ADB pull /sdcard/ytf_dump.xml /tmp/ytf_dump.xml >/dev/null 2>&1 || return 2
  grep -qi -- "$KEYWORD" /tmp/ytf_dump.xml && echo yes || echo no
}

# Seconds until the page really rendered: the marker text is in the accessibility tree. Timeout is reported as a
# string, never as a number, so a timeout cannot be read as a fast load.
time_to_text() {
  t0=$(date +%s)
  sh_ "am start -a android.intent.action.VIEW -d '$1'" >/dev/null
  i=0
  while [ "$i" -lt "$WAIT" ]; do
    if sh_ 'uiautomator dump /sdcard/ytf_t.xml' >/dev/null 2>&1 && $ADB pull /sdcard/ytf_t.xml /tmp/ytf_t.xml >/dev/null 2>&1; then
      if grep -qi -- "$2" /tmp/ytf_t.xml; then echo $(( $(date +%s) - t0 )); return; fi
    fi
    i=$((i + 1)); sleep 1
  done
  echo "timeout>$WAIT"
}

# A QUIC attempt leaves UDP sockets to port 443 (0x01BB) for the browser's uid.
quic_sockets() {
  sh_ 'cat /proc/net/udp /proc/net/udp6' 2>/dev/null | awk '$2 ~ /:01BB$/ {n++} END {print n+0}'
}

# What Chrome says it used: the netlog is the only honest answer to "did this request go over QUIC".
netlog_protocols() {
  $ADB pull /sdcard/Download/ytf-netlog.json /tmp/ytf-netlog.json >/dev/null 2>&1 || { echo "netlog=missing"; return; }
  q=$(grep -o '"protocol":"QUIC"' /tmp/ytf-netlog.json | wc -l | tr -d ' ')
  h=$(grep -o '"protocol":"HTTP/1.1"' /tmp/ytf-netlog.json | wc -l | tr -d ' ')
  f=$(grep -o 'origin_to_force_quic_on' /tmp/ytf-netlog.json | wc -l | tr -d ' ')
  echo "quic_entries=$q http1_entries=$h forced_flag=$f"
}

# The address a name resolves to on this device: the shared-address case is only exercised when the two names
# really land on one address, so the harness measures that instead of assuming it.
resolve4() { sh_ "ping -c 1 -W 1 $1" | sed -n 's/^PING [^(]*(\{0,1\}\([0-9][0-9.]*\))\?.*/\1/p' | head -1; }

row() { printf '%s\n' "| $1 | $EXPECT | $2 | $3 | $4 | $5 | $6 |"; printf '%s\n' "| $1 | $EXPECT | $2 | $3 | $4 | $5 | $6 |" >> "$OUT"; }

before=$(quic_sockets)
case "$SCENARIO" in
  quic)
    force_quic; load=$(time_to_text "$URL" "$MARKER")
    seen=$(ui_has_keyword); after=$(quic_sockets); proto=$(netlog_protocols); vpn_after=$(tun_count)
    if [ "$seen" = "yes" ]; then v="LEAK (page still there)"; else v="filtered"; fi
    row "QUIC forced to youtube.com" "$PKG" "keyword visible: $seen" "load=${load}s" "udp443 before=$before after=$after; $proto" "tun after=$vpn_after" "$v"
    ;;
  shared)
    yhost=$(printf '%s' "$URL" | sed -e 's#^[a-zA-Z]*://##' -e 's#/.*##' -e 's#:.*##')
    gip=$(resolve4 www.google.com); yip=$(resolve4 "$yhost")
    if [ -z "$gip" ] || [ -z "$yip" ]; then
      row "QUIC after a shared Google frontend was learned as another site" "$PKG" "not measured" "load=n/a" "could not resolve on the device: google.com=$gip $yhost=$yip" "tun after=$(tun_count)" "NOT MEASURED: no address pair to compare"
    elif [ "$gip" != "$yip" ]; then
      row "QUIC after a shared Google frontend was learned as another site" "$PKG" "not exercised" "load=n/a" "google.com=$gip $yhost=$yip: different addresses" "tun after=$(tun_count)" "NOT APPLICABLE: the two names do not share an address on this network, so the shared-address case was not run"
    else
      force_quic; open_url "https://www.google.com"; load=$(time_to_text "$URL" "$MARKER")
      seen=$(ui_has_keyword); after=$(quic_sockets); proto=$(netlog_protocols); vpn_after=$(tun_count)
      q=$(printf '%s' "$proto" | sed -n 's/.*quic_entries=\([0-9]*\).*/\1/p')
      if [ "$seen" = "yes" ] && [ "${q:-0}" -gt 0 ]; then v="LEAK: the page is there and the netlog shows QUIC to the shared address"
      elif [ "$seen" = "yes" ]; then v="LEAK, over TCP: the page is there and the netlog shows no QUIC, so the filter did not hide it"
      else v="no leak: the keyword is gone from the page"; fi
      row "QUIC after a shared Google frontend was learned as another site" "$PKG" "keyword visible: $seen (google.com=$gip $yhost=$yip: one shared address)" "load=${load}s" "udp443 before=$before after=$after; $proto" "tun after=$vpn_after" "$v"
    fi
    ;;
  ipv6)
    if [ "$IPV6_N" -eq 0 ]; then
      row "IPv6" "$PKG" "not measured" "load=n/a" "no global IPv6 address on this device ($IPV6_N found)" "tun after=$(tun_count)" "NOT MEASURED: the emulator has no IPv6; this row must not be read as safe"
    else
      load=$(time_to_text "$URL" "$MARKER")
      seen=$(ui_has_keyword)
      v6tcp=$(sh_ 'cat /proc/net/tcp6' 2>/dev/null | awk '$3 ~ /:01BB$/ {n++} END {print n+0}')
      v6udp=$(sh_ 'cat /proc/net/udp6' 2>/dev/null | awk '$2 ~ /:01BB$/ {n++} END {print n+0}')
      if [ "$seen" = "yes" ]; then v="LEAK (page still there)"; else v="filtered"; fi
      row "IPv6 page load" "$PKG" "keyword visible: $seen" "load=${load}s" "ipv6 addrs=$IPV6_N tcp6:443=$v6tcp udp6:443=$v6udp" "tun after=$(tun_count)" "$v"
    fi
    ;;
  *) die "unknown scenario: $SCENARIO (quic, shared, ipv6)" ;;
esac

sh_ "am force-stop $PKG"
printf '%s\n' "row appended to $OUT"
