// tools/inject-perf-test.js must FAIL when injection.js does not run. It used to swallow an eval error (try{w.eval(code)}catch(e){}) and the work counters
// (max bound only) stayed under the bound at 0, so a script that threw on load passed the perf gate. Runs one page (index 0, REPS=1) on temp copies of the tree.
// control = untouched script passes; syntax = a syntax error appended; stub = norm() returns "" (script loads, no keyword work done). Both broken copies must exit non-zero.
const fs = require("fs"), path = require("path"), os = require("os");
const { spawnSync } = require("child_process");
const root = path.join(__dirname, "..");
let fails = 0, ran = 0;
function check(n, f) { ran++; let r; try { r = f(); } catch (e) { r = e.message; } if (r !== true) { fails++; console.log("FAIL " + n + ": " + r); } else console.log("PASS " + n); }
function mk(mut) {
  const d = fs.mkdtempSync(path.join(os.tmpdir(), "ipb-"));
  fs.mkdirSync(path.join(d, "tools")); fs.mkdirSync(path.join(d, "app/src/main/assets"), { recursive: true });
  for (const f of ["inject-perf-test.js", "calib.js", "inject-perf-work.json"]) fs.copyFileSync(path.join(__dirname, f), path.join(d, "tools", f));
  for (const f of fs.readdirSync(path.join(root, "app/src/main/assets"))) if (f !== "injection.js") fs.symlinkSync(path.join(root, "app/src/main/assets", f), path.join(d, "app/src/main/assets", f));
  fs.symlinkSync(path.join(root, "app/src/main/java"), path.join(d, "app/src/main/java"));
  fs.symlinkSync(path.join(root, "filters"), path.join(d, "filters")); fs.symlinkSync(path.join(root, "tests"), path.join(d, "tests"));
  let js = fs.readFileSync(path.join(root, "app/src/main/assets/injection.js"), "utf8");
  js = mut(js); fs.writeFileSync(path.join(d, "app/src/main/assets/injection.js"), js);
  return d;
}
const NAMES = [...fs.readFileSync(path.join(__dirname, "inject-perf-test.js"), "utf8").matchAll(/\['([a-z-]+\.html\.gz)','\//g)].map(m => m[1]);
const WORK = JSON.parse(fs.readFileSync(path.join(__dirname, "inject-perf-work.json"), "utf8"));
// a page whose recorded keyword work is above 0 (home records 0, so a dead script cannot be told apart there)
const BUSY = NAMES.findIndex(n => WORK[n + "/defaults"] && WORK[n + "/defaults"][0] > 0);
const run = (d, idx) => { const r = spawnSync(process.execPath, ["--no-warnings", path.join(d, "tools/inject-perf-test.js"), String(idx === undefined ? 0 : idx)], { encoding: "utf8", env: Object.assign({}, process.env, { REPS: "1", NODE_PATH: process.env.NODE_PATH || path.join(__dirname, "..", "node_modules") }), timeout: 120000 }); return { rc: r.status, o: (r.stdout || "") + (r.stderr || "") }; };
check("control: untouched injection.js passes page 0", () => { if (BUSY < 0) return "no page with recorded work > 0"; const r = run(mk(s => s), BUSY); return r.rc === 0 || "rc=" + r.rc + " " + r.o.slice(-300); });
check("syntax error in injection.js fails the perf gate", () => { const r = run(mk(s => s + "\n}}}\n")); return (r.rc !== 0 && /FAIL|threw|SyntaxError/.test(r.o)) || "rc=" + r.rc + " " + r.o.slice(-300); });
check("norm() stubbed to return '' fails the perf gate (no keyword work)", () => { if ((fs.readFileSync(path.join(root, "app/src/main/assets/injection.js"), "utf8").match(/function norm\(/g) || []).length !== 1) return "function norm( not unique"; const r = run(mk(s => s.replace("function norm(", 'function norm(){return ""}function norm_orig(')), BUSY); return (r.rc !== 0 && /FAIL/.test(r.o)) || "rc=" + r.rc + " " + r.o.slice(-300); });
console.log((fails ? "FAIL" : "PASS") + " inject-perf-broken-test " + (ran - fails) + "/" + ran);
process.exit(fails ? 1 : 0);
