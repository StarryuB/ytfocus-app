// Seeded fuzz of Topics.parse / toJson / mergeText / compile (replica of inject/Topics.kt on org.json 20240303; Android's org.json differs in leniency: NOT the real runtime)
// plus the KeywordText replica from KeywordInputFuzz (same directory, same package-less compile).
import org.json.*; import java.util.*;
public class TopicsFuzz {
  static class T { String name; boolean show, enabled; List<String> kw, ch; String preset, id;
    T(String n, boolean s, boolean e, List<String> k, List<String> c, String p, String i) { name = n; show = s; enabled = e; kw = k; ch = c; preset = p; id = i; }
    boolean sameContent(T o) { return name.equals(o.name) && show == o.show && enabled == o.enabled && kw.equals(o.kw) && ch.equals(o.ch) && preset.equals(o.preset); } }
  static final int MAX_TOPICS = 100, MAX_SCAN = 1000, MAX_NAME = 200, MAX_PRESET = 64, MAX_ID = 64, MAX_COMPILED = 20000, MAX_COMPILED_CHARS = 256 * 1024;
  static String capCp(String x, int n) { return KeywordInputFuzz.cut(x, n); }
  static String ktrim(String s) { int i = 0, j = s.length(); while (i < j && (Character.isWhitespace(s.charAt(i)) || Character.isSpaceChar(s.charAt(i)))) i++; while (j > i && (Character.isWhitespace(s.charAt(j - 1)) || Character.isSpaceChar(s.charAt(j - 1)))) j--; return s.substring(i, j); }
  static List<String> list(JSONObject o, String k) { JSONArray arr = o.optJSONArray(k); List<String> r = new ArrayList<>(); if (arr == null) return r;
    for (int i = 0; i < arr.length(); i++) { Object v = arr.opt(i); if (v instanceof String) { String l = KeywordInputFuzz.line((String) v); if (!l.isEmpty()) r.add(l); if (r.size() >= 2000 * 50) break; } }
    return r.size() > 2000 ? new ArrayList<>(r.subList(0, 2000)) : r; }
  static String str(JSONObject o, String k, int n) { Object v = o.opt(k); return capCp(v instanceof String ? (String) v : "", n); }
  static List<T> parse(String s) {
    if (s == null || s.trim().isEmpty()) return new ArrayList<>();
    try { int st = 0; while (st < s.length() && s.charAt(st) == '\uFEFF') st++; JSONArray a = new JSONArray(s.substring(st));
      Set<String> seen = new HashSet<>(); List<T> out = new ArrayList<>();
      for (int i = 0; i < Math.min(a.length(), MAX_SCAN) && out.size() < MAX_TOPICS; i++) { JSONObject o = a.optJSONObject(i); if (o == null) continue;
        String id = ktrim(str(o, "id", MAX_ID)); if (id.isEmpty() || !seen.add(id)) { id = "L" + i; int k = 0; while (!seen.add(id)) id = "L" + i + "-" + (++k); }
        out.add(new T(str(o, "name", MAX_NAME), o.optBoolean("show", false), o.optBoolean("enabled", true), list(o, "keywords"), list(o, "channels"), str(o, "preset", MAX_PRESET), id)); }
      return out; } catch (Throwable e) { return null; } }
  static String toJson(List<T> l) { JSONArray a = new JSONArray(); for (T t : l) a.put(new JSONObject().put("name", t.name).put("show", t.show).put("enabled", t.enabled).put("keywords", new JSONArray(t.kw)).put("channels", new JSONArray(t.ch)).put("preset", t.preset).put("id", t.id)); return a.toString(); }
  static String cleanName(String s) { return KeywordInputFuzz.trimPad(s.replaceAll("[\\r\\n\\t\\u000B\\u000C\\u0085\\u2028\\u2029\\u00A0\\u2007\\u202F]+", " ").replaceAll(" {2,}", " ")); }
  static List<String> mapLine(List<String> l) { List<String> r = new ArrayList<>(); for (String x : l) { String y = KeywordInputFuzz.line(x); if (!y.isEmpty()) r.add(y); if (r.size() >= 2000) break; } return r; }
  static T merge(T st, String name, List<String> kw, List<String> ch) { return new T(capCp(cleanName(name), MAX_NAME), st.show, st.enabled, mapLine(kw), mapLine(ch), st.preset, st.id); }
  static List<String> capChars(List<String> l) { long used = 0; int n = 0; for (String s : l) { used += s.length() + 3; if (used > MAX_COMPILED_CHARS) break; n++; } return n == l.size() ? l : l.subList(0, n); }
  static List<String>[] compile(List<String> base, List<T> topics) { List<T> on = new ArrayList<>(); for (T t : topics) if (t.enabled) on.add(t);
    List<String> hk = new ArrayList<>(base), hc = new ArrayList<>(), sk = new ArrayList<>(), sc = new ArrayList<>();
    for (T t : on) if (!t.show) { hk.addAll(t.kw); hc.addAll(t.ch); } else { sk.addAll(t.kw); sc.addAll(t.ch); }
    @SuppressWarnings("unchecked") List<String>[] r = new List[]{ capChars(hk.subList(0, Math.min(hk.size(), MAX_COMPILED))), capChars(hc.subList(0, Math.min(hc.size(), MAX_COMPILED))), capChars(sk.subList(0, Math.min(sk.size(), MAX_COMPILED))), capChars(sc.subList(0, Math.min(sc.size(), MAX_COMPILED))) }; return r; }

