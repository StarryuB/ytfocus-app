#!/usr/bin/env python3
"""Cut, order and encode the YTFocus demo from raw emulator recordings.

Nothing here invents footage: every cut boundary comes from a marker screenshot
that the recording run captured at that moment, located inside the raw video by
frame matching. Scenes are then joined in the order given by the plan, and the
result is encoded to 720x1280 under a size budget.

  edit.py --raw out/demo-raw.mp4 --shots out --plan plan.demo.json \
          --out out/demo-final.mp4 --budget-mb 14

Writes <out>.json with the resolved timeline and exits non-zero on any scene
that cannot be grounded in the footage.
"""
import argparse, json, os, re, subprocess, sys, tempfile, shutil
import numpy as np

MATCH_FPS = 8
MATCH_SIZE = (96, 170)          # (w, h) small grayscale for frame matching
TOP_MASK = 0.09                 # status-bar clock changes between shot and frame
BOTTOM_MASK = 0.05


def run(cmd, **kw):
    return subprocess.run(cmd, check=True, capture_output=True, text=True, **kw)


def run_bytes(cmd):
    return subprocess.run(cmd, check=True, capture_output=True)


def probe(path):
    out = run(["ffprobe", "-v", "error", "-select_streams", "v:0",
               "-show_entries", "stream=width,height,r_frame_rate,avg_frame_rate",
               "-show_entries", "format=duration,size", "-of", "json", path]).stdout
    j = json.loads(out)
    st = j["streams"][0]
    num, den = st["avg_frame_rate"].split("/") if st.get("avg_frame_rate") not in (None, "0/0") else st["r_frame_rate"].split("/")
    fps = float(num) / float(den) if float(den) else 30.0
    return {"width": int(st["width"]), "height": int(st["height"]), "fps": fps,
            "duration": float(j["format"]["duration"]), "size": int(j["format"]["size"])}


def gray_frames(path, fps=MATCH_FPS, size=MATCH_SIZE):
    """Decode the whole video to a tiny grayscale numpy array [n, h, w]."""
    w, h = size
    p = run_bytes(["ffmpeg", "-v", "error", "-i", path, "-vf",
                   f"fps={fps},scale={w}:{h},format=gray", "-f", "rawvideo",
                   "-pix_fmt", "gray", "-"])
    buf = np.frombuffer(p.stdout, dtype=np.uint8)
    n = buf.size // (w * h)
    if n == 0:
        raise SystemExit(f"no frames decoded from {path}")
    return buf[: n * w * h].reshape(n, h, w).astype(np.float32)


def load_marker(path, size=MATCH_SIZE):
    from PIL import Image
    im = Image.open(path).convert("L").resize(size, Image.BILINEAR)
    return np.asarray(im, dtype=np.float32)


def laplacian(x):
    """High-pass: text and layout edges survive, flat dark areas stop dominating."""
    c = (np.roll(x, 1, -2) + np.roll(x, -1, -2) + np.roll(x, 1, -1) + np.roll(x, -1, -1) - 4 * x)
    return c[..., 1:-1, 1:-1]


def zscore(x):
    m = x.mean(axis=(-1, -2), keepdims=True)
    sd = x.std(axis=(-1, -2), keepdims=True) + 1e-3
    return (x - m) / sd


def correlate(a, stack):
    """Pearson correlation of one image against every frame in the stack."""
    a = a.ravel()
    a = (a - a.mean()) / (a.std() + 1e-6)
    b = stack.reshape(stack.shape[0], -1)
    b = (b - b.mean(1, keepdims=True)) / (b.std(1, keepdims=True) + 1e-6)
    return (b @ a) / a.size


def match_marker(marker, frames_z, frames_raw_z, mask, t_min=0.0, min_gap=0.2):
    """Best frame at or after t_min for this marker, plus how much it stands out.

    Screens are matched on their Laplacian: two dark pages with the same card
    grid differ in where the text sits, and the high-pass keeps exactly that.
    """
    first = int((t_min + min_gap) * MATCH_FPS)
    if first >= len(frames_z):
        return None
    score = correlate(zscore(laplacian(marker)), frames_z[first:])
    peak = float(score.max())
    # A static screen repeats inside its own window (and the same page can appear
    # twice in a run), so take the EARLIEST frame within a hair of the peak: with
    # the chronological cursor that is the first time this screen really showed up.
    near = np.flatnonzero(score >= peak - 0.01)
    best = int(near[0]) + first
    # how long that exact screen stays up: the contiguous near-peak run. A static
    # screen matches a whole stretch of frames, a scrolling page only a frame or two.
    run_end = best
    while run_end + 1 - first < len(score) and score[run_end + 1 - first] >= peak - 0.01:
        run_end += 1
    med = float(np.median(score))
    # a different moment, not the same static screen, for the confidence line
    far = [(float(score[i - first]), i) for i in range(first, len(frames_z)) if abs(i - best) > MATCH_FPS * 2]
    second = max(far)[0] if far else med
    pix = float(np.abs(frames_raw_z[best] - zscore(marker)).mean())
    return best, run_end, peak, med, second, pix


