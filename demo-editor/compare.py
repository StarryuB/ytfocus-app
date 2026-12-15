#!/usr/bin/env python3
"""Before/after frames from the finished video, side by side.

  compare.py --video out/demo-final.mp4 --timeline out/demo-final.mp4.json \
             --out out/demo-final.home-compare.png
"""
import argparse, json, os, subprocess, sys


def frame(video, t, out):
    subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", f"{t:.2f}", "-i", video,
                    "-frames:v", "1", out], check=True)
    return out


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--video", required=True)
    ap.add_argument("--timeline", required=True)
    ap.add_argument("--out", required=True)
    ap.add_argument("--at", type=float, default=0.35, help="where inside the scene to sample")
    args = ap.parse_args()

    tl = json.load(open(args.timeline, encoding="utf-8"))
    def pick(*words):
        for sc in tl["scenes"]:
            if all(w in sc["name"] for w in words) and sc.get("kind", "clip") != "still":
                return sc
        return None

    off = pick("home-off") or pick("home_off")
    on = pick("home-on") or pick("home_on")
    if not off or not on:
        print("no home-off/home-on scene pair in the timeline", file=sys.stderr)
        sys.exit(1)

    tmp = os.path.dirname(os.path.abspath(args.out))
    a = frame(args.video, off["final_start"] + (off["final_end"] - off["final_start"]) * args.at,
              os.path.join(tmp, "cmp-off.png"))
    b = frame(args.video, on["final_start"] + (on["final_end"] - on["final_start"]) * args.at,
              os.path.join(tmp, "cmp-on.png"))

    from PIL import Image, ImageDraw
    ia, ib = Image.open(a).convert("RGB"), Image.open(b).convert("RGB")
    w, h = ia.size
    pad, bar = 12, 56
    sheet = Image.new("RGB", (w * 2 + pad * 3, h + bar + pad * 2), (18, 18, 18))
    sheet.paste(ia, (pad, bar))
    sheet.paste(ib, (w + pad * 2, bar))
    d = ImageDraw.Draw(sheet)
    d.text((pad + 8, 18), "filter OFF: 8 videos", fill=(255, 220, 0))
    d.text((w + pad * 2 + 8, 18), "filter ON: 5 videos, the rest moved up", fill=(90, 230, 150))
    sheet.save(args.out)
    print(f"wrote {args.out} ({sheet.size[0]}x{sheet.size[1]}) "
          f"from {off['name']}@{off['final_start']:.2f}s and {on['name']}@{on['final_start']:.2f}s")


if __name__ == "__main__":
    main()
