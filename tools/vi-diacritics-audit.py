#!/usr/bin/env python3
"""Audit of app/src/main/res/values-vi/strings.xml: normalization, whitespace, quotes, tone-mark style, capitals, register, brand casing, placeholders.
Standard library only. Usage (repo root): python3 tools/vi-diacritics-audit.py [--table]
Prints a findings list; --table prints only the rows of docs/vi-proposals.md section U (tools/vi-diacritics-test.js compares them). Exit 1 when a rule is broken."""
import re,sys,unicodedata,collections
def load(v):
    x=open(f"app/src/main/res/{v}/strings.xml",encoding="utf-8").read(); items=[(m[1],m[2]) for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S)]
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        for it in re.finditer(r'<item quantity="(\w+)">(.*?)</item>',m[2],re.S): items.append((f'{m[1]}#{it[1]}',it[2]))
    return x,items
xml,items=load("values-vi"); _,en=load("values"); en=dict(en)
bad=[]  # rule violations
rows=[]
def row(i,check,result,note=""): rows.append(f"| U{i} | {check} | {result} | {note} |")
row(1,"NFC (cả tệp và từng chuỗi)",f"{sum(unicodedata.normalize('NFC',v)!=v for k,v in items)} chuỗi không NFC trên {len(items)}; tệp NFC: {unicodedata.normalize('NFC',xml)==xml}","")
if unicodedata.normalize('NFC',xml)!=xml or any(unicodedata.normalize('NFC',v)!=v for k,v in items): bad.append('NFC')
comb=[k for k,v in items if any(unicodedata.combining(c) for c in v)]; row(2,"Ký tự tổ hợp rời",f"{len(comb)} chuỗi",""); bad+=comb
ws=[k for k,v in items if '  ' in v or v!=v.strip() or re.search(r'[\u00a0\u2000-\u200f\u2028-\u202f\ufeff\t]',v)]
row(3,"Khoảng trắng đôi, đầu và cuối chuỗi, NBSP, ký tự rộng bằng 0, tab",f"{len(ws)} chuỗi",""); bad+=ws
dots=[k for k,v in items if '...' in v or '…' in v or '—' in v or '–' in v]
row(4,"Ba chấm thay …, dấu gạch dài",f"{len(dots)} chuỗi",""); bad+=dots
sq=[k for k,v in items if '"' in v or "'" in v]
cur=[k for k,v in items if '“' in v or '”' in v]; unb=[k for k,v in items if v.count('“')!=v.count('”')]
row(5,"Nháy thẳng lẫn nháy cong",f"nháy thẳng {len(sq)} chuỗi; nháy cong “ ” {len(cur)} chuỗi, lệch cặp {len(unb)}; nháy đơn cong 0" if not [k for k,v in items if '‘' in v or '’' in v] else "có nháy đơn cong","Tất cả dùng “ ”."); bad+=sq+unb
OLD=re.compile(r'(?i)(?<![qg])(oà|oá|oả|oã|oạ|oè|oé|oẻ|oẽ|oẹ|uỳ|uý|uỷ|uỹ|uỵ)(?![\wà-ỹ])'); NEW=re.compile(r'(?i)(òa|óa|ỏa|õa|ọa|òe|óe|ỏe|õe|ọe|ùy|úy|ủy|ũy|ụy)(?![\wà-ỹ])')
old=collections.Counter(); new=collections.Counter()
for k,v in items:
    for m in re.finditer(r'[\wà-ỹĐđ]+',v):
        if OLD.search(m[0]): old[m[0].lower()]+=1
        if NEW.search(m[0]): new[m[0].lower()]+=1
row(6,"Dấu thanh ở âm tiết mở (hòa/hoà, thủy/thuỷ)",f"kiểu mới (dấu trên nguyên âm đầu): "+", ".join(f"{w} {n}" for w,n in sorted(new.items()))+f"; kiểu cũ: {sum(old.values())}","Quỹ và quý không tính: qu là phụ âm."); bad+=list(old)
lc=[k for k,v in items if re.sub(r'^[^\wÀ-ỹĐđ%]+','',v)[:1].islower()]
row(7,"Chuỗi bắt đầu bằng chữ thường",f"{len(lc)}: "+", ".join(lc),"Không phải câu: ví dụ gõ (keywords_hint), mô tả trạng thái đọc sau nhãn (a11y_expanded, a11y_collapsed), cụm đi sau số (thêm %d).")
caps=[k for k,v in items if re.search(r'[.!?] +[a-zà-ỹ]',re.sub(r'%\d\$[sd]','X',v))]
row(8,"Chữ thường sau dấu kết câu",f"{len(caps)} chuỗi",""); bad+=caps
reg=collections.Counter(m[1].lower() for k,v in items for m in re.finditer(r'(?<![\wà-ỹ])(tao|mày|tớ|cậu|anh|chị|em|mình|tôi|chúng ta|chúng tôi|bạn|quý vị|nhé|nha|nhỉ|ạ)(?![\wà-ỹ])',v,re.I))
row(9,"Xưng hô và từ cuối câu (tao/mày, anh/chị/em, mình, tôi, nhé, ạ)","chỉ có: "+", ".join(f"{w} {n}" for w,n in sorted(reg.items())),"bạn ở 4 chuỗi: cert_body, setup_b1, home_notifications_off, home_cert_expiring#other."); bad+=[w for w in reg if w!='bạn']
brand=lambda p:collections.Counter(m[0] for k,v in items for m in re.finditer(p,v))
b=[("YTFocus",brand(r'(?i)\bytfocus\b')),("Wi-Fi",brand(r'(?i)\bwi-?fi\b')),("Android",brand(r'(?i)\bandroid\b')),("VPN",brand(r'(?i)\bvpn\b')),("DNS",brand(r'(?i)\bdns\b'))]
row(10,"Viết hoa tên riêng và viết tắt","; ".join(f"{n}: "+", ".join(f"{w} {c}" for w,c in sorted(cn.items())) for n,cn in b),"youtube và chrome viết thường chỉ ở tên miền (youtube.com) và chrome://flags."); bad+=[w for n,cn in b for w in cn if w!=n]
ph=lambda s:sorted(re.findall(r'%\d?\$?[sd]',s))
pm=[k for k,v in items if k in en and ph(v)!=ph(en[k])]
row(11,"Chỗ giữ chỗ (%1$d, %2$s) giống bản EN",f"{len(pm)} chuỗi lệch"+(": "+", ".join(pm) if pm else ""),""); bad+=pm
if "--table" in sys.argv: print("\n".join(rows)); sys.exit(0)
print("| # | kiểm | kết quả | ghi chú |"); print("|---|---|---|---|"); print("\n".join(rows))
print("VIOLATIONS:",sorted(set(map(str,bad)))); sys.exit(1 if bad else 0)
