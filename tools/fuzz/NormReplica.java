import java.io.*; import java.nio.charset.StandardCharsets; import java.nio.file.*; import java.text.Normalizer; import java.util.*; import java.util.regex.*;
/* Java replica of JsonFilter.norm (Kotlin, app/src/main/java/com/ytfocus/app/inject/JsonFilter.kt) on the JVM (java.text.Normalizer, String.toLowerCase(ROOT)). NOT the Kotlin compiled code, and NOT Android ICU. */
public class NormReplica {
  static final Pattern WS_RE = Pattern.compile("[\\s\\u00a0\\u1680\\u2000-\\u200a\\u2028\\u2029\\u202f\\u205f\\u3000]+");  // Kotlin Regex: \s is ASCII-only
  static final Pattern LONG_MARKS = Pattern.compile("\\p{M}{17,}");
  static final Pattern CF_RE = Pattern.compile("\\p{Cf}+");
  static final Pattern MARK_RUN = Pattern.compile("(\\P{M})(\\p{M}+)|^\\p{M}+");
  static final Pattern KEEP = Pattern.compile("(?![\\p{IsLatin}\\p{IsGreek}\\p{IsCyrillic}])\\p{L}");
  static String foldMarks(String t) {
    Matcher m = MARK_RUN.matcher(t); StringBuilder sb = new StringBuilder(); int last = 0;
    while (m.find()) { sb.append(t, last, m.start()); String b = m.group(1); String r;
      if (b == null) r = ""; else if (KEEP.matcher(b).matches()) { String ms = m.group(2); r = ms.codePointCount(0, ms.length()) > 16 ? b + ms.substring(0, ms.offsetByCodePoints(0, 16)) : m.group(); } else r = b;
      sb.append(r); last = m.end(); }
    sb.append(t, last, t.length()); return sb.toString(); }
  static boolean ws(char c) { return Character.isWhitespace(c) || Character.isSpaceChar(c); }  // Kotlin Char.isWhitespace
  static String ktrim(String s) { int i = 0, j = s.length(); while (i < j && ws(s.charAt(i))) i++; while (j > i && ws(s.charAt(j - 1))) j--; return s.substring(i, j); }
  static String norm(String s) {
    String t = Normalizer.normalize(foldMarks(CF_RE.matcher(s).replaceAll("")), Normalizer.Form.NFKD);
    t = CF_RE.matcher(t).replaceAll(""); t = foldMarks(t); t = Normalizer.normalize(t, Normalizer.Form.NFC);
    t = t.replace('đ', 'd').replace('Đ', 'd').replace('ð', 'd').replace('Ð', 'd');
    t = t.toLowerCase(Locale.ROOT).replace("\u00DF", "ss").replace('\u03C2', '\u03C3').replace('\u2018', '\'').replace('\u2019', '\'').replace('\u201B', '\'').replace('\u2032', '\'')
      .replace('\u201C', '"').replace('\u201D', '"').replace('\u201F', '"');
    return ktrim(WS_RE.matcher(t).replaceAll(" ")); }
  static String dec(String h) { StringBuilder b = new StringBuilder(); for (int i = 0; i + 4 <= h.length(); i += 4) b.append((char) Integer.parseInt(h.substring(i, i + 4), 16)); return b.toString(); }
  static String enc(String s) { StringBuilder b = new StringBuilder(); for (char c : s.toCharArray()) b.append(String.format("%04x", (int) c)); return b.toString(); }
  public static void main(String[] a) throws Exception {
    List<String> in = Files.readAllLines(Paths.get(a[0]), StandardCharsets.US_ASCII); StringBuilder out = new StringBuilder();
    for (String l : in) { String x = dec(l); boolean un = x.codePoints().anyMatch(c -> Character.getType(c) == Character.UNASSIGNED); out.append(un ? "SKIP" : enc(norm(x))).append('\n'); }  /* chars the JDK (Unicode 15) does not know: V8 may, so they are not compared */
    Files.write(Paths.get(a[1]), out.toString().getBytes(StandardCharsets.US_ASCII)); }
}
