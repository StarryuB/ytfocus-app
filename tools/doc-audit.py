#!/usr/bin/env python3
"""EN/VI line-by-line audit of user docs: numbers, code spans, quoted names, negation, hedges, objects.  --flags prints flagged pairs; --wrong exits 1 for certain breaks (numbers/code spans/quotes/line kinds)."""
import re,sys,pathlib
R=pathlib.Path(__file__).resolve().parent.parent
# The Vietnamese documents were removed from the repo, so there is no pair left to compare. The list stays
# so the audit comes back the day a second language returns; an empty list is printed, never passed over.
PAIRS=[]
DROP_VI={"docs/KNOWN_LIMITS.vi.md":["Các phần kỹ thuật phía sau"]}  # extra VI intro line (reported separately), found by its start so lines added above do not move it
CUT={"docs/KNOWN_LIMITS.md":"## Measured on real captures","docs/KNOWN_LIMITS.vi.md":"## Measured on real captures"}  # the technical tail is EN-only notes (the VI intro line says so); only the user-facing limits above it are paired
def L(p):
    x=(R/p).read_text(encoding="utf-8").split("\n")
    drop=set()
    for pre in DROP_VI.get(p,[]):
        hit=[i for i,l in enumerate(x,1) if l.startswith(pre)]
        if len(hit)!=1: print(f"DROP_VI {p} {pre!r}: {len(hit)} lines start with this (need exactly 1): fix or remove the entry"); sys.exit(2)
        drop.add(hit[0])
    x=[l for i,l in enumerate(x,1) if i not in drop]
    if p in CUT:
        k=next((i for i,l in enumerate(x) if l.startswith("## ") and ("Measured on real captures" in l or "Đo trên bản ghi thật" in l)),None)
        if k is not None: x=x[:k]
    return x
def allowed(en,i,e):
    return ALLOW.get((en,i)) or next((v for (f,k),v in ALLOW.items() if f==en and isinstance(k,str) and e.startswith(k)),None)
NEG_EN=re.compile(r"\b(not|no|never|cannot|can't|won't|without|neither|nor|unless|none)\b|n't",re.I)
NEG_VI=re.compile(r"(?<![\wà-ỹ])(không|chưa|chẳng|đừng|chớ)(?![\wà-ỹ])",re.I)
HEDGE=[("may|might|can ","có thể|được"),("usually|normally|typically","thường"),("always","luôn|mọi lần"),("only","chỉ"),("never","không bao giờ|chưa bao giờ"),("all |every","tất cả|mọi|mỗi"),("at most|up to","tối đa|chậm nhất|không quá")]
OBJ=["Chrome","Cromite","VPN","Android","YouTube","Samsung","Wi-Fi","DNS","IPv4","IPv6","ECH","YTFocus","Pixel","Brave","Edge","Firefox","Beta","Dev","Canary","Shorts"]
objs=lambda s:{o for o in OBJ if re.search(r"(?<![\w-])"+re.escape(o)+r"(?![\w-])",s)}
def strip(s): return re.sub(r"\(https?://[^)]*\)|https?://\S+","",s)
def _n(x):
    x=re.sub(r"(?<=\d)[.,](?=\d{3}(?!\d))","",x)
    return x.replace(",",".")
