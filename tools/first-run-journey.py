#!/usr/bin/env python3
"""First-run walkthrough of the app's own words, in the order of the real screens (MainActivity -> SetupScreen steps 1-5 -> Home -> start errors -> notifications).
Each step lists the string keys the code shows there (checked against the Kotlin source) and the technical terms in them (VI and EN) with whether the same screen explains the term.
Standard library only. Usage (repo root): python3 tools/first-run-journey.py [--check|--table|--detail]
--check exits 1 when a key is missing from its source file or from values/values-vi; --table prints the rows of docs/vi-proposals.md section Y; --detail prints every string."""
import re,sys,html
U="app/src/main/java/com/ytfocus/app/"
def load(v):
    x=open(f"app/src/main/res/{v}/strings.xml",encoding="utf-8").read(); d={}
    for m in re.finditer(r'<string name="([^"]+)"[^>]*>(.*?)</string>',x,re.S): d[m[1]]=m[2]
    for m in re.finditer(r'<plurals name="([^"]+)">(.*?)</plurals>',x,re.S):
        i=re.findall(r'<item quantity="\w+">(.*?)</item>',m[2],re.S); d[m[1]]=i[-1]
    return {k:html.unescape(v).replace("\\n"," / ").replace("\\'","'").replace('\\"','"') for k,v in d.items()}
VI,EN=load("values-vi"),load("values")
# (id, screen, shown when, source file, keys). Order follows MainActivity.screenFor and SetupFlow.stepFor.
J=[
("Y1","Mở app lần đầu","isSetupDone = false: màn hình “setup”, chưa có màn chào","ui/SetupScreen.kt",[]),
("Y2","Setup 1: thông báo","Android 13 trở lên và chưa cấp quyền (dưới 13 bỏ qua bước này)","ui/SetupScreen.kt",["setup_t1","setup_b1","setup_allow","setup_skip","setup_step_of"]),
("Y3","Setup 2: chứng chỉ","chưa có chứng chỉ trong máy","ui/SetupScreen.kt",["setup_t2","setup_b2","setup_open_settings","setup_skip","cert_install_failed","cert_export_failed","cert_admin_hint","setup_cert_steps","setup_cert_steps_14","ca_steps_honor"]),
("Y4","Setup 3: bật bộ lọc","chưa chạy; hộp thoại VPN của Android hiện sau nút","ui/SetupScreen.kt",["setup_t3","setup_b3","setup_start","vpn_denied","vpn_try_again","setup_vpn_settings","browser_missing","browser_get","ca_failed","vpn_failed"]),
("Y5","Setup 4: chạy nền","bộ lọc chạy nhưng pin chưa là Không hạn chế (bỏ qua được)","ui/SetupScreen.kt",["setup_t4","setup_b4","setup_allow_unrestricted","setup_skip"]),
("Y6","Setup 5: xong","mọi bước xong hoặc đã bỏ qua","ui/SetupScreen.kt",["setup_t5","setup_b5","setup_finish"]),
("Y7","Home: nút và trạng thái","mỗi lần mở Home","ui/HomeScreen.kt",["vpn_running","vpn_stopped","vpn_cert_needed","vpn_on_idle","start_filter","stop_filter","stop_in_vpn_settings","retry_action","cert_reinstall","browser_get","status_title","setup_cert","always_on_title","always_on_on","always_on_off","filters_updated"]),
("Y8","Home: ghi chú (tối đa 2)","khi có điều cần chú ý","ui/HomeScreen.kt",["attn_cert_missing","attn_cert_untrusted","attn_cert_expired","attn_lockdown","attn_battery","attn_data_saver","attn_proxy","attn_no_pages","attn_filters_failed","home_private_dns_strict","home_notifications_off","home_no_pages_warn","home_canary","bg_title"]),
("Y9","Trang Chứng chỉ","chạm dòng Chứng chỉ trên Home hoặc ghi chú","ui/CertScreen.kt",["cert_title","cert_body","home_cert_missing","home_cert_paused","home_cert_expired","cert_install","cert_install_settings","cert_remove","cert_cromite_hint"]),
("Y10","Trang Trạng thái","chạm dòng Trạng thái","ui/HomeScreen.kt",["status_none","status_page_skipped","status_doh_blocked","status_doh_hint","status_ech","status_json_skipped"]),
("Y11","Thông báo hệ thống (lỗi)","khi bộ lọc dừng, thiếu trình duyệt, mạng chỉ IPv6, bị chặn","vpn/StopAlert.kt",["alert_stopped_title","alert_stopped_text","alert_noalarm_title","alert_noalarm_text","alert_browser_title","alert_browser_text","alert_ipv6_title","alert_ipv6_text","alert_consent_title","alert_consent_text","alert_lockdown_title","alert_lockdown_text"]),
]
EN_NAME={"Y1":"First launch","Y2":"Setup 1: notifications","Y3":"Setup 2: certificate","Y4":"Setup 3: turn on the filter","Y5":"Setup 4: keep it running","Y6":"Setup 5: all set","Y7":"Home: button and status","Y8":"Home: notes (at most 2)","Y9":"Certificate page","Y10":"Status page","Y11":"System notifications (errors)"}
SRC_ALT={"vpn/StopAlert.kt":["vpn/StopAlert.kt","vpn/WatchdogRestart.kt","vpn/YtVpnService.kt","vpn/AlwaysOn.kt","vpn/Ipv6Notice.kt","vpn/Watchdog.kt"]}
# jargon: name -> (regex on VI or EN text, keys whose text explains it on the same screen)
JARGON={"VPN":(r"\bVPN\b",set()),"CA":(r"(?<![\w-])CA(?![\w-])",set()),"chứng chỉ / certificate":(r"chứng chỉ|[Cc]ertificate",{"setup_b2","cert_body"}),
"ECH":(r"\bECH\b",set()),"DNS":(r"\bDNS\b",set()),"proxy":(r"\bproxy\b",set()),"IPv4/IPv6":(r"IPv[46]",set()),
"Không hạn chế / Unrestricted":(r"Không hạn chế|Unrestricted",set()),"Trình tiết kiệm dữ liệu / Data Saver":(r"Trình tiết kiệm dữ liệu|Data Saver",set()),
"tên máy chủ / hostname":(r"tên máy chủ|hostname",set()),"Cromite":(r"Cromite",set()),"Beta, Dev, Canary":(r"Canary",set())}
def src_text(f):
    fs=SRC_ALT.get(f,[f]); t=""
    for x in fs:
        try: t+=open(U+x,encoding="utf-8").read()
        except OSError: pass
    return t
