import base64, json, os, subprocess, sys, tempfile, unittest
HERE = os.path.dirname(os.path.abspath(__file__))
SCRIPT = os.path.join(HERE, "precheck.py")
GOOD = json.dumps({"schema": 1, "version": 5, "css": "x", "selectors": {}}, indent=2).encode() + b"\n"
SIG = base64.b64encode(b"\x30\x45" + bytes(69))  # 71 bytes, DER-shaped, one line

def run(*args):
    return subprocess.run([sys.executable, SCRIPT, *args], capture_output=True, text=True)

class Precheck(unittest.TestCase):
    def setUp(self):
        self.d = tempfile.TemporaryDirectory(); self.addCleanup(self.d.cleanup)
    def put(self, name, data):
        p = os.path.join(self.d.name, name); open(p, "wb").write(data); return p
    def test_good_file_passes(self):
        r = run(self.put("f.json", GOOD)); self.assertEqual(r.returncode, 0, r.stdout + r.stderr); self.assertIn("PRECHECK OK", r.stdout)
    def test_bom_fails(self):
        self.assertNotEqual(run(self.put("f.json", b"\xef\xbb\xbf" + GOOD)).returncode, 0)
    def test_crlf_fails(self):
        self.assertNotEqual(run(self.put("f.json", GOOD.replace(b"\n", b"\r\n"))).returncode, 0)
    def test_invalid_utf8_fails(self):
        self.assertNotEqual(run(self.put("f.json", GOOD + b"\xff")).returncode, 0)
    def test_double_trailing_newline_fails(self):
        self.assertNotEqual(run(self.put("f.json", GOOD + b"\n")).returncode, 0)
    def test_version_must_be_positive_int(self):
        bad = json.dumps({"schema": 1, "version": "5", "css": "x"}).encode() + b"\n"
        self.assertNotEqual(run(self.put("f.json", bad)).returncode, 0)
    def test_disabled_true_needs_flag(self):
        d = json.dumps({"schema": 1, "version": 5, "css": "x", "disabled": True}).encode() + b"\n"
        p = self.put("f.json", d)
        self.assertNotEqual(run(p).returncode, 0)
        self.assertEqual(run(p, "--allow-disabled").returncode, 0)
    def test_copy_must_be_byte_identical(self):
        a = self.put("a.json", GOOD); b = self.put("b.json", GOOD.replace(b"5", b"6"))
        self.assertNotEqual(run(a, "--same-as", b).returncode, 0)
        self.assertEqual(run(a, "--same-as", self.put("c.json", GOOD)).returncode, 0)
    def test_wrapped_signature_fails(self):
        f = self.put("f.json", GOOD)
        wrapped = SIG[:40] + b"\n" + SIG[40:] + b"\n"
        self.assertNotEqual(run(f, "--sig", self.put("s.sig", wrapped)).returncode, 0)
    def test_one_line_signature_passes(self):
        f = self.put("f.json", GOOD)
        self.assertEqual(run(f, "--sig", self.put("s.sig", SIG)).returncode, 0)
        self.assertEqual(run(f, "--sig", self.put("s2.sig", SIG + b"\n")).returncode, 0)
    def test_non_base64_signature_fails(self):
        self.assertNotEqual(run(self.put("f.json", GOOD), "--sig", self.put("s.sig", b"%%%%")).returncode, 0)
    def _with(self, s, key="css", raw=False):
        body = json.dumps({"schema": 1, "version": 5, "css": "x", key: s} if key != "css" else {"schema": 1, "version": 5, "css": s}, indent=2, ensure_ascii=not raw)
        return self.put("f.json", body.encode() + b"\n")
    def test_refused_characters_fail_escaped_and_raw(self):
        cps = [0x2028, 0x2029, *range(0x202A, 0x202F), *range(0x2066, 0x206A), 0x0000, 0x0085, 0x007F]
        for cp in cps:
            for raw in (False, True):
                for key in ("css", "other"):
                    r = run(self._with("a" + chr(cp) + "b", key, raw))
                    self.assertNotEqual(r.returncode, 0, "U+%04X raw=%s key=%s was accepted" % (cp, raw, key))
                    self.assertIn("U+%04X" % cp, r.stdout)
    def test_lone_surrogate_fails(self):
        self.assertNotEqual(run(self.put("f.json", b'{"schema": 1, "version": 5, "css": "a\\ud800b"}\n')).returncode, 0)
    def test_allowed_format_and_mark_characters_pass(self):
        for cp in [0x200B, 0x200C, 0x200D, 0x200E, 0x200F, 0x00AD, 0x2060, 0xFE0F, 0x0301, 0x1F600]:
            for raw in (False, True):
                r = run(self._with("a" + chr(cp) + "b", "css", raw)); self.assertEqual(r.returncode, 0, "U+%04X raw=%s: %s" % (cp, raw, r.stdout))
    def test_css_may_keep_tab_lf_cr(self):
        self.assertEqual(run(self._with("a\n\tb\r")).returncode, 0)
        self.assertNotEqual(run(self._with("a\tb", "other")).returncode, 0)
if __name__ == "__main__": unittest.main()