def norm_text(s):
    return re.sub(r"[^a-z0-9 ]+", " ", s.lower()).split()


def text_has(text, phrase):
    """Is this phrase on the screen? Long titles match on words (OCR drops some),
    short labels like 'Filter is on' must appear whole, or on/off would collide."""
    have = norm_text(text)
    want = norm_text(phrase)
    long_want = [w for w in want if len(w) >= 4]
    if len(long_want) >= 2:
        hits = sum(1 for w in long_want if w in have)
        return hits >= max(2, int(len(long_want) * 0.6))
    return " ".join(want) in " ".join(have)


def ocr(path):
    """Tesseract on a 2x upscale: a 540x960 capture reads as noise at 1x, and reads
    cleanly once doubled, which is what the recording lane is moving to."""
    try:
        from PIL import Image
        im = Image.open(path).convert("L")
        if im.height < 1100:
            im = im.resize((im.width * 2, im.height * 2), Image.LANCZOS)
            tmp = os.path.join(tempfile.gettempdir(), "ocr-" + os.path.basename(path))
            im.save(tmp)
            path = tmp
        p = subprocess.run(["tesseract", path, "stdout", "--psm", "6"],
                           capture_output=True, text=True)
        return p.stdout if p.returncode == 0 else ""
    except FileNotFoundError:
        return None


def check_marker_content(marks, shots_dir, rules, aliases, enabled=True):
    """Read each marker screenshot and check it shows what the plan says it must.

    This is what catches a recording where the screen never changed: both Shorts
    markers would read the same title, and the cut is refused before encoding.
    """
    if not rules:
        return
    if not enabled:
        print("  marker content check skipped (--no-marker-ocr)")
        return
    problems = []
    for name, rule in rules.items():
        actual = aliases.get(name, name)
        path = os.path.join(shots_dir, actual + ".png")
        if not os.path.exists(path):
            raise SystemExit(f"marker rule names '{name}' but there is no screenshot {actual}.png "
                             f"in {shots_dir}; a rule that cannot run must not pass silently")
        text = ocr(path)
        if text is None:
            print("  marker content check skipped: tesseract not installed")
            return
        for phrase in rule.get("must_show", []):
            ok = text_has(text, phrase)
            print(f"  check {name:22s} must show '{phrase[:44]}' -> {'yes' if ok else 'NO'}")
            if not ok:
                problems.append(f"{name} should show '{phrase}' but the screenshot reads: {text.strip()[:160]!r}")
        for phrase in rule.get("must_not_show", []):
            ok = not text_has(text, phrase)
            print(f"  check {name:22s} must not show '{phrase[:40]}' -> {'ok' if ok else 'VIOLATED'}")
            if not ok:
                problems.append(f"{name} should not show '{phrase}' but it does")
        if name in marks:
            marks[name]["ocr_checked"] = True
    if problems:
        raise SystemExit("marker content check failed:\n  - " + "\n  - ".join(problems))


def first_content_time(path, fps=5.0, size=(64, 114)):
    """Time of the first frame that is not a blank page. Playwright's recorder starts
    on about:blank, so every clip begins with a second or two of nothing."""
    w, h = size
    p = run_bytes(["ffmpeg", "-v", "error", "-i", path, "-vf",
                   f"fps={fps},scale={w}:{h},format=gray", "-f", "rawvideo", "-pix_fmt", "gray", "-"])
    buf = np.frombuffer(p.stdout, dtype=np.uint8)
    n = buf.size // (w * h)
    if n == 0:
        return 0.0
    fr = buf[: n * w * h].reshape(n, h, w).astype(np.float32)
    for i in range(n):
        f = fr[i]
        if f.std() > 6 and 8 < f.mean() < 248:
            return max(0.0, i / fps - 0.1)
    return 0.0


