#!/usr/bin/env python3
"""Calibrated wrap model for the VI strings (rig z15 vc49, QA screenshots, 13 sp text).
Measured (QA PNG, 320 dp, font 2.0): real 13 sp text is 0.956 x the model (effective scale 1.913), 15 sp is 0.886 x (1.771).
Measured (QA PNG, cert_cromite_hint, 13 sp): font 1.3 on 320 dp and 360 dp, font 2.0 on 320 dp and 360 dp. Font 1.3 matches the nominal 1.3 (all line breaks reproduce for an effective scale of 1.29 to 1.355).
Break rules, as the real breaker behaved on those screens:
  1. Breaks only at spaces. NO break after a hyphen inside a word ("allow-user-certificates" stayed whole at 1.3/320 although there was room for "allow-user-" on the line before it).
  2. NO break before a closing quote U+201D. The closing quote that fell to the start of a line at 320 dp / 2.0 was an emergency break (rule 3), not a permitted break.
  3. Emergency break: a word wider than the column goes on its own line and is cut greedily by characters ("“allow-user-certificates”" is about 1 dp wider than the 287 dp column at 2.0, so only the closing quote falls to the next line).
Older rules (UAX 14 break after a hyphen, break before U+201D) are still available as hyphen_break=True / quote_break=True so that tools/vi-wrap-table-diff.py can compare. Sensitivity: the 2.0/320 case is a 0.4% overflow (576.1 against 576 for a 288 dp column); an error of 0.5% in the effective scale or the column flips it.
Sizes other than 13 sp and 15 sp at font 2.0 are extrapolated (clamped to the nearest measured point); font 1.3 is linear. 360 dp at font 1.3 was measured only for cert_cromite_hint.
Run from the repo root: python3 tools/vi-calibrated-wrap.py   (prints the validation against the real screens, then the 11 strings table)"""
import sys,io,contextlib,importlib.util,re
spec=importlib.util.spec_from_file_location("m","tools/vi-largefont-measure.py"); m=importlib.util.module_from_spec(spec); sys.argv=["x"]
with contextlib.redirect_stdout(io.StringIO()): spec.loader.exec_module(m)
def eff(sp,sc):
    if sc<=1.0: return sc
    if sc==2.0: pts=[(13,1.913),(15,1.771)]
    else:  # 1.3: measured at 13 sp (cert_cromite_hint, 320 and 360 dp): nominal
        return sc
    if sp<=pts[0][0]: return pts[0][1]
    if sp>=pts[1][0]: return pts[1][1]
    return pts[0][1]+(sp-pts[0][0])*(pts[1][1]-pts[0][1])/(pts[1][0]-pts[0][0])
def chunks(w,hyphen_break=False,quote_break=False):
    out=[w]
    if hyphen_break:
        out=[c for c in re.split(r"(?<=[^-]-)(?!\d)",w) if c] or [w]
    if quote_break:
        o2=[]
        for c in out: o2+=[x for x in re.split(r"(?=\u201d)",c) if x]
        out=o2 or [w]
    return out
def wrapc(t,sp,sc,wdp,w=400,calib=True,quote_break=False,hyphen_break=False,emergency=True):
    f=m.font(sp*2*(eff(sp,sc) if calib else sc),w); W=wdp*2; out=[]
    for para in t.split("\n"):
        cur=""
        for word in para.split(" "):
            first=True
            for c in chunks(word,hyphen_break,quote_break):
                cand=(cur+(" " if (first and cur) else "")+c)
                if f.getlength(cand)<=W: cur=cand
                else:
                    if cur: out.append(cur)
                    cur=c
                    if emergency:
                        while len(cur)>1 and f.getlength(cur)>W:
                            k=len(cur)-1
                            while k>1 and f.getlength(cur[:k])>W: k-=1
                            out.append(cur[:k]); cur=cur[k:]
                first=False
        out.append(cur)
    return out
