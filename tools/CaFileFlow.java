// Replica of the FILE flow of Certs.kt loadOrGenerateCaReport/generateCa (real java.io.File operations; the CA content is irrelevant here).
// Case: an unusable CA pair is on disk (the user's installed copy no longer matches anyway), the replacement fails once (disk full, simulated by a
// directory named cert.tmp), the app is started again. Does the second start still report that an existing CA was replaced (wizard reopens)?
import java.io.*; import java.nio.file.*;
public class CaFileFlow {
  static void generate(File d, File keyFile, File certFile) throws IOException {
    File tmpK = new File(d, "key.tmp"), tmpC = new File(d, "cert.tmp");
    Files.write(tmpK.toPath(), new byte[]{1, 2, 3});
    Files.write(tmpC.toPath(), new byte[]{4, 5, 6});            // throws when cert.tmp is a directory
    if (!tmpK.renameTo(keyFile)) throw new IOException("key");
    if (!tmpC.renameTo(certFile)) throw new IOException("cert");
  }
  static boolean[] load(File d, boolean fixed) throws IOException {   // {threw, replacedFlag}
    File key = new File(d, "key.der"), cert = new File(d, "cert.der");
    boolean existed = key.exists() || cert.exists();
    boolean usable = false;                                          // the stored pair does not parse / match
    boolean replaced = existed;
    if (!usable) { if (!fixed) { key.delete(); cert.delete(); } generate(d, key, cert); }
    return new boolean[]{ false, replaced };
  }
  public static void main(String[] a) throws Exception {
    boolean bad = false;
    for (boolean fixed : new boolean[]{ false, true }) {
      File d = Files.createTempDirectory("caflow").toFile();
      Files.write(new File(d, "key.der").toPath(), new byte[]{9}); Files.write(new File(d, "cert.der").toPath(), new byte[]{9});
      new File(d, "cert.tmp").mkdirs();
      try { load(d, fixed); System.out.println("first start unexpectedly ok"); } catch (IOException e) { /* replacement failed once */ }
      new File(d, "cert.tmp").delete();
      boolean[] r = load(d, fixed);
      System.out.println((fixed ? "fixed " : "old   ") + ": second start reports replacedExisting=" + r[1] + (r[1] ? "" : "  (wizard NOT reopened although the installed CA is gone)"));
      if (!fixed && r[1]) bad = true; if (fixed && !r[1]) bad = true;
    }
    System.exit(bad ? 1 : 0);
  }
}