def still_path(sc, shots):
    """A still's file: a path relative to the checkout, or a name inside --shots."""
    img = sc["image"]
    return img if os.path.exists(img) else os.path.join(shots, img)


CONTENT_POINTS = (0.02, 0.1, 0.25, 0.4, 0.55, 0.7, 0.85, 0.98)


def scene_frames(sc, work, shots, points=CONTENT_POINTS):
    """Frames from the start, middle and end of a scene, for reading its content."""
    if sc.get("kind") == "still":
        return [still_path(sc, shots)] * len(points)
    if sc.get("kind") == "card":
        return []
    src = sc.get("clip_path")
    if not src:
        return []
    out = []
    for i, p in enumerate(points):
        t = sc.get("clip_time", 0.0) + sc["duration"] * p
        # never ask for a frame past the end: 0.98 of a short clip can overshoot
        t = min(t, sc.get("clip_time", 0.0) + max(sc["duration"] - 0.15, 0.0))
        path = os.path.join(work, f"check-{sc['name']}-{i}.png")
        subprocess.run(["ffmpeg", "-v", "error", "-y", "-ss", f"{t:.2f}", "-i", src,
                        "-frames:v", "1", path], check=True, capture_output=True)
        out.append(path)
    return out


def check_scene_content(resolved, plan, work, shots, enabled=True, strict=False):
    """Scene-level check, read from the scene's own footage.

    must_show      the phrase appears in at least one sampled frame
    must_not_show  the phrase appears in none of them
    must_start_with / must_end_with  the phrase is on the first / last frame

    'Shorts on: A -> D' is exactly this: A at the start, D at the end, and B and C
    never - which a single middle frame could not express.
    """
    if not enabled:
        return
    problems = []
    for sc in resolved:
        rule = next((x for x in plan["scenes"] if x["name"] == sc["name"]), {})
        show = rule.get("must_show", [])
        hide = rule.get("must_not_show", [])
        first = rule.get("must_start_with", [])
        last = rule.get("must_end_with", [])
        if not (show or hide or first or last):
            continue
        frames = scene_frames(sc, work, shots)
        pairs_ = [(f, ocr(f)) for f in frames]
        readable = [t for f, t in pairs_ if t is not None]
        if not readable:
            print(f"  scene content check skipped for {sc['name']}: no readable frame")
            continue
        texts = readable
        joined = " ".join(texts)
        for phrase in show:
            ok = any(text_has(t, phrase) for t in texts)
            print(f"  check {sc['name']:18s} shows '{phrase[:38]}' -> {'yes' if ok else 'NO'}")
            if not ok:
                problems.append(f"{sc['name']} should show '{phrase}' but reads: {joined.strip()[:150]!r}")
        for phrase in hide:
            ok = not any(text_has(t, phrase) for t in texts)
            print(f"  check {sc['name']:18s} hides '{phrase[:38]}' -> {'ok' if ok else 'VIOLATED'}")
            if not ok:
                problems.append(f"{sc['name']} should not show '{phrase}' but it does")
        for phrase in first:
            ok = text_has(texts[0], phrase)
            print(f"  check {sc['name']:18s} starts with '{phrase[:32]}' -> {'yes' if ok else 'NO'}")
            if not ok:
                problems.append(f"{sc['name']} should start on '{phrase}' but reads: {texts[0].strip()[:150]!r}")
        for phrase in last:
            ok = text_has(texts[-1], phrase)
            print(f"  check {sc['name']:18s} ends with '{phrase[:32]}' -> {'yes' if ok else 'NO'}")
            if not ok:
                problems.append(f"{sc['name']} should end on '{phrase}' but reads: {texts[-1].strip()[:150]!r}")
    if problems:
        if strict:
            raise SystemExit("scene content check failed:\n  - " + "\n  - ".join(problems))
        print("  CONTENT CHECK FAILED (not fatal; the report carries it):")
        for p in problems:
            print("   - " + p)
    return problems


def build_mask(h):
    m = np.ones((h, 1), dtype=np.float32)
    m[: int(h * TOP_MASK)] = 0.0
    m[h - int(h * BOTTOM_MASK):] = 0.0
    return m


