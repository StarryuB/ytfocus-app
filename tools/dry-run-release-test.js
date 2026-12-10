// Offline check of tools/filters/dry-run-release.sh: bash -n always; the run itself when a ytfocus-filters clone is found (else SKIP, still exit 0).
const { spawnSync } = require("child_process"); const path = require("path");
const s = path.join(__dirname, "filters", "dry-run-release.sh");
let r = spawnSync("bash", ["-n", s], { encoding: "utf8" });
if (r.status !== 0) { console.log("FAIL bash -n\n" + r.stderr); process.exit(1); }
r = spawnSync("bash", [s], { encoding: "utf8", timeout: 120000 });
if (r.status === 2) { console.log("SKIPPED: dry run not run, " + r.stdout.trim().replace(/\s+/g, " ")); process.exit(0); }
if (r.status !== 0) { console.log("FAIL dry run\n" + r.stdout + r.stderr); process.exit(1); }
console.log("PASS dry-run-release.sh (syntax and run)");
