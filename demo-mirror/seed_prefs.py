#!/usr/bin/env python3
"""Writes the app's DataStore Preferences file (androidx.datastore.preferences PreferencesProto)
with the demo configuration: every Unhook-style hide toggle OFF, one keyword, filter off."""
import sys

TOGGLES = ["hideHome","hideSidebar","hideRecommended","hideChat","hidePlaylist","hideFundraiser",
           "hideEndscreen","hideEndcards","hideShorts","hideComments","hideMixes","hideMerch",
           "hideVideoInfo","hideHeader","hideNotifications","hideInapt","hideExplore",
           "hideMoreFromYouTube","hideSubscriptions","hideInaptShelves","hideActionBar",
           "hideChannelBar","hideDescription","hideCommentAvatars","redirectHomeToSubs",
           "disableAutoplay","disableAnnotations","filterComments","showOnChannels"]

def varint(n):
    out = bytearray()
    while True:
        b = n & 0x7F; n >>= 7
        out.append(b | (0x80 if n else 0))
        if not n: return bytes(out)

def tag(field, wt): return varint((field << 3) | wt)

def ld(field, payload): return tag(field, 2) + varint(len(payload)) + payload

def val_bool(v): return ld(2, tag(1, 0) + varint(1 if v else 0))
def val_str(s): 
    b = s.encode(); return ld(2, tag(5, 2) + varint(len(b)) + b)

def entry(key, value):
    body = ld(1, key.encode()) + value
    return ld(1, body)

def main(path, keyword):
    out = bytearray()
    for t in TOGGLES:
        out += entry(t, val_bool(False))
    out += entry("keywords", val_str(keyword))
    out += entry("want_on", val_bool(False))
    with open(path, "wb") as f:
        f.write(out)
    print("wrote %s (%d bytes, keyword=%r)" % (path, len(out), keyword))

if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2] if len(sys.argv) > 2 else "Minecraft")
