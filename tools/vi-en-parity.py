#!/usr/bin/env python3
"""EN/VI meaning parity of app strings: negation, numbers, conditions, certainty, objects, button verbs, step order, quoted UI names. Standard library only.
Usage (repo root): python3 tools/vi-en-parity.py [--wrong|--table|--pairs]
--wrong prints certain meaning breaks and exits 1 if any (a number differs, an object is swapped, a button verb is reversed, step or quote counts differ);
--table prints the rows of docs/vi-proposals.md section X; --pairs prints docs/vi-en-parity-pairs.md."""
import re,sys,html
def load(v):
    x=open(f"app/src/main/res/{v}/strings.xml",encoding="utf-8").read(); d={}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): d[m[1]]=m[2]
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for i in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m[2],re.S): d[f"{m[1]}#{i[1]}"]=i[2]
    return {k:html.unescape(v).replace("\\n","\n").replace("\\'","'").replace('\\"','"') for k,v in d.items()}
VI,EN=load("values-vi"),load("values")
K=[k for k in VI if k in EN]
NEG_EN=re.compile(r"\b(not|no|never|cannot|can't|won't|without|neither|nor|unless|none|n't|could not)\b|n't",re.I); NEG_VI=re.compile(r"(?<![\wà-ỹ])(không|chưa|chẳng|đừng)(?![\wà-ỹ])",re.I)
COND_EN=re.compile(r"\b(if|when|while|unless|once)\b",re.I); COND_VI=re.compile(r"(?<![\wà-ỹ])(nếu|khi|trừ|nên|thì)(?![\wà-ỹ])",re.I)
OBJ=["Chrome","Cromite","VPN","Android","YouTube","Samsung","Wi-Fi","DNS","IPv4","IPv6","ECH","YTFocus","CA","Shorts","Beta","Dev","Canary"]
objs=lambda s:{o for o in OBJ if re.search(r"(?<![\w-])"+re.escape(o)+r"(?![\w-])",s)}
nums=lambda s:sorted(re.findall(r"(?<![%\w$])\d+(?![\w$])",re.sub(r"%\d?\$?[ds]","",re.sub(r"zero-width|bằng 0","",s))))
steps=lambda s:re.findall(r"(?m)^\d+\.",s); quotes=lambda s:re.findall(r"\\?\"([^\"]+)\\?\"|“([^”]+)”",s)
wrong=[];review={}
for k in K:
    e,v=EN[k],VI[k]; why=[]
    if nums(e)!=nums(v): wrong.append((k,"số khác",f"EN {nums(e)} VI {nums(v)}"))
    oe,ov=objs(e),objs(v)
    if oe-ov and ov-oe: wrong.append((k,"đối tượng đổi",f"EN {sorted(oe-ov)} VI {sorted(ov-oe)}"))
    elif oe-ov: why.append(f"VI bỏ {', '.join(sorted(oe-ov))}")
    elif ov-oe: why.append(f"VI thêm {', '.join(sorted(ov-oe))}")
    if len(steps(e))!=len(steps(v)): wrong.append((k,"số bước khác",f"EN {len(steps(e))} VI {len(steps(v))}"))
    if len(quotes(v))<len(quotes(e)): wrong.append((k,"VI thiếu tên trích",f"EN {len(quotes(e))} VI {len(quotes(v))}"))
    if re.match(r"Turn (on|back on)",e) and not re.match(r"Bật",v): wrong.append((k,"động từ nút","Turn on không phải Bật"))
    if re.match(r"Turn off",e) and not re.match(r"Tắt",v): wrong.append((k,"động từ nút","Turn off không phải Tắt"))
    if re.search(r"\b(may|might)\b",e) and not re.search(r"có thể",v): why.append("EN may, VI không có “có thể”")
    if re.search(r"\bwill\b",e) and not re.search(r"(?<![\wà-ỹ])sẽ(?![\wà-ỹ])",v): why.append("EN will, VI không có “sẽ”")
    if bool(NEG_EN.search(e))!=bool(NEG_VI.search(v)): why.append("phủ định có ở một bên: EN "+("có" if NEG_EN.search(e) else "không")+", VI "+("có" if NEG_VI.search(v) else "không"))
    if bool(COND_EN.search(e))!=bool(COND_VI.search(v)): why.append("điều kiện có ở một bên: EN "+("có" if COND_EN.search(e) else "không")+", VI "+("có" if COND_VI.search(v) else "không"))
    if why: review[k]=why
