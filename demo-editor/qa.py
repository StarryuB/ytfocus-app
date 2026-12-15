#!/usr/bin/env python3
"""Frame QA for the demo video: find frames that would embarrass the demo.

Defects (these make the report fail):
  black     a black or near-black stretch
  white     a white / blown-out stretch, e.g. a page that failed to load
  blur      a stretch with no readable edges
  flat      a page with no tonal range at all (empty render)
  repeat    a scene that looks the same as the one before it (a cut in the wrong place)

Notes (informational): static stretches, and per-scene sharpness.

  qa.py --video out/demo-final.mp4 --timeline out/demo-final.mp4.json \
        --report out/demo-final.qa.json --sheet out/demo-final.flags.png \
        --scenes-sheet out/demo-final.scenes.png
"""
import argparse, json, os, re, subprocess, sys
import numpy as np

WHITE_YAVG = 228      # yuv420p is limited range: pure white lands at Y=235
WHITE_SPREAD = 14
BLACK_YAVG = 18
BLUR_RATIO = 0.35
BLUR_FLOOR = 4.0
STATIC_MIN = 1.5
REPEAT_CORR = 0.985


def run(cmd):
    return subprocess.run(cmd, capture_output=True, text=True)


def run_bytes(cmd):
    return subprocess.run(cmd, check=True, capture_output=True)


def vinfo(path):
    p = run(["ffprobe", "-v", "error", "-select_streams", "v:0", "-count_frames",
             "-show_entries", "stream=width,height,avg_frame_rate,nb_frames,nb_read_frames",
             "-show_entries", "format=duration,size", "-of", "json", path])
    j = json.loads(p.stdout)
    st = j["streams"][0]
    num, den = (st.get("avg_frame_rate") or "30/1").split("/")
    frames = int(st.get("nb_read_frames") or st.get("nb_frames") or 0)
    dur = float(j["format"]["duration"])
    return {"width": int(st["width"]), "height": int(st["height"]),
            "fps": float(num) / float(den or 1), "duration": dur,
            "size": int(j["format"]["size"]), "nb_frames": frames,
            "real_fps": round(frames / dur, 2) if dur else None}


def pairs(text, key_start, key_end, dur):
    starts = [float(m.group(1)) for m in re.finditer(key_start + r"[:=]\s*([0-9.]+)", text)]
    ends = [float(m.group(1)) for m in re.finditer(key_end + r"[:=]\s*([0-9.]+)", text)]
    return [[round(s, 2), round(min(ends[i] if i < len(ends) else dur, dur), 2)] for i, s in enumerate(starts)]


def stats_pass(video, tmp):
    """Per-frame luma stats, plus blackdetect and freezedetect intervals."""
    meta = os.path.join(tmp, "signalstats.txt")
    p = run(["ffmpeg", "-v", "info", "-i", video, "-an", "-vf",
             f"blackdetect=d=0.12:pic_th=0.98:pix_th=0.10,freezedetect=n=0.0005:d=1.0,"
             f"signalstats,metadata=print:file={meta}", "-f", "null", "-"])
    log = p.stderr
    yavg, ymin, ymax, times = [], [], [], []
    if os.path.exists(meta):
        cur = None
        with open(meta, encoding="utf-8", errors="replace") as f:
            for line in f:
                m = re.search(r"pts_time:([0-9.]+)", line)
                if m:
                    cur = float(m.group(1)); continue
                for key, bucket in (("YAVG", yavg), ("YMIN", ymin), ("YMAX", ymax)):
                    mm = re.search(r"lavfi\.signalstats\." + key + r"=([0-9.]+)", line)
                    if mm:
                        if key == "YAVG":
                            times.append(cur)
                        bucket.append(float(mm.group(1)))
    n = min(len(times), len(yavg), len(ymin), len(ymax))
    return {"times": times[:n], "yavg": yavg[:n], "ymin": ymin[:n], "ymax": ymax[:n],
            "black": pairs(log, "black_start", "black_end", 1e9),
            "static": pairs(log, "freeze_start", "freeze_end", 1e9)}


def blur_pass(video, tmp):
    meta = os.path.join(tmp, "blur.txt")
    run(["ffmpeg", "-v", "info", "-i", video, "-an", "-vf",
         f"blurdetect=low=0.1:high=0.5,metadata=print:file={meta}", "-f", "null", "-"])
    vals, times, cur = [], [], None
    if os.path.exists(meta):
        with open(meta, encoding="utf-8", errors="replace") as f:
            for line in f:
                m = re.search(r"pts_time:([0-9.]+)", line)
                if m:
                    cur = float(m.group(1)); continue
                mm = re.search(r"lavfi\.blur=([0-9.]+)", line)
                if mm:
                    times.append(cur); vals.append(float(mm.group(1)))
    return {"times": times, "blur": vals}


