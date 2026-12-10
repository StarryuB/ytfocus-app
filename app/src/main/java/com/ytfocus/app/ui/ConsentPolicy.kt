package com.ytfocus.app.ui

import android.app.Activity

enum class ConsentResult { GRANTED, DENIED }

/** Result of the VPN consent dialog: only RESULT_OK grants; RESULT_CANCELED (the user refused) and anything else is a refusal. */
object ConsentPolicy {
    fun of(resultCode: Int): ConsentResult = if (resultCode == Activity.RESULT_OK) ConsentResult.GRANTED else ConsentResult.DENIED
}