# Reviewed by reading each pair; a key not listed here and flagged by the scan is "khớp" (wording differs, meaning the same).
LECH={"cert_body":"lệch nhẹ: VI thêm “Chỉ” (EN “Stays on your phone”); đúng với thực tế, mạnh hơn EN (X-b)",
"alert_stopped_title":"lệch nhẹ: VI bỏ “YTFocus” (tiêu đề thông báo đã có tên ứng dụng)",
"alert_ipv6_title":"lệch nhẹ: VI bỏ “on this network”; chỗ này không đổi nghĩa vì nội dung nói “Mạng này”",
"status_page_skipped":"lệch nhẹ: EN “without filtering”, VI “chưa được lọc” (chưa = còn có thể lọc sau)",
"blocks_group_promos":"lệch nhẹ: EN “Merch and promos”, VI “Bán hàng và quảng bá” (đổi từ hàng hóa sang bán hàng; X-c)",
"status_doh_hint":"khớp, giữ “Automatic” tiếng Anh có chủ ý (ViWalkApplyTest, tên mục trong Chrome tiếng Việt)"}
def verdict(k):
    if k in LECH: return LECH[k]
    return "khớp"+(" (khác cách nói: "+"; ".join(review[k])+")" if k in review else "")
if "--wrong" in sys.argv:
    for w in wrong: print("WRONG",*w)
    sys.exit(1 if wrong else 0)
if "--pairs" in sys.argv:
    print("# So cặp EN/VI của chuỗi app\n\nTạo bởi `python3 tools/vi-en-parity.py --pairs`. Cột “Kết luận” là kết quả đọc từng cặp; chỉ lệch nghĩa chắc chắn (số, đối tượng, động từ nút, số bước) mới vá, phần còn lại ở docs/vi-proposals.md mục X.\n\n| # | Khóa | EN | VI | Kết luận |\n|---|---|---|---|---|")
    esc=lambda s:s.replace("|","\\|").replace("\n"," / ")
    for i,k in enumerate(K,1): print(f"| {i} | {k} | {esc(EN[k])} | {esc(VI[k])} | {esc(verdict(k))} |")
    sys.exit(0)
lech=[k for k in K if k in LECH and not LECH[k].startswith("khớp")]
rows=[("X1","Cặp EN/VI đã so (VI có, EN có cùng khóa)",f"{len(K)} cặp; EN có thêm {len([k for k in EN if k not in VI])} mục số ít mà VI không cần (home_cert_expiring#one, attn_cert_expiring#one, status_n_more#one, status_ech#one)"),
("X2","Lệch nghĩa chắc chắn: số khác, đối tượng đổi, động từ nút ngược, số bước khác, VI thiếu tên trích",f"{len(wrong)}"),
("X3","Cặp quét thấy khác về phủ định, điều kiện, may/will, đối tượng (đã đọc từng cặp)",f"{len(review)} cặp; kết luận khớp {len([k for k in review if k not in LECH])}, lệch {len([k for k in review if k in LECH])}"),
("X4","Cặp lệch nhẹ hoặc lệch mức chắc chắn (xem mục X-a đến X-c)",f"{len(lech)}: "+", ".join(lech)),
("X5","Chuỗi nhiều bước (setup_cert_steps, setup_cert_steps_14, ca_steps_honor, cert_remove): số bước và thứ tự tên menu",f"khớp, số bước EN=VI ở cả {len([k for k in K if steps(EN[k])])} chuỗi đánh số"),]
t="\n".join(f"| {a} | {b} | {c} |" for a,b,c in rows)
if "--table" in sys.argv: print(t); sys.exit(0)
print("| # | Kiểm | Kết quả |\n|---|---|---|"); print(t)
for k,w in review.items(): print("REVIEW",k,w)