def sample_pass(video, tmp, fps=2.0, w=180, h=320):
    """Laplacian variance per sampled frame: the sharpness signal that does not lie."""
    p = run_bytes(["ffmpeg", "-v", "error", "-i", video, "-an", "-vf",
                   f"fps={fps},scale={w}:{h},format=gray", "-f", "rawvideo", "-pix_fmt", "gray", "-"])
    buf = np.frombuffer(p.stdout, dtype=np.uint8)
    n = buf.size // (w * h)
    fr = buf[: n * w * h].reshape(n, h, w).astype(np.float32)
    lap = np.zeros(n); spread = np.zeros(n); mean = np.zeros(n)
    for i in range(n):
        f = fr[i]
        c = (np.roll(f, 1, 0) + np.roll(f, -1, 0) + np.roll(f, 1, 1) + np.roll(f, -1, 1) - 4 * f)[1:-1, 1:-1]
        lap[i] = c.var()
        spread[i] = f.max() - f.min()
        mean[i] = f.mean()
    return {"times": [i / fps for i in range(n)], "lapvar": lap, "spread": spread,
            "mean": mean, "frames": fr}


def zscore(x):
    m = x.mean(axis=(-1, -2), keepdims=True)
    sd = x.std(axis=(-1, -2), keepdims=True) + 1e-3
    return (x - m) / sd


def laplacian(x):
    c = (np.roll(x, 1, -2) + np.roll(x, -1, -2) + np.roll(x, 1, -1) + np.roll(x, -1, -1) - 4 * x)
    return c[..., 1:-1, 1:-1]


