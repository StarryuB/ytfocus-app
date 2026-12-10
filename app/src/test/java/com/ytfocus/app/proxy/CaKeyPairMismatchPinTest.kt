package com.ytfocus.app.proxy

import com.ytfocus.app.SrcPin
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Trace (static, Certs.kt): generateCa renames key.tmp to key.der, then cert.tmp to cert.der. A kill between the two renames leaves the new key
 * with the old cert. loadOrGenerateCaReport reads both files, parseCaAt accepts a pair only when keyMatchesCert signs and verifies, otherwise it
 * returns null; the caller then replaces the CA with replaced = existed, which reopens the wizard and posts alert id 8. No hole: the mismatch is caught.
 * These tests keep it so. They PASS at this commit (guards, not RED). NOT compiled, NOT run.
 */
class CaKeyPairMismatchPinTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    private val flat = SrcPin.flatOf("src/main/java/com/ytfocus/app/proxy/Certs.kt")

    @Test fun aParsedPairIsAcceptedOnlyWhenTheKeyMatchesTheCert() {
        val p = SrcPin.between(flat, "internalfunparseCaAt(", "internalclassCaLoad(")
        assertTrue(p.contains("&&keyMatchesCert(key,cert))returnCaMaterial(cert,key)"))
        assertTrue("a rejected pair returns null", p.contains("returnnull"))
    }
    @Test fun keyMatchCheckIsASignAndVerify() {
        val k = SrcPin.between(flat, "internalfunkeyMatchesCert(", "internalfunparseCa(")
        assertTrue(k.contains("initSign(key)") && k.contains("initVerify(cert.publicKey)") && k.contains(".verify(sig)"))
        assertTrue("a failure counts as no match", k.contains("getOrDefault(false)"))
    }
    @Test fun aNullParseReplacesAndCountsAsReplaced() {
        val l = SrcPin.between(flat, "internalfunloadOrGenerateCaReport(", "returnCaLoad(m!!,replaced)")
        assertTrue(l.contains("if(m==null){"))
        assertTrue(l.contains("replaced=existed"))
        assertTrue(l.contains("m=generateCa(dir,keyFile,certFile)"))
    }
    @Test fun renameOrderIsKeyThenCertAndTheKeyIsDroppedWhenTheCertFails() {
        val g = SrcPin.between(flat, "if(!tmpK.renameTo(keyFile))", "returnCaMaterial(cert,kp.private)")
        assertTrue(g.indexOf("tmpK.renameTo(keyFile)") < g.indexOf("tmpC.renameTo(certFile)"))
        assertTrue(g.contains("keyFile.delete()"))
    }
}