def tied(keys,src): return [k for k in keys if not re.search(r"R\.(string|plurals)\."+re.escape(k.split('#')[0])+r"\b",src)]
bad=[]
for i,screen,when,f,keys in J:
    src=src_text(f)
    # a key shown by another file (Home reuses Cert and Setup strings) is checked in the whole ui/ and vpn/ tree
    allsrc=src+"".join(open(p,encoding="utf-8").read() for p in __import__("glob").glob(U+"**/*.kt",recursive=True))
    for k in keys:
        if k not in VI or k not in EN: bad.append((i,k,"thiếu trong values"))
        elif tied([k],allsrc): bad.append((i,k,"không thấy R.string trong mã"))
if "--check" in sys.argv:
    for b in bad: print("BAD",*b)
    sys.exit(1 if bad else 0)
def terms(keys):
    out=[]
    for name,(rx,expl) in JARGON.items():
        ks=[k for k in keys if k in VI and (re.search(rx,VI[k]) or re.search(rx,EN[k]))]
        if ks: out.append((name,ks,bool(expl&set(keys))))
    return out
if "--detail" in sys.argv:
    for i,screen,when,f,keys in J:
        print(f"## {i} {screen} ({when})")
        for k in keys: print(f"  {k}\n    VI: {VI[k]}\n    EN: {EN[k]}")
    sys.exit(0)
rows=[]
for i,screen,when,f,keys in J:
    t=terms(keys); un=[n for n,ks,e in t if not e]; ex=[n for n,ks,e in t if e]
    rows.append(f"| {i} | {screen} | {len(keys)} | "+(", ".join(un) if un else "không")+" | "+(", ".join(ex)+" (có lý do, chưa nói chứng chỉ là gì)" if ex else "")+" |")
tbl="\n".join(rows)
if "--table" in sys.argv: print(tbl); sys.exit(0)
if "--table-en" in sys.argv:
    for (i,screen,when,f,keys),r in zip(J,rows):
        c=r.split(" | "); print(f"| {i} | {EN_NAME[i]} | {len(keys)} | {', '.join(x.split(' / ')[-1] for x in c[3].split(', ')) if c[3]!='không' else 'none'} |")
    sys.exit(0)
print("| # | Màn hình | Chuỗi | Thuật ngữ chưa giải thích | Có giải thích một phần |\n|---|---|---|---|---|"); print(tbl)
for b in bad: print("BAD",*b)