nums=lambda s:sorted(_n(m) for m in re.findall(r"(?<![\w.`/-])\d+(?:[.,]\d+)?(?![\w])",strip(re.sub(r"`[^`]*`","",s))))
code=lambda s:sorted(re.findall(r"`([^`]+)`",s))
quo=lambda s:re.findall(r"\"([^\"]+)\"|“([^”]+)”",s)
def kind(s): return (s[:1] if s.startswith(("#","|","-")) else "")+("N" if re.match(r"\d+\.",s) else "")
ALLOW={('docs/GUIDE.md','- **Hide page elemen'):"VI viết “Thêm từ YouTube” trong ngoặc kép cong, EN không có ngoặc",('docs/GUIDE.md','4. **A warning under'):"VI thêm ngoặc kép quanh tên hàng Trạng thái",("docs/GUIDE.md","**Size limits.**"):"VI đếm số 101 trong 'Chủ đề thứ 101'; EN viết '101st' (cùng ý)",("docs/GUIDE.md","**Data Saver.**"):"EN bốn tên trích, VI ba: tên Samsung thứ hai được dịch thay vì trích (đề xuất AC-a)",("docs/GUIDE.md","- A 101st topic is refused"):"EN '101st', VI 'thứ 101'",('docs/KNOWN_LIMITS.md','- **Filter list.** A'):"1,000,000 và 1.000.000 là cùng một số",('docs/KNOWN_LIMITS.md','- **Many connections'):"VI nêu 65 (=64+1), EN viết '65th' bằng chữ",('docs/KNOWN_LIMITS.md','Effect on the filter'):'VI thêm một chuỗi trích',('docs/RELEASE_NOTES_1.0.md',"- Home's Status page"):"VI đặt tên hàng Trạng thái trong ngoặc kép",('docs/RELEASE_NOTES_1.0.md','- The 29 toggles are'):"VI thêm tên công tắc 'Kết quả không liên quan' trong ngoặc; bỏ tên mã hideInaptShelves (đề xuất AC-b)",('docs/RELEASE_NOTES_1.0.md','- If the certificate'):"VI bỏ câu 'Home shows Not trusted by the browser': đã duyệt A2, còn ở dòng 15",('docs/RC_CHECKLIST.md','- [ ] `git status --'):"khác nhau chỉ ở dấu cách trong mã",('docs/RC_CHECKLIST.md','- [ ] `bash tools/run-ful'):"VI dịch chỗ giữ chỗ <tests> thành <số test>",('docs/RC_CHECKLIST.md','- [ ] GitHub release'):"EN trích tên mục 'Not verified on a real phone' của RELEASE_NOTES_1.0 trong ngoặc kép; VI không đặt ngoặc vì ViStrings chỉ cho trích chuỗi của app",('docs/RC_CHECKLIST.md','- [ ] Update over an'):"VI thêm tên công tắc trong ngoặc kép",('docs/RC_CHECKLIST.md','- [ ] Home, Always-o'):"VI nêu đúng tên ghi chú trong ngoặc kép; EN không",('docs/RELEASE_NOTES_1.0.md','- A channel page whose'):"VI đặt từ khóa tìm kiếm “music” trong ngoặc kép, EN không đặt"}
def audit(a,b):
    out=[]
    n=min(len(a),len(b))
    for i in range(n):
        e,v=a[i],b[i]; why=[];sure=[]
        if kind(e)!=kind(v): sure.append("loại dòng khác")
        if nums(e)!=nums(v): sure.append(f"số: EN {nums(e)} VI {nums(v)}")
        if code(e)!=code(v): sure.append(f"mã: EN {code(e)} VI {code(v)}")
        if len(quo(e))!=len(quo(v)): sure.append(f"trích: EN {len(quo(e))} VI {len(quo(v))}")
        if bool(NEG_EN.search(e))!=bool(NEG_VI.search(v)): why.append("phủ định lệch bên")
        for h,hv in HEDGE:
            if bool(re.search(r"\b("+h+r")\b",e,re.I))!=bool(re.search(r"(?<![\wà-ỹ])("+hv+r")(?![\wà-ỹ])",v,re.I)): why.append(f"'{h}' lệch bên")
        oe,ov=objs(e),objs(v)
        if oe!=ov: why.append(f"đối tượng: EN {sorted(oe-ov)} VI {sorted(ov-oe)}")
        if sure or why: out.append((i+1,sure,why,e,v))
    return out
if __name__=="__main__":
    bad=0
    if not PAIRS: print("doc-audit: no EN/VI pair left (the Vietnamese documents were removed): nothing to compare")
    for en,vi in PAIRS:
        a,b=L(en),L(vi)
        print(f"## {en} ({len(a)}) / {vi} ({len(b)})") if "--table" not in sys.argv else None
        for i,s,w,e,v in audit(a,b):
            if "--table" in sys.argv:
                if s: print(f"| {en}:{i} | "+"; ".join(s).replace("|","/")[:160]+" | "+(allowed(en,i,e) or "CHƯA GIẢI THÍCH")+" |")
            elif "--wrong" in sys.argv:
                if s and not allowed(en,i,e): print(f"{en}:{i}",s); bad+=1
            else:
                print(f"--- {i} SURE={s} WHY={w}\nEN: {e[:700]}\nVI: {v[:900]}")
    if "--wrong" in sys.argv: print("ok: moi dong lech chac chan deu da duoc giai thich" if not bad else f"{bad} lines with certain breaks"); sys.exit(1 if bad else 0)
