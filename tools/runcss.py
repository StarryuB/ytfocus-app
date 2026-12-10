import json,time,urllib.request,subprocess
exec(open("/tmp/cdphelper.py").read())
subprocess.run("adb -s emulator-5554 forward tcp:9222 localabstract:chrome_devtools_remote",shell=True)
ps=json.load(urllib.request.urlopen("http://127.0.0.1:9222/json")); pages=[p for p in ps if p.get("type")=="page"]
for p in pages[1:]: urllib.request.urlopen("http://127.0.0.1:9222/json/close/"+p["id"]).read()
t=pages[0]["id"]
cdp(t,"Page.navigate",{"url":"about:blank"}); time.sleep(2)
js="("+open("/tmp/csscheck.js").read()+")("+json.dumps(open("/tmp/injection.css").read())+")"
r=cdp(t,"Runtime.evaluate",{"expression":js,"returnByValue":True})["result"]
print(json.dumps(r)[:200] if "value" not in r["result"] else "")
v=r["result"].get("value")
if v:
    d=json.loads(v)
    for f,x in sorted(d.items()): print(f,"ok",x["ok"],"fail",len(x["fail"]),"skip",len(x["skip"]),flush=True); [print("  FAIL",s) for s in x["fail"]]; [print("  SKIP",s[:110]) for s in x["skip"]]