CROM="Cromite bỏ qua chứng chỉ người dùng nếu mục “allow-user-certificates” chưa bật (chrome://flags, tìm “user certificate”). Bật mục đó rồi khởi động lại Cromite. Vẫn lỗi? Tắt “Use secure DNS” trong Quyền riêng tư và bảo mật."
# real lines read from the QA PNGs (rig z15). col: 320 dp screen 287.1 dp, 360 dp screen 327 dp (measured from the PNG margins)
REAL=[("cert_cromite_hint 1.3/320",CROM,13,1.3,287.1,["Cromite bỏ qua chứng chỉ người","dùng nếu mục","“allow-user-certificates” chưa bật","(chrome://flags, tìm “user","certificate”). Bật mục đó rồi khởi","động lại Cromite. Vẫn lỗi? Tắt “Use","secure DNS” trong Quyền riêng tư","và bảo mật."]),
 ("cert_cromite_hint 1.3/360",CROM,13,1.3,327,["Cromite bỏ qua chứng chỉ người dùng","nếu mục “allow-user-certificates” chưa","bật (chrome://flags, tìm “user","certificate”). Bật mục đó rồi khởi động lại","Cromite. Vẫn lỗi? Tắt “Use secure DNS”","trong Quyền riêng tư và bảo mật."]),
 ("cert_cromite_hint 2.0/320 (first 4 lines visible)",CROM,13,2.0,287.1,["Cromite bỏ qua chứng","chỉ người dùng nếu mục","“allow-user-certificates","” chưa bật"]),
 ("cert_cromite_hint 2.0/360",CROM,13,2.0,327,["Cromite bỏ qua chứng chỉ","người dùng nếu mục","“allow-user-certificates”","chưa bật (chrome://flags,","tìm “user certificate”). Bật","mục đó rồi khởi động lại","Cromite. Vẫn lỗi? Tắt “Use","secure DNS” trong Quyền","riêng tư và bảo mật."]),
 ("cert_remove 2.0/320 (z15 text)","Để gỡ: Mã hóa và thông tin xác thực, rồi Thông tin xác thực của người dùng, rồi YTFocus CA, rồi Gỡ.",13,2.0,288,["Để gỡ: Mã hóa và thông","tin xác thực, rồi Thông","tin xác thực của người","dùng, rồi YTFocus CA,","rồi Gỡ."]),
 ("cert_body 2.0/320 (z15 text)","Để YTFocus lọc youtube.com. Chỉ lưu trên máy bạn.",15,2.0,288,["Để YTFocus lọc","youtube.com. Chỉ lưu","trên máy bạn."])]
def validate(**kw):
    tot=ok=0; rows=[]
    for name,t,sp,sc,col,rl in REAL:
        got=wrapc(t,sp,sc,col,**kw)[:len(rl)]
        n=sum(1 for a,b in zip(got,rl) if a==b); tot+=len(rl); ok+=n
        rows.append((name,n,len(rl),got==rl,got))
    return ok,tot,rows
if __name__=="__main__":
    for label,kw in (("NEW rules (no hyphen break, no break before U+201D, emergency break)",{}),("OLD rules (UAX 14 hyphen break, break before U+201D, no emergency break)",dict(hyphen_break=True,quote_break=True,emergency=False))):
        ok,tot,rows=validate(**kw)
        print(f"{label}: lines matching {ok}/{tot}")
        for name,n,l,full,got in rows:
            print(f"  {name}: {n}/{l} {'MATCH' if full else 'DIFF'}")
            if not full: print("     model:",got)
    print("\n| key | screen | col | scale | lines (new model) | closing quote alone on a line |\n|---|---|---|---|---|---|")
    src=open("tools/vi-eleven-strings-wrap.py",encoding="utf-8").read()
    IN=eval(re.search(r"IN=(\[.*?\])\n",src,re.S).group(1))
    for k,mg,_ in IN:
        for scr in (320,360):
            for sc in (1.3,2.0):
                vi=m.S["vi"][k]
                if k=="status_doh_hint": vi=m.S["vi"]["status_doh_blocked"].replace("%d","99").replace("%1$d","99")+"\n"+vi
                col=scr-mg; b=wrapc(vi,m.NOTE,sc,col)
                q=any(l.startswith("\u201d") for l in b)
                print(f"| {k} | {scr} | {col} | {sc} | {len(b)} | {'YES' if q else '-'} |")
