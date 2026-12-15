// tools/broken-input-sweep.sh on a mock repo: a test that reads the input must FAIL when the input is broken; one that stays green is reported as SURVIVES.
const fs = require("fs"), path = require("path"), os = require("os");
const { spawnSync } = require("child_process");
const script = path.join(__dirname, "broken-input-sweep.sh");
let fails = 0, ran = 0;
function check(n, f) { ran++; let r; try { r = f(); } catch (e) { r = e.message; } if (r !== true) { fails++; console.log("FAIL " + n + ": " + r); } else console.log("PASS " + n); }
function mk() {
  const d = fs.mkdtempSync(path.join(os.tmpdir(), "bis-"));
  fs.mkdirSync(path.join(d, "tools")); fs.mkdirSync(path.join(d, "data"));
  fs.writeFileSync(path.join(d, "data/input.txt"), "GOOD-CONTENT-GOOD-CONTENT\n");
  const rd = "const fs=require('fs');const s=fs.readFileSync(__dirname+'/../work/input.txt','utf8');";
  fs.writeFileSync(path.join(d, "tools/caught-test.js"), rd + "if(s!=='GOOD-CONTENT-GOOD-CONTENT\\n'){console.log('FAIL input changed');process.exit(1)}console.log('PASS caught');\n");
  fs.writeFileSync(path.join(d, "tools/vacuous-test.js"), "const fs=require('fs');let s='';try{s=fs.readFileSync(__dirname+'/../work/input.txt','utf8')}catch(e){}console.log('PASS vacuous '+s.length);\n");
  fs.writeFileSync(path.join(d, "tools/prefail-test.js"), "const fs=require('fs');fs.readFileSync(__dirname+'/../work/input.txt');console.log('FAIL always');process.exit(1);\n");
  fs.writeFileSync(path.join(d, "tools/unrelated-test.js"), "console.log('PASS unrelated');\n");
  return d;
}
const run = (d, mode, extra) => { const r = spawnSync("bash", [script, "--root", d, "--input", "data/input.txt", "--break", mode].concat(extra || []), { encoding: "utf8", timeout: 120000 }); return { rc: r.status, o: (r.stdout || "") + (r.stderr || "") }; };
for (const mode of ["empty", "truncate", "delete", "garbage"]) {
  check("mode " + mode + ": caught test is caught, vacuous test SURVIVES, pre-failing test is not counted, unrelated test is not run", () => {
    const d = mk(), r = run(d, mode);
    return (r.rc === 1 && /^caught .*caught-test\.js/m.test(r.o) && /^SURVIVES .*vacuous-test\.js/m.test(r.o) && /^PRE-FAIL .*prefail-test\.js/m.test(r.o) && !/unrelated-test/.test(r.o) && /SWEEP data\/input\.txt .*: 2 tests, 1 caught, 1 survive, 1 pre-fail/.test(r.o)) || "rc=" + r.rc + " " + r.o.slice(-500);
  });
}
check("allow file naming the survivor makes the sweep exit 0 and says allowed", () => {
  const d = mk(); fs.writeFileSync(path.join(d, "allow.txt"), "# reason: test only checks the text\ndata/input.txt|empty|tools/vacuous-test.js\n");
  const r = run(d, "empty", ["--allow", path.join(d, "allow.txt")]); return (r.rc === 0 && /^allowed .*vacuous-test\.js/m.test(r.o)) || "rc=" + r.rc + " " + r.o.slice(-300);
});
check("the input is restored after the sweep (the copy is thrown away, the source tree is never touched)", () => { const d = mk(); run(d, "delete"); return fs.readFileSync(path.join(d, "data/input.txt"), "utf8") === "GOOD-CONTENT-GOOD-CONTENT\n" || "source input changed"; });
check("no test mentions the input: exit 0 and a SKIP line", () => { const d = mk(); const r = spawnSync("bash", [script, "--root", d, "--input", "data/other.txt", "--break", "empty"], { encoding: "utf8" }); return (r.status === 0 && /^SKIP /m.test(r.stdout)) || "rc=" + r.status + " " + r.stdout.slice(-200); });
check("unknown break mode exits 2", () => { const r = run(mk(), "explode"); return r.rc === 2 || "rc=" + r.rc; });
console.log((fails ? "FAIL" : "PASS") + " broken-input-sweep-test " + (ran - fails) + "/" + ran);
process.exit(fails ? 1 : 0);
