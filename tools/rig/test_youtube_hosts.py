import os, unittest, importlib.util
here = os.path.dirname(os.path.abspath(__file__))
spec = importlib.util.spec_from_file_location('yh', os.path.join(here, 'youtube-hosts.py')); yh = importlib.util.module_from_spec(spec); spec.loader.exec_module(yh)

class T(unittest.TestCase):
    def setUp(self):
        self.r = yh.parse(open(os.path.join(here, 'sample-logcat.txt')).read().splitlines())
        self.h = {x['host']: x for x in self.r['hosts']}
    def test_is_target(self):
        for h in ['youtube.com', 'www.youtube.com', 'suggestqueries-clients6.youtube.com', 'rr4---sn-2op5q5-52.c.youtube.com']: self.assertTrue(yh.is_target(h), h)
        for h in ['youtubei.googleapis.com', 'i.ytimg.com', 'notyoutube.com', 'youtube.com.evil.org', 'a b.youtube.com', '', 'www.youtube-nocookie.com']: self.assertFalse(yh.is_target(h), h)
    def test_counts(self):
        self.assertEqual(2, self.h['i.ytimg.com']['flows']); self.assertEqual(2, self.h['m.youtube.com']['flows']); self.assertEqual(2, self.h['m.youtube.com']['proxied'])
        self.assertEqual({'home': 1, 'search': 1}, self.h['m.youtube.com']['steps'])
        self.assertEqual({'home': 2}, self.h['i.ytimg.com']['steps'])
    def test_no_sni_and_ech(self):
        self.assertEqual({'home': 1}, self.r['nosni']); self.assertEqual({'cloudflare-ech.com': 1}, self.r['ech'])
        self.assertNotIn('null', self.h)
    def test_verdicts(self):
        v = {k: yh.verdict(x) for k, x in self.h.items()}
        self.assertEqual('ok (target, proxied)', v['suggestqueries-clients6.youtube.com'])
        self.assertEqual('ok (not a target, direct)', v['i.ytimg.com'])
        self.assertTrue(v['rr4---sn-2op5q5-52.c.youtube.com'].startswith('MISMATCH target but proxy replied non-200'))
        self.assertTrue(v['www.youtube.com'].startswith('MISMATCH target but 1 flow(s) went direct'))
        self.assertEqual('ok (not a target, direct)', v['youtubei.googleapis.com'])
    def test_brief_format_and_ended_line_not_counted(self):
        self.assertEqual(1, self.h['youtubei.googleapis.com']['flows']); self.assertEqual(1, self.h['www.youtube.com']['flows'])
    def test_steps_and_table(self):
        self.assertEqual(['(before first step)', 'home', 'search', 'watch'], self.r['steps'])
        md = yh.table(self.r); self.assertIn('| m.youtube.com | 2 | 2 | 0 | 0 | yes | ok (target, proxied) |', md); self.assertIn('mismatches: rr4---sn-2op5q5-52.c.youtube.com, www.youtube.com', md)
    def test_garbage(self):
        self.assertEqual([], yh.parse(['', 'x', 'tcp flow', 'tcp flow 1 first=xB sni=', '\x00' * 5])['hosts'])

if __name__ == '__main__': unittest.main()
