// Replica with the REAL BouncyCastle + JDK PKIX of Certs.kt (no name-constraint section: the JDK validator ignores a trust anchor's constraints unless TrustAnchor is given them): generateCa/forgeLeaf (same builders and extensions), parseCa's validity check,
// Certs.stale(). Kotlin itself is not run (gradle paused). Run: javac --add-exports java.base/sun.security.util=ALL-UNNAMED -cp bcprov:bcpkix:bcutil MitmSelfCheck.java; java --add-exports ... -cp ...:. MitmSelfCheck
import org.bouncycastle.asn1.x500.X500Name;
import org.bouncycastle.asn1.x509.*;
import org.bouncycastle.cert.jcajce.*;
import org.bouncycastle.operator.jcajce.JcaContentSignerBuilder;
import java.math.BigInteger;
import java.security.*;
import java.security.cert.CertPath; import java.security.cert.CertPathValidator; import java.security.cert.CertificateExpiredException; import java.security.cert.CertificateFactory; import java.security.cert.CertificateNotYetValidException; import java.security.cert.PKIXParameters; import java.security.cert.TrustAnchor; import java.security.cert.X509Certificate;
import java.util.*;

public class MitmSelfCheck {
  static final long DAY = 24L * 3600 * 1000;
  static X509Certificate ca; static PrivateKey caKey; static KeyPair leafKp;
  static void gen(long nowMs) throws Exception {
    SecureRandom rnd = new SecureRandom();
    KeyPairGenerator g = KeyPairGenerator.getInstance("RSA"); g.initialize(2048); KeyPair kp = g.genKeyPair();
    X500Name name = new X500Name("CN=YTFocus CA 1234abcd");
    JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(name, new BigInteger(128, rnd), new Date(nowMs - DAY), new Date(nowMs + 730 * DAY), name, kp.getPublic());
    b.addExtension(Extension.basicConstraints, true, new BasicConstraints(true));
    b.addExtension(Extension.keyUsage, true, new KeyUsage(KeyUsage.keyCertSign | KeyUsage.cRLSign));
    b.addExtension(Extension.nameConstraints, true, new NameConstraints(new GeneralSubtree[]{new GeneralSubtree(new GeneralName(GeneralName.dNSName, "youtube.com"))}, null));
    ca = new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(kp.getPrivate()))); caKey = kp.getPrivate();
    KeyPairGenerator e = KeyPairGenerator.getInstance("EC"); e.initialize(new java.security.spec.ECGenParameterSpec("secp256r1")); leafKp = e.genKeyPair();
  }
  static X509Certificate forge(String host, long nowMs) throws Exception {
    JcaX509v3CertificateBuilder b = new JcaX509v3CertificateBuilder(ca, new BigInteger(128, new SecureRandom()), new Date(nowMs - DAY),
      new Date(Math.min(nowMs + 90 * DAY, ca.getNotAfter().getTime())), new X500Name("CN=" + host), leafKp.getPublic());
    b.addExtension(Extension.subjectAlternativeName, false, new GeneralNames(new GeneralName(GeneralName.dNSName, host)));
    return new JcaX509CertificateConverter().getCertificate(b.build(new JcaContentSignerBuilder("SHA256withRSA").build(caKey)));
  }
  static String validate(X509Certificate leaf, String host, long atMs) {
    try {
      CertPath path = CertificateFactory.getInstance("X.509").generateCertPath(List.of(leaf));
      PKIXParameters p = new PKIXParameters(Set.of(new TrustAnchor(ca, null))); p.setRevocationEnabled(false); p.setDate(new Date(atMs));
      CertPathValidator.getInstance("PKIX").validate(path, p);
      sun.security.util.HostnameChecker.getInstance(sun.security.util.HostnameChecker.TYPE_TLS).match(host, leaf);
      return "OK";
    } catch (Exception e) { return e.getClass().getSimpleName() + (e.getMessage() == null ? "" : ": " + e.getMessage().replaceAll("\\s+", " ")); }
  }
  static String lab(char c, int n) { return String.valueOf(c).repeat(n); }
  public static void main(String[] a) throws Exception {
    long T = System.currentTimeMillis(); gen(T);
    int bad = 0;
    String long253 = lab('a', 63) + "." + lab('b', 63) + "." + lab('c', 63) + "." + lab('d', 40) + ".youtube.com";
    String[] hosts = { "youtube.com", "m.youtube.com", "www.youtube.com", "xn--80ak6aa92e.youtube.com", lab('a', 63) + ".youtube.com", long253 };
    System.out.println("host length of the long case: " + long253.length());
    for (String h : hosts) { String r = validate(forge(h, T), h, T); System.out.println((r.equals("OK") ? "PASS " : "FAIL ") + "leaf for " + (h.length() > 40 ? h.length() + "-char host" : h) + " : " + r); if (!r.equals("OK")) bad++; }
    // leaf window against a device clock that moved
    X509Certificate leaf = forge("m.youtube.com", T);
    for (long[] c : new long[][]{ {-DAY / 2}, {-2 * DAY}, {-30 * DAY}, {60 * DAY}, {100 * DAY} }) {
      String r = validate(leaf, "m.youtube.com", T + c[0]); System.out.println("INFO cached leaf, browser clock " + (c[0] / DAY) + " d (" + (c[0] / (DAY / 24)) + " h) from forge time: " + r); }
    // parseCa: cert.checkValidity() at load time. Old = as in Certs.kt; fixed = only the end date decides.
    System.out.println("--- CA load at a clock that differs from the one the CA was made at (creation = T, notBefore = T-1d, notAfter = T+730d)");
    for (long off : new long[]{ -2 * DAY, -400 * DAY, 0, 100 * DAY, 800 * DAY }) {
      long now = T + off; String oldR, newR;
      try { ca.checkValidity(new Date(now)); oldR = "kept"; } catch (CertificateExpiredException e) { oldR = "REPLACED (expired)"; } catch (CertificateNotYetValidException e) { oldR = "REPLACED (not yet valid)"; }
      try { ca.checkValidity(new Date(Math.max(now, ca.getNotBefore().getTime()))); newR = "kept"; } catch (CertificateExpiredException e) { newR = "REPLACED (expired)"; }
      System.out.println("clock " + (off / DAY) + " d: old " + oldR + " | fixed " + newR);
    }
  }
}
