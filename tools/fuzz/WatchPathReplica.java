// Replica of proxy/ProxyServer.kt parseAuthority (+ parseAuthorityRaw, validAuthorityHost) and inject/FilterConfig.kt isTarget, run on cases made by watch-path-fuzz.py.
// Kotlin String.trim() = isWhitespace||isSpaceChar both ends; substringBefore/After = indexOf(':'); lowercase() = toLowerCase(Locale.ROOT); Regex.matches = full match.
// Input: one case per line, comma separated UTF-16 code units in decimal (empty line = empty string). Output: host|port|target for parseAuthority, then target for isTarget(raw).
import java.io.*; import java.util.*; import java.util.regex.Pattern;
public class WatchPathReplica {
  static boolean ws(char c) { return Character.isWhitespace(c) || Character.isSpaceChar(c); }
  static String ktrim(String s) { int i = 0, j = s.length(); while (i < j && ws(s.charAt(i))) i++; while (j > i && ws(s.charAt(j - 1))) j--; return s.substring(i, j); }
  static Integer port(String t) { if (t.isEmpty()) return 443; boolean d = t.length() <= 5; for (int i = 0; d && i < t.length(); i++) if (t.charAt(i) < '0' || t.charAt(i) > '9') d = false; if (!d) return null; int v = Integer.parseInt(t); return v >= 1 && v <= 65535 ? v : null; }
  static boolean valid(String h, boolean v6) { if (h.isEmpty()) return true; if (h.length() > 253) return false; for (char c : h.toCharArray()) { boolean ok = v6 ? ((c >= '0' && c <= '9') || (c >= 'a' && c <= 'f') || (c >= 'A' && c <= 'F') || c == ':' || c == '.') : ((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '.' || c == '-' || c == '_'); if (!ok) return false; } return true; }
  static Object[] raw(String authority) { String a = ktrim(authority);
    if (a.startsWith("[")) { int end = a.indexOf(']'); if (end < 0) return new Object[]{ "", 443 }; String host = a.substring(1, end), rest = a.substring(end + 1);
      Integer p = rest.isEmpty() ? Integer.valueOf(443) : rest.startsWith(":") ? port(rest.substring(1)) : null; return p == null ? new Object[]{ "", 443 } : new Object[]{ host, p }; }
    int c = a.indexOf(':'); String host = c < 0 ? a : a.substring(0, c); Integer p = c >= 0 ? port(a.substring(c + 1)) : Integer.valueOf(443); return p == null ? new Object[]{ "", 443 } : new Object[]{ host, p }; }
  static Object[] parseAuthority(String authority) { Object[] r = raw(authority); String h = (String) r[0]; return new Object[]{ valid(h, ktrim(authority).startsWith("[")) ? h : "", r[1] }; }
  static final Pattern HOST_OK = Pattern.compile("[a-z0-9_-]+(\\.[a-z0-9_-]+)*");
  static boolean isTarget(String host) { for (int i = 0; i < host.length(); i++) if (host.charAt(i) > 127) return false;   /* FIX: lowercase() turns U+212A (Kelvin sign) into ASCII k */
    String h = host.toLowerCase(Locale.ROOT); if (h.endsWith(".")) h = h.substring(0, h.length() - 1); if (h.length() > 253 || !HOST_OK.matcher(h).matches()) return false; return h.equals("youtube.com") || h.endsWith(".youtube.com"); }
  static String dec(String line) { if (line.isEmpty()) return ""; StringBuilder b = new StringBuilder(); for (String t : line.split(",")) b.append((char) Integer.parseInt(t)); return b.toString(); }
  static String enc(String s) { StringBuilder b = new StringBuilder(); for (int i = 0; i < s.length(); i++) { if (i > 0) b.append(','); b.append((int) s.charAt(i)); } return b.toString(); }
  public static void main(String[] a) throws Exception {
    BufferedReader in = new BufferedReader(new InputStreamReader(new FileInputStream(a[0]), "UTF-8")); PrintWriter out = new PrintWriter(new FileWriter(a[1])); String l;
    while ((l = in.readLine()) != null) { String s = dec(l); Object[] r = parseAuthority(s); String h = (String) r[0];
      out.println(enc(h) + "|" + r[1] + "|" + (!h.isEmpty() && isTarget(h) ? 1 : 0) + "|" + (isTarget(s) ? 1 : 0)); }
    out.close(); }
}