def cut_segment(raw, start, dur, out, size=(720, 1280), fps=30, crf=16):
    w, h = size
    run(["ffmpeg", "-v", "error", "-y", "-ss", f"{start:.3f}", "-i", raw, "-t", f"{dur:.3f}",
         "-an", "-vf",
         f"scale={w}:{h}:force_original_aspect_ratio=decrease,"
         f"pad={w}:{h}:(ow-iw)/2:(oh-ih)/2,setsar=1,fps={fps},format=yuv420p",
         "-c:v", "libx264", "-crf", str(crf), "-preset", "veryfast", "-g", "60", out])


def still_segment(image, dur, out, size=(720, 1280), fps=30, crf=16):
    """Hold a real screenshot for `dur` seconds. The app screens come from the
    emulator as stills, so this is how they join the footage: no motion invented."""
    w, h = size
    run(["ffmpeg", "-v", "error", "-y", "-loop", "1", "-i", image, "-t", f"{dur:.3f}",
         "-an", "-vf",
         f"scale={w}:{h}:force_original_aspect_ratio=decrease,"
         f"pad={w}:{h}:(ow-iw)/2:(oh-ih)/2,setsar=1,fps={fps},format=yuv420p",
         "-c:v", "libx264", "-crf", str(crf), "-preset", "veryfast", "-g", "60", out])


def card_segment(lines, dur, out, size=(720, 1280), fps=30, bg="0x101010", fg="white", fontsize=38):
    """A plain text card, only used when the plan asks for one (the demo itself is
    built from real footage; a card says what the filter does, it shows nothing)."""
    w, h = size
    font = "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"
    # wrap to the frame width and shrink until it fits: a card that runs off the
    # edge is worse than no card
    from PIL import ImageFont
    margin = 56
    while fontsize > 20:
        fnt = ImageFont.truetype(font, fontsize)
        wrapped, ok = [], True
        for line in lines:
            if not line.strip():
                wrapped.append("")
                continue
            cur = ""
            for word in line.split():
                trial = (cur + " " + word).strip()
                if fnt.getlength(trial) <= w - 2 * margin:
                    cur = trial
                else:
                    if not cur:
                        ok = False; break
                    wrapped.append(cur); cur = word
            if not ok:
                break
            if cur:
                wrapped.append(cur)
        total_h = len(wrapped) * int(fontsize * 1.35)
        if ok and total_h <= h - 2 * margin:
            break
        fontsize -= 3
    lines = wrapped
    txt = os.path.join(tempfile.gettempdir(), "card.txt")
    with open(txt, "w", encoding="utf-8") as f:
        f.write("\n".join(lines))
    draw = (f"drawtext=fontfile={font}:textfile={txt}:fontcolor={fg}:fontsize={fontsize}"
            f":line_spacing=16:x=(w-text_w)/2:y=(h-text_h)/2")
    run(["ffmpeg", "-v", "error", "-y", "-f", "lavfi",
         "-i", f"color=c={bg}:s={w}x{h}:d={dur:.3f}:r={fps}",
         "-vf", f"{draw},format=yuv420p", "-an",
         "-c:v", "libx264", "-crf", "18", "-preset", "veryfast", "-g", "60", out])


def concat(segments, out):
    lst = out + ".txt"
    with open(lst, "w") as f:
        for s in segments:
            f.write(f"file '{os.path.abspath(s)}'\n")
    run(["ffmpeg", "-v", "error", "-y", "-f", "concat", "-safe", "0", "-i", lst,
         "-c", "copy", out])