  static Random R; static int fails = 0, sepNotes = 0; static Map<String, Integer> kinds = new TreeMap<>();
  static void bad(String kind, String m, String in) { fails++; kinds.merge(kind, 1, Integer::sum); if (kinds.get(kind) <= 3) System.out.println("FAIL [" + kind + "] " + m + " input=" + KeywordInputFuzz.esc(in.length() > 200 ? in.substring(0, 200) + "..(" + in.length() + ")" : in)); }
  static String rs() { switch (R.nextInt(8)) { case 0: return ""; case 1: return KeywordInputFuzz.noise(1 + R.nextInt(6)); case 2: return "kw" + R.nextInt(50); case 3: return " " + KeywordInputFuzz.noise(2) + " "; case 4: return "a\nb"; case 5: return "Việt Nam"; default: return KeywordInputFuzz.noise(1 + R.nextInt(30)); } }
  static String jstr(String s) { return JSONObject.quote(s); }
  static String jval(int depth) { switch (R.nextInt(depth > 3 ? 6 : 9)) { case 0: return "null"; case 1: return String.valueOf(R.nextInt(100)); case 2: return R.nextBoolean() ? "true" : "false"; case 3: return "\"" + "x".repeat(R.nextInt(5)) + "\""; case 4: return jstr(rs()); case 5: return "1e999";
      case 6: { StringBuilder b = new StringBuilder("["); int n = R.nextInt(6); for (int i = 0; i < n; i++) { if (i > 0) b.append(','); b.append(jval(depth + 1)); } return b.append(']').toString(); }
      case 7: return jobj(depth + 1, false); default: return "{}"; } }
  static String jobj(int depth, boolean topic) { StringBuilder b = new StringBuilder("{"); String[] keys = { "name", "show", "enabled", "keywords", "channels", "preset", "id", "x" }; boolean f = true;
    for (String k : keys) { if (R.nextInt(10) < 2) continue; if (!f) b.append(','); f = false; b.append('"').append(k).append("\":");
      if (!topic) { b.append(jval(depth)); continue; }
      switch (k) { case "name": case "preset": case "id": b.append(R.nextInt(8) == 0 ? jval(depth) : jstr(R.nextInt(10) == 0 ? "dup" : rs())); break;
        case "show": case "enabled": b.append(R.nextInt(6) == 0 ? jval(depth) : (R.nextBoolean() ? "true" : "false")); break;
        default: { if (R.nextInt(8) == 0) { b.append(jval(depth)); break; } StringBuilder a = new StringBuilder("["); int n = R.nextInt(R.nextInt(30) == 0 ? 2500 : 8); for (int i = 0; i < n; i++) { if (i > 0) a.append(','); a.append(R.nextInt(10) == 0 ? jval(depth + 1) : jstr(rs())); } b.append(a).append(']'); } } }
    return b.append('}').toString(); }
  static String doc() { int m = R.nextInt(20); if (m == 0) return KeywordInputFuzz.noise(R.nextInt(20)); if (m == 1) return "\uFEFF" + doc2(); if (m == 2) return "[" .repeat(R.nextInt(3000)); return doc2(); }
  static String doc2() { StringBuilder b = new StringBuilder("["); int n = R.nextInt(R.nextInt(40) == 0 ? 1200 : 6); for (int i = 0; i < n; i++) { if (i > 0) b.append(','); b.append(R.nextInt(8) == 0 ? jval(1) : jobj(1, true)); } return b.append(']').toString(); }
  static boolean hasSep(String s) { return KeywordInputFuzz.SPLIT.matcher(s).find(); }

