package com.ytfocus.app.ui

import com.ytfocus.app.R
import org.junit.Assert.assertEquals
import org.junit.Test

class CaStepsResTest {
    @get:org.junit.Rule val testTimeout = com.ytfocus.app.TestTimeoutRule()
    @Test fun honorGetsHonorSteps() =
        assertEquals(R.string.ca_steps_honor, caStepsRes(34, "HONOR", "honor"))

    @Test fun androidFourteenPlusGetsNestedPathSteps() =
        assertEquals(R.string.setup_cert_steps_14, caStepsRes(34, "samsung", "samsung"))

    @Test fun androidElevenToThirteenGetsFlatPathSteps() {
        for (sdk in 30..33)
            assertEquals("sdk $sdk", R.string.setup_cert_steps, caStepsRes(sdk, "google", "pixel"))
    }
}
