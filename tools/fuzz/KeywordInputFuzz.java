// Seeded fuzz of KeywordText (replica, see notes) with noisy pastes. Replica of app/src/main/java/com/ytfocus/app/inject/KeywordText.kt:
//  Kotlin Char.isWhitespace() = Character.isWhitespace || Character.isSpaceChar; CharCategory = Character.getType; Regex.split keeps trailing empties (Pattern.split(s,-1));
//  String.trim(pred) works on UTF-16 units; lowercase() = toLowerCase(ROOT). NOT the real Kotlin: Kotlin itself is not run.
import java.nio.charset.StandardCharsets; import java.text.Normalizer; import java.util.*; import java.util.regex.Pattern; import java.io.*;
public class KeywordInputFuzz {
  static final Pattern SPLIT = Pattern.compile("\\r\\n|[\\n\\r\\u000B\\u000C\\u0085\\u2028\\u2029]");
  static final int MAX_LINES = 2000, MAX_LINE_CHARS = 200;
  static boolean pad(char c) { int t = Character.getType(c);
    return Character.isWhitespace(c) || Character.isSpaceChar(c) || c == '\u00A0' || c == '\u2007' || c == '\u202F' || c == '\u200B' || c == '\uFEFF' || c == '\u2060' || t == Character.CONTROL || t == Character.FORMAT; }
  static String trimPad(String s) { int i = 0, j = s.length(); while (i < j && pad(s.charAt(i))) i++; while (j > i && pad(s.charAt(j - 1))) j--; return s.substring(i, j); }
  static boolean joins(int cp) { int t = Character.getType(cp);
    return t == Character.NON_SPACING_MARK || t == Character.ENCLOSING_MARK || t == Character.COMBINING_SPACING_MARK || cp == 0x200D || (cp >= 0xFE00 && cp <= 0xFE0F) || (cp >= 0x1F3FB && cp <= 0x1F3FF) || (cp >= 0xE0020 && cp <= 0xE007F); }
  static String cut(String l, int max) {
    if (l.length() <= max || l.codePointCount(0, l.length()) <= max) return l;
    int hard = l.offsetByCodePoints(0, max), e = hard;
    while (e > 0 && e < l.length() && (joins(l.codePointAt(e)) || l.codePointBefore(e) == 0x200D)) e = l.offsetByCodePoints(e, -1);
    return l.substring(0, e == 0 ? hard : e); }
  /* cut falls back to a hard cut when backing off reaches 0 (the whole line is one cluster, e.g. 100k combining marks): by design, trimPad drops a trailing ZWJ afterwards */
  static boolean hasBoundary(String l) { int e = l.offsetByCodePoints(0, MAX_LINE_CHARS); while (e > 0 && e < l.length() && (joins(l.codePointAt(e)) || l.codePointBefore(e) == 0x200D)) e = l.offsetByCodePoints(e, -1); return e != 0; }
  static List<String> nonEmpty(String s) { List<String> r = new ArrayList<>(); for (String x : SPLIT.split(s, -1)) { String t = trimPad(x); if (!t.isEmpty()) r.add(t); } return r; }
  static List<String> lines(String s) { List<String> r = new ArrayList<>(); List<String> all = nonEmpty(s);
    for (int i = 0; i < Math.min(all.size(), MAX_LINES); i++) { String c = trimPad(cut(all.get(i), MAX_LINE_CHARS)); if (!c.isEmpty()) r.add(c); } return r; }
  static String clamp(String s) { return String.join("\n", lines(s)); }
  static boolean overLimit(String s) { List<String> all = nonEmpty(s); if (all.size() > MAX_LINES) return true; for (String x : all) if (!cut(x, MAX_LINE_CHARS).equals(x)) return true; return false; }
  static String line(String s) { return trimPad(cut(trimPad(s), MAX_LINE_CHARS)); }
  static String key(String l) { return Normalizer.normalize(l, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replace("\u00DF", "ss").replace('\u03C2', '\u03C3')
      .replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201B', '\'').replace('\u2032', '\'').replaceAll("\\s+", " "); }
  static List<String> dedupe(List<String> ls) { Set<String> seen = new HashSet<>(); List<String> r = new ArrayList<>(); for (String l : ls) if (seen.add(key(l))) r.add(l); return r; }
  static String storeRoundTrip(String s) { return new String(s.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8); } // DataStore/protobuf: UTF-8, a lone surrogate becomes '?'