  static void check(String in) {
    try {
      List<T> p = parse(in); if (p == null) return;
      if (p.size() > MAX_TOPICS) bad("cap", "more than 100 topics", in);
      Set<String> ids = new HashSet<>();
      for (T t : p) {
        if (t.id.isEmpty() || !ids.add(t.id)) bad("id", "empty/duplicate id " + KeywordInputFuzz.esc(t.id), in);
        if (t.id.codePointCount(0, t.id.length()) > MAX_ID + 8 + 5) bad("id", "id too long", in);
        if (t.name.codePointCount(0, t.name.length()) > MAX_NAME) bad("cap", "name over 200", in);
        if (t.kw.size() > 2000 || t.ch.size() > 2000) bad("cap", "list over 2000", in);
        for (String k : t.kw) { if (k.isEmpty() || !k.equals(KeywordInputFuzz.line(k))) bad("line", "stored keyword not a fixed point of line()", in); }
        for (String k : t.ch) { if (k.isEmpty() || !k.equals(KeywordInputFuzz.line(k))) bad("line", "stored channel not a fixed point of line()", in); }
        /* the editor shows the list as text (joined with \n) and saves lines() of it: an element holding a separator splits into two keywords */
        if (!KeywordInputFuzz.lines(String.join("\n", t.kw)).equals(t.kw) && t.kw.stream().noneMatch(TopicsFuzz::hasSep)) bad("editor", "keywords change when shown in the box and read back (no separator inside)", in);
        for (String k : t.kw) if (hasSep(k)) { sepNotes++; break; }
      }
      String j = toJson(p); List<T> q = parse(j);
      if (q == null || q.size() != p.size()) { bad("roundtrip", "toJson/parse changes the topic count", in); return; }
      for (int i = 0; i < p.size(); i++) { if (!p.get(i).sameContent(q.get(i)) || !p.get(i).id.equals(q.get(i).id)) { bad("roundtrip", "topic " + i + " differs after toJson/parse", in); break; } }
      if (!toJson(q).equals(j)) bad("roundtrip", "toJson(parse(toJson)) not stable", in);
      /* mergeText: applies pending text, keeps mode/enabled/preset/id, idempotent, survives store */
      if (!p.isEmpty()) { T st = p.get(R.nextInt(p.size())); List<String> k2raw = new ArrayList<>(); int n = R.nextInt(6); for (int i = 0; i < n; i++) k2raw.add(rs()); List<String> k2 = KeywordInputFuzz.lines(String.join("\n", k2raw)); String nm = rs();
        T m = merge(st, nm, k2, st.ch); T m2 = merge(m, m.name, m.kw, m.ch);
        if (!m.sameContent(m2)) bad("merge", "mergeText not idempotent", in);
        if (m.show != st.show || m.enabled != st.enabled || !m.preset.equals(st.preset) || !m.id.equals(st.id)) bad("merge", "mergeText changed mode/enabled/preset/id", in);
        List<T> one = new ArrayList<>(); one.add(m); List<T> back = parse(toJson(one)); if (back == null || back.size() != 1 || !back.get(0).sameContent(m)) bad("merge", "merged topic changes after store/read", in);
        /* every non-empty line the user typed survives (lines() are what the editor passes) */
        List<String> typed = KeywordInputFuzz.lines(String.join("\n", k2)); if (!m.kw.equals(typed.stream().map(KeywordInputFuzz::line).filter(x -> !x.isEmpty()).toList())) bad("merge", "merged keywords differ from the lines typed", in); }
      /* compile */
      List<String>[] c = compile(new ArrayList<>(), p);
      for (List<String> l : c) { long used = 0; for (String s : l) used += s.length() + 3; if (l.size() > MAX_COMPILED || used > MAX_COMPILED_CHARS) bad("compile", "compiled list over its cap", in); }
    } catch (Throwable t) { bad("throw", t.toString(), in); }
  }
  public static void main(String[] a) throws Exception {
    long seed = a.length > 0 ? Long.parseLong(a[0]) : 1; R = new Random(seed); KeywordInputFuzz.R = new Random(seed * 31 + 7); int N = a.length > 1 ? Integer.parseInt(a[1]) : 5000;
    for (int i = 0; i < N; i++) check(doc());
    check(""); check("   "); check("[]"); check("null"); check("{}"); check("[null,1,\"x\",{},[]]"); check("[{\"keywords\":[\"a\\nb\"]}]"); check("[{\"keywords\":[\"a\\u2028b\"]}]");
    { StringBuilder b = new StringBuilder("["); for (int i = 0; i < 300; i++) { if (i > 0) b.append(','); b.append("{\"name\":\"t").append(i).append("\",\"id\":\"same\",\"keywords\":[\"k").append(i).append("\"]}"); } check(b.append(']').toString()); }
    { StringBuilder b = new StringBuilder("[{\"keywords\":["); for (int i = 0; i < 5000; i++) { if (i > 0) b.append(','); b.append("\"").append("w".repeat(190)).append(i).append("\""); } check(b.append("]}]").toString()); }
    { StringBuilder b = new StringBuilder("["); for (int i = 0; i < 100; i++) { if (i > 0) b.append(','); b.append("{\"keywords\":["); for (int j = 0; j < 2000; j++) { if (j > 0) b.append(','); b.append("\"").append("q".repeat(150)).append(j).append("\""); } b.append("]}"); } check(b.append(']').toString()); }
    System.out.println("seed=" + seed + " docs=" + N + " fails=" + fails + " " + kinds + " (note: topics whose stored keyword holds a separator, only reachable by hand-edited JSON: " + sepNotes + ")");
    System.exit(fails == 0 ? 0 : 1);
  }
}
