#!/usr/bin/env python3
"""Read the finished video and check that the scenes really show what they claim.

OCR (tesseract) on sampled frames of every scene, then for each scene report
which expected titles were read, which were expected to be gone, and which were
expected but never appeared. This is how the video is checked against the claim
"the Minecraft videos disappeared and the rest moved up" without trusting the
recording lane's word for it.

  verify_titles.py --video out/demo-final.mp4 --timeline out/demo-final.mp4.json \
                   --expect demo-editor/expect.titles.json --report out/demo-final.titles.json
"""
import argparse, json, os, re, subprocess, sys


def norm(s):
    return re.sub(r"[^a-z0-9 ]+", " ", s.lower())


def ocr(path):
    """Tesseract on a 2x upscale for small frames; a 540x960 page is unreadable at 1x."""
    from PIL import Image
    im = Image.open(path).convert("L")
    if im.height < 1100:
        im = im.resize((im.width * 2, im.height * 2), Image.LANCZOS)
        path = path.replace(".png", "-2x.png")
        im.save(path)
    p = subprocess.run(["tesseract", path, "stdout", "--psm", "6"], capture_output=True, text=True)
    return p.stdout if p.returncode == 0 else ""


def seen(title, text):
    """Title read from the frame? OCR drops and mangles words, so match on words."""
    want = [w for w in norm(title).split() if len(w) >= 4]
    if not want:
        return False
    have = set(norm(text).split())
    hits = sum(1 for w in want if w in have)
    return hits >= max(2, int(len(want) * 0.6))


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--video", required=True)
    ap.add_argument("--timeline", required=True)
    ap.add_argument("--expect", required=True)
    ap.add_argument("--report", required=True)
    ap.add_argument("--tmp", default="/tmp/verify")
    ap.add_argument("--every", type=float, default=0.5)
    args = ap.parse_args()
    os.makedirs(args.tmp, exist_ok=True)

    tl = json.load(open(args.timeline, encoding="utf-8"))
    exp = json.load(open(args.expect, encoding="utf-8"))
    out = {"scenes": [], "ok": True, "problems": []}

    for sc in tl["scenes"]:
        name, s, e = sc["name"], sc["final_start"], sc["final_end"]
        rule = exp.get(name, {})
        present = rule.get("present", [])
        absent = rule.get("absent", [])
        frames = []
        t = s + 0.2
        while t < e - 0.1:
            p = os.path.join(args.tmp, f"{name}-{t:.2f}.png")
            subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", f"{t:.2f}", "-i", args.video,
                            "-frames:v", "1", p], check=True)
            frames.append((round(t, 2), ocr(p)))
            t += args.every
        text = " ".join(txt for _, txt in frames)
        got = {title: [t for t, txt in frames if seen(title, txt)] for title in present + absent}
        rec = {"name": name, "start": s, "end": e,
               "present": {k: got[k] for k in present},
               "absent": {k: got[k] for k in absent}}
        out["scenes"].append(rec)
        for title in present:
            if not got[title]:
                out["ok"] = False
                out["problems"].append(f"{name}: expected to see '{title}' but never read it")
        for title in absent:
            if got[title]:
                out["ok"] = False
                out["problems"].append(f"{name}: '{title}' should be gone but was read at {got[title][0]}s")
        print(f"  {name:14s} frames={len(frames)} present={sum(1 for k in present if got[k])}/{len(present)} "
              f"absent_ok={sum(1 for k in absent if not got[k])}/{len(absent)}")

    json.dump(out, open(args.report, "w", encoding="utf-8"), indent=2, ensure_ascii=False)
    print("problems:" if out["problems"] else "problems: none")
    for p in out["problems"]:
        print("  -", p)
    sys.exit(0 if out["ok"] else 1)


if __name__ == "__main__":
    main()
