#!/usr/bin/env python3
"""Shorter VI texts for the strings over the policy cap at font scale 2.0 (docs/vi-proposals.md section T). Proposals only: nothing here is read by the app.
Measured with the wrap model of tools/vi-largefont-measure.py (Pillow with raqm, Inter, greedy wrap). Usage: python3 tools/vi-over-ceiling.py  (prints the table rows T1..T4; needs Pillow).
Geometry as in LinesAtLargeFontTest: Setup body 15 sp in screen - 32 dp (cap 3), Home notes 13 sp in screen - 64 dp (cap 5), font scale 2.0."""
import sys,io,contextlib,importlib.util
spec=importlib.util.spec_from_file_location("m","tools/vi-largefont-measure.py"); m=importlib.util.module_from_spec(spec); sys.argv=["x"]
with contextlib.redirect_stdout(io.StringIO()): spec.loader.exec_module(m)
P=[("T1","setup_b4",15,32,3,"Đặt YTFocus là Không hạn chế để Android không tắt."),
   ("T2","home_private_dns_strict",13,64,5,"DNS riêng tư đang dùng tên máy chủ. Nếu trang không tải, hãy đặt DNS riêng tư về Tự động."),
   ("T3","home_no_pages_warn",13,64,5,"Chưa lọc trang YouTube nào. Nếu trang chưa lọc, hãy kiểm tra chứng chỉ ở trang Chứng chỉ."),
   ("T4","home_canary",13,64,5,"YouTube có thể đã đổi giao diện: không thấy thẻ video ở nhiều trang. Một số có thể chưa lọc.")]
def n(t,sp,col,scale=2.0): return m.lines(t,sp,scale,col,400)
def margin(t,sp,col,cap):
    for p in range(0,41):
        if m.lines(t,sp,2.0,col/(1+p/100),400)>cap: return p
    return 40
print("| # | key | hiện tại | đề xuất | ký tự (nay/đề xuất) | 360dp: dòng nay → đề xuất / trần | 320dp: dòng nay → đề xuất / trần | dư 320dp (% chữ rộng thêm) |")
print("|---|---|---|---|---|---|---|---|")
for tid,k,sp,pad,cap,new in P:
    cur=m.S["vi"][k]; c360,c320=360-pad,320-pad
    print(f"| {tid} | {k} | `{cur}` | `{new}` | {len(cur)}/{len(new)} | {n(cur,sp,c360)} → {n(new,sp,c360)} / {cap} | {n(cur,sp,c320)} → {n(new,sp,c320)} / {cap} | {margin(new,sp,c320,cap)} |")
