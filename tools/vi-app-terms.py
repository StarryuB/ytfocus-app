#!/usr/bin/env python3
"""Sweep of the app's own Vietnamese strings (values-vi) for term, calque, punctuation, plural, unit and length rules. Standard library only.
Usage (repo root): python3 tools/vi-app-terms.py [--table|--wrong]
--wrong prints hard-rule breaks (bấm/nhấn/nhấp, app, relay, giết, ASCII ellipsis, straight quotes) and exits 1 if any; --table prints the rows of docs/vi-proposals.md section W."""
import re,sys,subprocess
def load(v):
    x=open(f"app/src/main/res/{v}/strings.xml",encoding="utf-8").read(); d={}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): d[m[1]]=m[2]
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for i in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m[2],re.S): d[f"{m[1]}#{i[1]}"]=i[2]
    return d
VI,EN=load("values-vi"),load("values")
def hits(p,d=VI,flags=0): return sorted(k for k,v in d.items() if re.search(p,v,flags))
def fmt(l,n=6): return f"{len(l)}"+(": "+", ".join(l[:n])+(" ..." if len(l)>n else "") if l else "")
hard={"bấm/nhấn/nhấp":hits(r"\b(bấm|nhấn|nhấp)\b"),"app":hits(r"\bapp\b"),"relay":hits(r"\brelay\b",flags=re.I),"giết":hits(r"\bgiết\b"),"...":hits(r"\.\.\."),"nháy thẳng":hits(r"[\"']")}
if "--wrong" in sys.argv:
    for k,l in hard.items():
        for s in l: print(f"WRONG {k}: {s}")
    sys.exit(1 if any(hard.values()) else 0)
tapEN=[k for k,v in EN.items() if re.search(r"\bTap\b",v)]; tapVI=hits(r"\bChạm\b")
tapmiss=[k for k in tapEN if k in VI and not re.search(r"\bChạm\b",VI[k])]; tapextra=[k for k in tapVI if k in EN and not re.search(r"\bTap\b",EN[k])]
curlyVI=len(hits(r"[“”]")); qEN=len(hits(r"\\\"|&quot;",EN))
paren=hits(r"[()]")
plEN=sorted({k.split("#")[0] for k in EN if "#" in k}); plVI=sorted({k.split("#")[0] for k in VI if "#" in k})
oneVI=[k for k in VI if k.endswith("#one")]
phbad=[k for k,v in VI.items() if k in EN and sorted(re.findall(r"%\d?\$?[ds]",v))!=sorted(re.findall(r"%\d?\$?[ds]",EN[k]))]
units={u:len(hits(r"\d\W+"+u+r"\b|%\d?\$?[ds]\s+"+u+r"\b")) for u in ["phút","giây","giờ","ngày","MB","MiB","KB"]}
abbr=hits(r"\b\d+\s?(s|ph|h|mn|min|sec)\b")
filt=hits(r"bộ lọc"); lst=hits(r"danh sách lọc"); listkeys=[k for k in EN if re.search(r"(?i)filters? (list|updated|reset)|reset filters|filters (updated|reset)",EN[k])]
listbad=[k for k in listkeys if k in VI and "danh sách lọc" not in VI[k] and "bộ lọc" in VI[k]]
stop=hits(r"[Dd]ừng"); off=hits(r"\b[Tt]ắt\b")
def sub(cmd):
    try: r=subprocess.run(cmd,capture_output=True,text=True,timeout=60)
    except Exception as e: raise SystemExit("vi-app-terms: "+" ".join(cmd)+" did not run: "+str(e))
    if r.returncode!=0: raise SystemExit("vi-app-terms: "+" ".join(cmd)+" failed rc="+str(r.returncode)+": "+r.stderr.strip().split("\n")[-1])
    return r.stdout
risk=len(re.findall(r"^\| \d+ \|",sub(["python3","tools/vi-length-risk.py"]),re.M)); over=len(re.findall(r"^\| T\d+ \|",sub(["python3","tools/vi-over-ceiling.py"]),re.M))
NO_RE=r'(?<![\wà-ỹ])nó(?![\wà-ỹ])'  # outside the f-string: a backslash inside {} needs Python 3.12
DUOC_RE=r'(?<![\wà-ỹ])được(?![\wà-ỹ])'
rows=[
("W1","“bấm/nhấn/nhấp”, “app”, “relay”, “giết” trong chuỗi VI (bảng thuật ngữ: Chạm, ứng dụng, Bộ chuyển tiếp)","; ".join(f"{k} {len(l)}" for k,l in hard.items() if k in("bấm/nhấn/nhấp","app","relay","giết"))),
("W2","Chạm: chuỗi EN có “Tap” mà VI không có “Chạm” / VI có “Chạm” mà EN không có “Tap”",f"{len(tapEN)} chuỗi EN có Tap, {len(tapVI)} chuỗi VI có Chạm; thiếu {fmt(tapmiss)}; thừa {fmt(tapextra)}"),
("W3","Dấu hiệu dịch sát: “bởi” / “thực hiện” / “sự …” / “nó”",f"bởi {len(hits(r'bởi'))}, thực hiện {len(hits(r'thực hiện'))}, sự {len(hits(r'sự ' ))}, nó {fmt(hits(NO_RE))}"),
("W4","Câu bị động “được” (tự nhiên khi nói về việc lọc, không phải “bởi”)",f"{len(hits(DUOC_RE))} chuỗi"),
("W5","Dấu câu: “...” và “…”, nháy thẳng, nháy cong “ ” (EN dùng \\\" ở N chuỗi), ngoặc đơn",f"“...” {len(hard['...'])}, “…” {len(hits('…'))}, nháy thẳng {len(hard['nháy thẳng'])}, nháy cong {curlyVI} chuỗi VI / EN có nháy ở {qEN} chuỗi; ngoặc đơn {fmt(paren)}"),
("W6","Số nhiều: nhóm có plurals ở EN và VI; mục “one” của VI; chỗ giữ chỗ lệch EN",f"EN {len(plEN)} nhóm, VI {len(plVI)} nhóm; VI có mục one ở {len(oneVI)} mục (tiếng Việt không phân số ít, nhóm chỉ có other là đúng); chỗ giữ chỗ lệch {len(phbad)}"),
("W7","Đơn vị đi sau số: "+", ".join(units)+"; viết tắt (s, h, min)","; ".join(f"{u} {n}" for u,n in units.items() if n)+f"; viết tắt {len(abbr)}"),
("W8","Một khái niệm một từ: “bộ lọc” (dịch vụ) và “danh sách lọc” (danh sách); chuỗi EN nói về danh sách mà VI dùng “bộ lọc”",f"bộ lọc {len(filt)} chuỗi, danh sách lọc {len(lst)} chuỗi; lệch {len(listbad)}"),
("W9","Dừng và tắt cho bộ lọc: số chuỗi có “dừng” / “tắt”",f"dừng {len(stop)}, tắt {len(off)} (xem W-b)"),
("W10","Độ dài so trần: dòng bảng vi-length-risk, mục vi-over-ceiling (T1-T4 chưa quyết)",f"{risk} dòng rủi ro, {over} mục vượt trần"),
]
t="\n".join(f"| {a} | {b} | {c} |" for a,b,c in rows)
if "--table" in sys.argv: print(t); sys.exit(0)
print("| # | Kiểm | Kết quả |\n|---|---|---|"); print(t)