def corr(a, b):
    a = a.ravel(); b = b.ravel()
    a = (a - a.mean()) / (a.std() + 1e-6); b = (b - b.mean()) / (b.std() + 1e-6)
    return float((a * b).mean())


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--video", required=True)
    ap.add_argument("--timeline", default=None)
    ap.add_argument("--report", required=True)
    ap.add_argument("--sheet", default=None)
    ap.add_argument("--scenes-sheet", default=None)
    ap.add_argument("--tmp", default="/tmp/qa")
    args = ap.parse_args()
    os.makedirs(args.tmp, exist_ok=True)
    info = vinfo(args.video); dur = info["duration"]
    print(f"qa: {args.video} {info['width']}x{info['height']} {dur:.2f}s {info['size']/1e6:.2f}MB "
          f"frames={info['nb_frames']} real_fps={info['real_fps']}")

    st = stats_pass(args.video, args.tmp)
    bl = blur_pass(args.video, args.tmp)
    sp = sample_pass(args.video, args.tmp)
    lap, spread, mean, times = sp["lapvar"], sp["spread"], sp["mean"], np.array(sp["times"])

    flags, notes = [], []

    def add(start, end, reason):
        flags.append({"start": round(start, 2), "end": round(end, 2), "reason": reason})

    for s, e in st["black"]:
        if e - s >= 0.12:
            add(s, min(e, dur), "black")

    # white / blown-out, sustained
    run_start, prev = None, None
    for t, a, lo, hi in zip(st["times"], st["yavg"], st["ymin"], st["ymax"]):
        white = a >= WHITE_YAVG and (hi - lo) <= WHITE_SPREAD
        if white and run_start is None:
            run_start = t
        elif not white and run_start is not None:
            if t - run_start >= 0.25:
                add(run_start, t, "white")
            run_start = None
        prev = t
    if run_start is not None and dur - run_start >= 0.25:
        add(run_start, dur, "white")

    def in_flag(t, kind):
        return any(f["reason"] == kind and f["start"] - 0.3 <= t <= f["end"] + 0.3 for f in flags)

    # blur: sharpness far below the clip's own median, ignoring white/black frames
    med = float(np.median(lap)) if lap.size else 0.0
    thr = max(med * BLUR_RATIO, BLUR_FLOOR)
    run_start = None
    for t, v in zip(times, lap):
        skip = in_flag(t, "white") or in_flag(t, "black") or mean[list(times).index(t)] > 200
        bad = v < thr and med > 20 and not skip
        if bad and run_start is None:
            run_start = t
        elif not bad and run_start is not None:
            if t - run_start >= 0.4:
                add(run_start, t, f"blur(lapvar<{thr:.0f})")
            run_start = None
    if run_start is not None and dur - run_start >= 0.4:
        add(run_start, dur, f"blur(lapvar<{thr:.0f})")

    # flat pages: no tonal range, neither white nor black
    run_start = None
    for t, s, a in zip(times, spread, mean):
        flat = s < 18 and 20 < a < 225
        if flat and run_start is None:
            run_start = t
        elif not flat and run_start is not None:
            if t - run_start >= 0.5:
                add(run_start, t, "flat(no contrast)")
            run_start = None

    flags.sort(key=lambda f: f["start"])
    merged = []
    for f in flags:
        if merged and f["start"] <= merged[-1]["end"] + 0.2 and f["reason"] == merged[-1]["reason"]:
            merged[-1]["end"] = max(merged[-1]["end"], f["end"])
        else:
            merged.append(dict(f))
    flags = merged

    still_spans = []
    if args.timeline and os.path.exists(args.timeline):
        _tl = json.load(open(args.timeline, encoding="utf-8"))
        still_spans = [(x["final_start"], x["final_end"]) for x in _tl.get("scenes", [])
                       if x.get("kind") == "still"]
    for s, e in st["static"]:
        if any(s < se and e > ss for ss, se in still_spans):
            continue      # a held app screenshot is meant to be still
        if e - s >= STATIC_MIN:
            notes.append({"start": round(s, 2), "end": round(e, 2), "note": "static screen"})

    # per-scene rollup and the "same screen twice in a row" check
    scenes = []
    timeline = None
    if args.timeline and os.path.exists(args.timeline):
        timeline = json.load(open(args.timeline, encoding="utf-8"))
        prev_sig = None
        prev_kind = None
        for sc in timeline.get("scenes", []):
            s, e = sc["final_start"], sc["final_end"]
            idx = [i for i, t in enumerate(times) if s <= t < e]
            sig = None
            if idx:
                mid = sp["frames"][idx[len(idx) // 2]]
                sig = zscore(laplacian(mid))
                lap_med = float(np.median([lap[i] for i in idx]))
            else:
                lap_med = None
            kind = sc.get("kind", "clip")
            # two app screens differ by one word; comparing them as "repeats" would
            # always fire, so the check only runs between moving scenes
            rep = corr(sig, prev_sig) if (sig is not None and prev_sig is not None
                                          and kind == "clip" and prev_kind == "clip") else None
            if rep is not None and rep >= REPEAT_CORR:
                add(s, min(s + 1.0, e), f"repeat(previous scene, corr={rep:.3f})")
            prev_sig = sig
            prev_kind = kind
            scenes.append({"name": sc["name"], "kind": kind, "label": sc.get("label", ""), "start": s, "end": e,
                           "duration": round(e - s, 2),
                           "lapvar_median": round(lap_med, 1) if lap_med is not None else None,
                           "corr_with_previous": round(rep, 3) if rep is not None else None,
                           "flags": [f for f in flags if f["end"] > s and f["start"] < e]})

    report = {"video": os.path.abspath(args.video), "info": info,
              "median_lapvar": round(med, 1), "blur_threshold": round(thr, 1),
              "flags": flags, "notes": notes, "scenes": scenes,
              "ok": len(flags) == 0}
    with open(args.report, "w", encoding="utf-8") as f:
        json.dump(report, f, indent=2, ensure_ascii=False)

    print(f"defects: {len(flags)}")
    for f in flags:
        print(f"  {f['start']:6.2f}-{f['end']:6.2f}  {f['reason']}")
    for sc in scenes:
        print(f"  scene {sc['name']:16s} {sc['start']:6.2f}-{sc['end']:6.2f} "
              f"lapvar={sc['lapvar_median']} repeat_corr={sc['corr_with_previous']} flags={len(sc['flags'])}")
    print(f"notes: {len(notes)} (static stretches >= {STATIC_MIN}s)")

    def sheet(items, out, cols=4):
        from PIL import Image, ImageDraw
        shots = []
        for i, (t, label) in enumerate(items[:8]):
            p = os.path.join(args.tmp, f"sheet-{i}.png")
            run(["ffmpeg", "-v", "error", "-y", "-ss", f"{t:.2f}", "-i", args.video,
                 "-frames:v", "1", "-vf", "scale=360:640", p])
            if os.path.exists(p):
                shots.append((p, label))
        if not shots:
            return
        rows = (len(shots) + cols - 1) // cols
        im = Image.new("RGB", (cols * 360, rows * 660), (20, 20, 20))
        d = ImageDraw.Draw(im)
        for i, (p, label) in enumerate(shots):
            x, y = (i % cols) * 360, (i // cols) * 660
            im.paste(Image.open(p).convert("RGB"), (x, y))
            d.text((x + 6, y + 642), label[:44], fill=(255, 220, 0))
        im.save(out)
        print(f"sheet -> {out}")

    if args.sheet and flags:
        sheet([((f["start"] + f["end"]) / 2, f"{f['start']:.1f}s {f['reason']}") for f in flags], args.sheet)
    if args.scenes_sheet and scenes:
        sheet([(sc["start"] + 0.4, f"{sc['name']} {sc['label']}") for sc in scenes], args.scenes_sheet)


if __name__ == "__main__":
    main()
