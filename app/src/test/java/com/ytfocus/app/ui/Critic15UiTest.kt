package com.ytfocus.app.ui

import org.junit.Assert.*
import org.junit.Test

/** critic15-ui. NOT COMPILED, NOT RUN (gradle paused); tools/critic15-ui-test.js pins the same source lines and was run. */
class Critic15UiTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun statusIsNeverEmptyWhenTheCertScanStaysUnknown() {
        assertTrue(statusCertFallback(emptyList(), certInstalled = null))
        assertFalse("known and nothing to report: the label shows", statusCertFallback(emptyList(), certInstalled = true))
        assertFalse("rows exist", statusCertFallback(listOf(Attn.CERT_MISSING), certInstalled = null))
    }
}
