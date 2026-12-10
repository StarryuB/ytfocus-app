// tools/vi-length-risk.py must run (exit 0) and print its top-N table. It imports tools/vi-largefont-measure.py rows; when that module's row shape
// changed, the script crashed with a traceback and tools/vi-app-terms.py swallowed it, so W10 printed "0 dòng rủi ro" (a false zero).
// Also: the W10 row of vi-app-terms.py must agree with the table (same count), and must not read zero while the table has rows.
const { spawnSync } = require("child_process");
const path = require("path");
const root = path.join(__dirname, "..");
let fails = 0, ran = 0;
function check(n, f) { ran++; let r; try { r = f(); } catch (e) { r = e.message; } if (r !== true) { fails++; console.log("FAIL " + n + ": " + r); } else console.log("PASS " + n); }
const py = (s, a) => spawnSync("python3", [path.join(root, s)].concat(a || []), { cwd: root, encoding: "utf8", timeout: 60000 });
const pil = spawnSync("python3", ["-c", "import PIL"], { encoding: "utf8" });
if (pil.status !== 0) { console.log("SKIPPED: vi-length-risk.py needs Pillow (not installed here)"); process.exit(0); }
const risk = py("tools/vi-length-risk.py");
check("vi-length-risk.py exits 0 with no traceback", () => (risk.status === 0 && !/Traceback/.test(risk.stderr)) || "rc=" + risk.status + " " + (risk.stderr || "").trim().split("\n").slice(-2).join(" | "));
const rows = (risk.stdout.match(/^\| \d+ \|/gm) || []).length;
check("vi-length-risk.py prints 1..10 numbered rows", () => (rows >= 1 && rows <= 10) || "rows=" + rows);
check("vi-length-risk.py prints the rows(vi,2.0) total", () => /rows\(vi,2\.0\): [1-9]\d*/.test(risk.stdout) || "no total line");
const t = py("tools/vi-app-terms.py", ["--table"]);
const w10 = /^\| W10 \|.*\| (\d+) dòng rủi ro, (\d+) mục vượt trần \|/m.exec(t.stdout);
check("W10 risk count equals the vi-length-risk table row count and is not a false zero", () => (w10 && Number(w10[1]) === rows && rows > 0) || "W10=" + (w10 && w10[1]) + " table rows=" + rows);
console.log((fails ? "FAIL" : "PASS") + " vi-length-risk-test " + (ran - fails) + "/" + ran);
process.exit(fails ? 1 : 0);
