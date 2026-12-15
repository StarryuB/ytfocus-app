#!/usr/bin/env bash
# Assembles the demo: browser scenes at 25 fps, the app's own screens as 2 s stills between them.
set -euo pipefail
OUT=out; CLIPS=$OUT/clips; APP=demo-mirror/appshots
mkdir -p "$OUT/parts"
seg(){ # $1 = input, $2 = output, $3 = 1 when it is a still image
  if [ "$3" = "1" ]; then
    ffmpeg -y -loop 1 -t 2 -i "$1" -vf "scale=720:1280:flags=lanczos,fps=25,format=yuv420p" -c:v libx264 -preset medium -crf 26 -an "$2" >/dev/null 2>&1
  else
    ffmpeg -y -i "$1" -vf "scale=720:1280:flags=lanczos,fps=25,format=yuv420p" -c:v libx264 -preset medium -crf 26 -an "$2" >/dev/null 2>&1
  fi
}
seg "$CLIPS/home_off.webm"   "$OUT/parts/01.mp4" 0
seg "$CLIPS/shorts_off.webm" "$OUT/parts/02.mp4" 0
seg "$APP/m-app-off.png"     "$OUT/parts/03.mp4" 1
seg "$APP/m-app-on.png"      "$OUT/parts/04.mp4" 1
seg "$CLIPS/home_on.webm"    "$OUT/parts/05.mp4" 0
seg "$CLIPS/shorts_on.webm"  "$OUT/parts/06.mp4" 0
seg "$APP/m-app-final-start.png" "$OUT/parts/07.mp4" 1
seg "$APP/m-app-final-end.png"   "$OUT/parts/08.mp4" 1
: > "$OUT/concat.txt"
for f in "$OUT"/parts/0*.mp4; do echo "file '$(basename "$f")'" >> "$OUT/concat.txt"; done
(cd "$OUT/parts" && ffmpeg -y -f concat -safe 0 -i ../concat.txt -c copy ../demo.mp4 >/dev/null 2>&1)
ffprobe -v error -select_streams v:0 -count_frames -show_entries stream=nb_read_frames,width,height -show_entries format=duration,size -of default=nw=1 "$OUT/demo.mp4"