  static Random R; static int fails = 0;
  static void bad(String m, String in) { fails++; if (fails <= 12) System.out.println("FAIL " + m + " input=" + esc(in.length() > 160 ? in.substring(0, 160) + "..(" + in.length() + ")" : in)); }
  static String esc(String s) { StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) b.append(c >= 32 && c < 127 ? String.valueOf(c) : String.format("\\u%04x", (int) c)); return b.toString(); }
  static final String[] ATOMS = { "a", "b", "xyz", "hello", "Việt Nam", "Vie\u0323\u0302\u0302t", "tie\u0302\u0301ng", "\u0111\u1ed3ng", "NUL\u0000x", "\u0000", "\u200b", "\u200c", "\u200d", "\u200e", "\u200f", "\u2060", "\ufeff", "\u00ad",
    "\u0301", "\u0323\u0302\u0301", "e\u0301", "\u05d0\u05d1\u05d2", "\u0627\u0644\u0639\u0631\u0628\u064a\u0629", "\u202e", "\u202b", "\u202c", "\u2067", "\u2069", "\ud83d\ude00", "\ud83d\udc68\u200d\ud83d\udc69\u200d\ud83d\udc67", "\ud83c\uddfb\ud83c\uddf3", "\ud83d\udc4d\ud83c\udffd", "\u2764\ufe0f", "\udb40\udc67",
    "\r", "\n", "\r\n", "\n\r", "\u2028", "\u2029", "\u0085", "\u000b", "\u000c", "\t", " ", "  ", "\u00a0", "\u3000", "\u2007", "\u202f", "\u0007", "\u001f", "\u001c", "\ud800", "\udc00", "!", "=", "^", " !x", "=x", "\uff01", "\u00df", "\u03c2" };
  static String noise(int atoms) { StringBuilder b = new StringBuilder(); for (int i = 0; i < atoms; i++) b.append(ATOMS[R.nextInt(ATOMS.length)]); return b.toString(); }
  static String repeat(String s, int n) { StringBuilder b = new StringBuilder(s.length() * n); for (int i = 0; i < n; i++) b.append(s); return b.toString(); }

  static void check(String in) {
    try {
      List<String> L = lines(in), L0 = nonEmpty(in);
      String c = clamp(in);
      if (L.size() > MAX_LINES) bad("more than 2000 lines " + L.size(), in);
      for (String l : L) {
        if (l.isEmpty() || !l.equals(trimPad(l))) bad("stored line empty or not trimmed", l);
        if (l.codePointCount(0, l.length()) > MAX_LINE_CHARS) bad("line over 200 cp", l);
        if (SPLIT.matcher(l).find()) bad("stored line contains a separator", l);
      }
      if (!lines(c).equals(L)) bad("lines(clamp(s)) != lines(s) (not stable)", in);
      if (!clamp(c).equals(c)) bad("clamp not idempotent", in);
      /* the box shows what is stored: a second paste of the stored text changes nothing and overLimit is false for it */
      if (overLimit(c)) bad("overLimit(clamp(s)) is true", in);
      /* no valid keyword lost: every short line among the first 2000 survives, in order */
      int oi = 0; List<String> keep = new ArrayList<>();
      for (int i = 0; i < Math.min(L0.size(), MAX_LINES); i++) { String x = L0.get(i); if (x.codePointCount(0, x.length()) <= MAX_LINE_CHARS) keep.add(x); }
      for (String k : keep) { while (oi < L.size() && !L.get(oi).equals(k)) oi++; if (oi >= L.size()) { bad("a valid short keyword was lost: " + esc(k), in); break; } oi++; }
      /* overLimit true exactly when something is dropped or cut */
      boolean changed = L0.size() > MAX_LINES; for (String x : L0) if (!cut(x, MAX_LINE_CHARS).equals(x)) changed = true;
      if (changed != overLimit(in)) bad("overLimit disagrees with itself", in);
      /* cut: a prefix, ends on a cluster boundary, never half a surrogate pair that was whole in the input */
      for (String x : L0) { String y = cut(x, MAX_LINE_CHARS);
        if (!x.startsWith(y)) bad("cut is not a prefix", x);
        if (y.length() < x.length() && y.length() > 0 && hasBoundary(x)) {
          char last = y.charAt(y.length() - 1);
          if (Character.isHighSurrogate(last) && Character.isLowSurrogate(x.charAt(y.length()))) bad("cut splits a surrogate pair", x);
          if (x.codePointAt(y.length()) != 0 && joins(x.codePointAt(y.length()))) bad("cut leaves a combining mark/joiner of the cluster behind", x);
          if (y.codePointBefore(y.length()) == 0x200D) bad("cut ends on ZWJ", x);
        } }
      /* store round trip (UTF-8): the stored text reads back to the same lines unless a lone surrogate was in it */
      boolean lone = false; for (int i = 0; i < c.length(); i++) { char ch = c.charAt(i); if (Character.isHighSurrogate(ch) && i + 1 < c.length() && Character.isLowSurrogate(c.charAt(i + 1))) i++; else if (Character.isSurrogate(ch)) lone = true; }
      if (!lone && !lines(storeRoundTrip(c)).equals(L)) bad("store round trip changes the lines", in);
      if (lone && lines(storeRoundTrip(c)).size() > L.size()) bad("lone surrogate round trip adds lines", in);
      /* dedupe */
      List<String> d = dedupe(L); if (!dedupe(d).equals(d)) bad("dedupe not idempotent", in);
      if (d.size() > L.size()) bad("dedupe grew", in);
      /* line() agrees with lines() on one separator-free line */
      if (L0.size() == 1 && !in.contains("\n") && !in.contains("\r")) { String one = L.isEmpty() ? "" : L.get(0); if (!line(in).equals(one) && !SPLIT.matcher(trimPad(in)).find()) bad("line() != lines()[0]: " + esc(line(in)) + " vs " + esc(one), in); }
    } catch (Throwable t) { bad("threw " + t, in); }
  }
  public static void main(String[] a) throws Exception {
    long seed = a.length > 0 ? Long.parseLong(a[0]) : 1; R = new Random(seed); int N = a.length > 1 ? Integer.parseInt(a[1]) : 20000;
    Set<String> dump = new LinkedHashSet<>();
    for (int i = 0; i < N; i++) { String in = noise(1 + R.nextInt(40)); check(in); if (a.length > 2 && i < 6000) dump.addAll(lines(in)); }
    if (a.length > 2) { StringBuilder j = new StringBuilder("["); boolean f = true; for (String l : dump) { if (!f) j.append(','); f = false; j.append('"'); for (char ch : l.toCharArray()) { if (ch == '"' || ch == '\\' || ch < 32 || ch >= 127) j.append(String.format("\\u%04x", (int) ch)); else j.append(ch); } j.append('"'); } j.append(']'); try (FileWriter w = new FileWriter(a[2])) { w.write(j.toString()); } }
    for (int i = 0; i < 300; i++) check(noise(200 + R.nextInt(800)));
    // structured big cases
    check(repeat("a", 100_000)); check(repeat("a\u0301", 100_000)); check(repeat("\u0301", 100_000)); check("x" + repeat("\u200d", 100_000)); check(repeat("\ud83d\udc68\u200d", 50_000));
    check(repeat("kw\r", 3000)); check(repeat("kw\n", 3000)); check(repeat("kw\r\n", 3000)); check(repeat("kw" + "\u2028", 3000)); check(repeat("k\u0000w\n", 3000));
    { StringBuilder b = new StringBuilder(); for (int i = 0; i < 3000; i++) b.append("kw").append(i).append(i % 3 == 0 ? "\r\n" : i % 3 == 1 ? "\r" : "\n"); check(b.toString()); }
    { StringBuilder b = new StringBuilder(); for (int i = 0; i < 2100; i++) b.append("\u200b\n").append("k").append(i).append("\n"); check(b.toString()); }
    for (String lead : new String[]{ "\u0301", "\u200d", "\ufe0f", "\udb40\udc67", "\u20e3" }) for (int n : new int[]{ 198, 199, 200, 201, 202 }) { check(repeat("a", n) + lead); check(repeat("a", n) + lead + lead); check(repeat("\ud83d\ude00", n) + lead); check(repeat("a", n - 1) + "\ud83d\udc68\u200d\ud83d\udc69" + lead); }
    // over-limit exact counts
    { StringBuilder b = new StringBuilder(); for (int i = 0; i < 2001; i++) b.append("k").append(i).append("\n"); String s = b.toString(); if (lines(s).size() != 2000 || !overLimit(s) || !lines(s).get(1999).equals("k1999")) bad("2001 lines not cut to 2000", ""); }
    { StringBuilder b = new StringBuilder(); for (int i = 0; i < 2000; i++) b.append("k").append(i).append("\n"); String s = b.toString(); if (lines(s).size() != 2000 || overLimit(s)) bad("2000 lines is not exactly the limit", ""); }
    System.out.println("seed=" + seed + " cases=" + N + "+" + "structured fails=" + fails);
    System.exit(fails == 0 ? 0 : 1);
  }
}