def encode_budget(src, out, budget_bytes, fps, size=(720, 1280), tries=4):
    """Two-pass encode; shrink the target bitrate until the file fits."""
    dur = probe(src)["duration"]
    target = int(budget_bytes * 8 / max(dur, 0.1) * 0.96)
    logdir = tempfile.mkdtemp(prefix="x264pass-")
    try:
        for attempt in range(tries):
            vf = (f"scale={size[0]}:{size[1]}:force_original_aspect_ratio=decrease,"
                  f"pad={size[0]}:{size[1]}:(ow-iw)/2:(oh-ih)/2,setsar=1,fps={fps},format=yuv420p")
            common = ["ffmpeg", "-v", "error", "-y", "-i", src, "-an", "-vf", vf,
                      "-c:v", "libx264", "-b:v", str(target), "-maxrate", str(int(target * 1.35)),
                      "-bufsize", str(int(target * 2)), "-profile:v", "high", "-level", "4.0",
                      "-g", str(fps * 2), "-preset", "medium"]
            run(common + ["-pass", "1", "-passlogfile", f"{logdir}/p", "-f", "mp4", "/dev/null"])
            run(common + ["-pass", "2", "-passlogfile", f"{logdir}/p",
                          "-movflags", "+faststart", out])
            got = os.path.getsize(out)
            if got <= budget_bytes:
                return {"attempts": attempt + 1, "bytes": got,
                        "kbps": round(target / 1000, 1), "duration": dur}
            target = int(target * (budget_bytes / got) * 0.94)
            print(f"  over budget ({got} > {budget_bytes}); retry at {target//1000} kbps", file=sys.stderr)
        raise SystemExit(f"could not fit {budget_bytes} bytes in {tries} attempts")
    finally:
        shutil.rmtree(logdir, ignore_errors=True)


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--raw", required=True, action="append",
                    help="raw screenrecord mp4; repeat for several clips, in capture order")
    ap.add_argument("--shots", required=True, help="directory of marker screenshots")
    ap.add_argument("--plan", required=True, help="scene plan json")
    ap.add_argument("--out", required=True)
    ap.add_argument("--budget-mb", type=float, default=14.0)
    ap.add_argument("--work", default=None)
    ap.add_argument("--fps", type=int, default=30)
    ap.add_argument("--size", default="720x1280")
    ap.add_argument("--strict-content", action="store_true",
                    help="refuse to encode when a scene does not show what its plan says")
    ap.add_argument("--no-marker-ocr", action="store_true",
                    help="skip reading the marker screenshots (they are checked by default)")
    ap.add_argument("--dry-run", action="store_true",
                    help="only locate the markers and print the resolved scenes; cut nothing")
    args = ap.parse_args()

    w, h = (int(x) for x in args.size.lower().split("x"))
    work = args.work or tempfile.mkdtemp(prefix="edit-")
    os.makedirs(work, exist_ok=True)
    os.makedirs(os.path.dirname(os.path.abspath(args.out)) or ".", exist_ok=True)

    plan = json.load(open(args.plan, encoding="utf-8"))
    aliases = {k: v for k, v in plan.get("aliases", {}).items()}
    if aliases:
        print(f"aliases: {aliases}")
    infos = [probe(r) for r in args.raw]
    for r, info in zip(args.raw, infos):
        print(f"raw: {r} {info['width']}x{info['height']} {info['fps']:.2f}fps "
              f"{info['duration']:.1f}s {info['size']/1e6:.1f}MB")
    if len({(i["width"], i["height"]) for i in infos}) > 1:
        raise SystemExit("raw clips have different sizes; they must come from the same capture setup")

    # one timeline across all clips, so a run split into several files still works
    parts, offsets = [], []
    acc = 0.0
    for r in args.raw:
        fr = gray_frames(r)
        offsets.append(acc)
        acc += len(fr) / MATCH_FPS
        parts.append(fr)
    frames = np.concatenate(parts, axis=0) if len(parts) > 1 else parts[0]
    frames_z = zscore(laplacian(frames))
    frames_raw_z = zscore(frames)
    mask = build_mask(MATCH_SIZE[1])
    print(f"decoded {len(frames)} match frames ({len(frames)/MATCH_FPS:.1f}s)"
          + (f" from {len(parts)} clips" if len(parts) > 1 else ""))

    def where(t):
        """Global timeline time -> (clip path, time inside that clip)."""
        i = 0
        for k, off in enumerate(offsets):
            if t >= off - 1e-6:
                i = k
        return args.raw[i], max(0.0, t - offsets[i])

    # 1. locate every marker screenshot inside the raw video.
    #    The raw is one continuous capture of one run, so markers resolve in plan
    #    order and each search starts after the previous marker: that is what tells
    #    the second "Shorts, short A" screenshot apart from the first one.
    marks = {}
    cursor = 0.0
    shots = sorted(os.listdir(args.shots))
    for scene in plan["scenes"]:
        if scene.get("kind") in ("still", "card") or scene.get("file"):
            continue
        for key in ("from", "to"):
            name = scene.get(key)
            if name and name not in marks:
                actual = aliases.get(name, name)
                cand = [s for s in shots if s == actual + ".png" or s == actual]
                if not cand:
                    raise SystemExit(f"marker screenshot '{actual}' (for '{name}') not found in {args.shots}; "
                                     f"have: {', '.join(shots[:40])}")
                got = match_marker(load_marker(os.path.join(args.shots, cand[0])), frames_z, frames_raw_z, mask, t_min=cursor)
                if got is None:
                    raise SystemExit(f"marker '{name}': raw ends before the marker's expected position ({cursor:.1f}s)")
                idx, run_end, peak, med, second, pix = got
                t = idx / MATCH_FPS
                up = (run_end - idx) / MATCH_FPS
                repeats = peak >= 0.9 and (peak - med) < 0.15
                confident = peak >= 0.5 and ((peak - med) >= 0.15 or peak >= 0.9)
                marks[name] = {"t": round(t, 3), "up_for": round(up, 2), "corr": round(peak, 3),
                               "median": round(med, 3), "repeat": round(second, 3),
                               "pixel_diff": round(pix, 3), "confident": bool(confident)}
                print(f"  marker {name:26s} -> {t:7.2f}s  corr={peak:5.3f} median={med:5.3f} "
                      f"up_for={up:4.1f}s pix={pix:4.2f}"
                      + ("" if confident else "   <-- WEAK")
                      + ("   (same screen repeats in this run; resolved by plan order)" if repeats else ""))
                if not confident:
                    print(f"    WARNING: marker '{name}' matched weakly; check that screenshot", file=sys.stderr)
                cursor = t + 0.05
            elif name:
                cursor = max(cursor, marks[name]["t"] + 0.05)
        for key in ("from_time", "to_time"):
            if key in scene:
                cursor = max(cursor, float(scene[key]) + 0.05)

    # 1b. read the marker screenshots: each one must show what the plan says
    check_marker_content(marks, args.shots, plan.get("markers", {}), aliases,
                         enabled=not args.no_marker_ocr)

    # 2. resolve scenes to absolute times, validate them
    resolved = []
    for i, scene in enumerate(plan["scenes"]):
        name = scene["name"]
        hold = float(scene.get("hold", 0.5))
        if scene.get("kind") == "card":
            dur = float(scene.get("hold", 3.0))
            resolved.append({"name": name, "kind": "card", "lines": scene.get("text", []),
                             "duration": round(dur, 3), "label": scene.get("label", "")})
            print(f"  scene {name:22s} card  {len(scene.get('text', []))} lines, {dur:4.1f}s  {scene.get('label','')}")
            continue
        if scene.get("file"):
            # one clip per beat: the browser capture may hand over a file per scene
            base = os.path.basename(scene["file"])
            match = [r for r in args.raw if os.path.basename(r) == base]
            if not match:
                raise SystemExit(f"scene {name}: clip '{base}' is not among the --raw files "
                                 f"({', '.join(os.path.basename(r) for r in args.raw)})")
            so = float(scene.get("start_off", 0.0)); eo = float(scene.get("end_off", 0.0))
            full = probe(match[0])["duration"]
            if scene.get("trim_blank"):
                blank = first_content_time(match[0])
                if blank and blank > so:
                    print(f"  {name}: skipping {blank:.2f}s of blank lead-in")
                    so = blank
            dur = full - so - eo
            if dur < float(scene.get("min", 1.0)):
                raise SystemExit(f"scene {name}: clip '{base}' is only {full:.2f}s long")
            resolved.append({"name": name, "kind": "clip_file", "clip": base, "clip_path": match[0],
                             "clip_time": round(so, 3), "duration": round(dur, 3),
                             "label": scene.get("label", "")})
            print(f"  scene {name:22s} clip  {base:28s} {so:5.2f}->{full-eo:5.2f} ({dur:5.2f}s)  {scene.get('label','')}")
            continue
        if scene.get("kind") == "still":
            image = scene["image"]
            actual = aliases.get(image, image)
            cand = []
            if "/" in actual and os.path.exists(actual):
                cand = [actual]                     # a path relative to the checkout
            else:
                cand = [s for s in shots if s == actual + ".png" or s == actual]
            if not cand:
                raise SystemExit(f"scene {name}: still image '{actual}' not found in {args.shots}; "
                                 f"have: {', '.join(sorted(shots)[:40])}")
            dur = float(scene.get("hold", 2.0))
            if dur < 0.5:
                raise SystemExit(f"scene {name}: a still held for {dur}s is too short")
            resolved.append({"name": name, "kind": "still", "image": cand[0],
                             "duration": round(dur, 3), "label": scene.get("label", "")})
            print(f"  scene {name:22s} still {cand[0]:28s} hold {dur:4.1f}s  {scene.get('label','')}")
            continue
        start = marks[scene["from"]]["t"] if "from" in scene else float(scene["from_time"])
        start += float(scene.get("start_off", 0.0))
        if "to" in scene:
            m = marks[scene["to"]]
            # a "to" marker means: this screen is reached here. Hold a beat on it,
            # never past the point where that screen leaves.
            end = m["t"] + min(hold, max(m.get("up_for", 0.0), 0.0))
        else:
            end = float(scene["to_time"])
        end += float(scene.get("end_off", 0.0))
        dur = end - start
        lo = float(scene.get("min", 1.2))
        hi = float(scene.get("max", 1e9))
        if dur < lo:
            raise SystemExit(f"scene {name}: {dur:.2f}s is shorter than min {lo}s (markers too close?)")
        if dur > hi:
            raise SystemExit(f"scene {name}: {dur:.2f}s exceeds max {hi}s")
        if resolved and resolved[-1].get("kind") != "still" and start < resolved[-1]["raw_end"] - 0.05:
            raise SystemExit(f"scene {name} starts at {start:.2f}s, before scene "
                             f"{resolved[-1]['name']} ends at {resolved[-1]['raw_end']:.2f}s "
                             f"(overlapping cuts); adjust hold/end_off/start_off")
        resolved.append({"name": name, "kind": "clip", "raw_start": round(start, 3),
                         "raw_end": round(end, 3), "duration": round(dur, 3),
                         "label": scene.get("label", "")})
        print(f"  scene {name:22s} {start:7.2f} -> {end:7.2f}  ({dur:5.2f}s)  {scene.get('label','')}")

    # 2b. read a frame of every beat that declares what it must show
    content_problems = check_scene_content(resolved, plan, work, args.shots,
                                           enabled=not args.no_marker_ocr,
                                           strict=args.strict_content) or []

    if args.dry_run:
        print("dry run: markers resolved, nothing cut")
        return

    # 3. cut every scene, then join in plan order
    segs = []
    for i, sc in enumerate(resolved):
        seg = os.path.join(work, f"seg-{i:02d}.mp4")
        if sc.get("kind") == "still":
            still_segment(still_path(sc, args.shots), sc["duration"], seg,
                          size=(w, h), fps=args.fps)
        elif sc.get("kind") == "card":
            card_segment(sc["lines"], sc["duration"], seg, size=(w, h), fps=args.fps)
        elif sc.get("kind") == "clip_file":
            cut_segment(sc["clip_path"], sc["clip_time"], sc["duration"], seg, size=(w, h), fps=args.fps)
        else:
            src, local = where(sc["raw_start"])
            sc["clip"] = os.path.basename(src)
            sc["clip_time"] = round(local, 3)
            cut_segment(src, local, sc["duration"], seg, size=(w, h), fps=args.fps)
        sc["segment"] = seg
        segs.append(seg)
    joined = os.path.join(work, "joined.mp4")
    concat(segs, joined)
    print(f"joined {len(segs)} scenes -> {probe(joined)['duration']:.2f}s")

    # 4. encode to the size budget
    stats = encode_budget(joined, args.out, int(args.budget_mb * 1024 * 1024), args.fps, size=(w, h))
    outinfo = probe(args.out)
    print(f"final: {args.out} {outinfo['width']}x{outinfo['height']} {outinfo['duration']:.2f}s "
          f"{outinfo['size']/1e6:.2f}MB @ {stats['kbps']}kbps (attempt {stats['attempts']})")

    # 5. absolute timeline of the final file, for the QA pass and the report
    t = 0.0
    for sc in resolved:
        sc["final_start"] = round(t, 3)
        sc["final_end"] = round(t + sc["duration"], 3)
        t += sc["duration"]
    report = {"raws": [os.path.abspath(r) for r in args.raw], "raw_info": infos,
              "content_problems": content_problems,
              "out": os.path.abspath(args.out),
              "out_info": outinfo, "encode": stats, "markers": marks,
              "budget_mb": args.budget_mb, "scenes": resolved}
    with open(args.out + ".json", "w", encoding="utf-8") as f:
        json.dump(report, f, indent=2, ensure_ascii=False)
    print(f"timeline -> {args.out}.json")


if __name__ == "__main__":
    main()
