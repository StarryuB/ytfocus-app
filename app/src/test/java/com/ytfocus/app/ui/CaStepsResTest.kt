package com.ytfocus.app.ui

import com.ytfocus.app.R
import org.junit.Assert.assertEquals
import org.junit.Test

class CaStepsResTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun honorGetsHonorSteps() =
        assertEquals(R.string.ca_steps_honor, caStepsRes(34, "HONOR", "honor"))

    /* the app opens the nested Settings page itself on 13+, so step 1 is the item on that page */
    @Test fun androidThirteenPlusGetsFlatPathStepsWhenTheNestedPageOpens() {
        for (sdk in 33..36) for ((m, b) in listOf("google" to "pixel", "samsung" to "samsung"))
            assertEquals("sdk $sdk $m", R.string.setup_cert_steps, caStepsRes(sdk, m, b))
    }

    /* a 13+ build without the nested activity falls back to the Security page, where More security settings comes first */
    @Test fun androidThirteenPlusGetsNestedPathStepsAfterTheFallback() {
        for (sdk in 33..36)
            assertEquals("sdk $sdk", R.string.setup_cert_steps_14, caStepsRes(sdk, "samsung", "samsung", nestedPageOpened = false))
    }

    @Test fun androidElevenToTwelveGetsFlatPathSteps() {
        for (sdk in 30..32) for (nested in listOf(true, false))
            assertEquals("sdk $sdk nested=$nested", R.string.setup_cert_steps, caStepsRes(sdk, "google", "pixel", nestedPageOpened = nested))
    }
}
