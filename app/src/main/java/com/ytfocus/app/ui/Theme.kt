package com.ytfocus.app.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.ytfocus.app.R

/* Palette and type follow Hex (MIT, (c) 2026 Christopher Langton). Inter: SIL OFL 1.1. */


@OptIn(ExperimentalTextApi::class)
val inter = FontFamily(*listOf(400, 500, 600, 700).map { w ->
    Font(R.font.inter_variable, weight = FontWeight(w),
        variationSettings = FontVariation.Settings(FontVariation.weight(w)))
}.toTypedArray())

private fun TextStyle.inInter() = copy(fontFamily = inter, fontFeatureSettings = "tnum")

val ytfTypography = Typography().run {
    copy(
        displayLarge = displayLarge.inInter(), displayMedium = displayMedium.inInter(),
        displaySmall = displaySmall.inInter(), headlineLarge = headlineLarge.inInter(),
        headlineMedium = headlineMedium.inInter(), headlineSmall = headlineSmall.inInter(),
        titleLarge = titleLarge.inInter(), titleMedium = titleMedium.inInter(),
        titleSmall = titleSmall.inInter(), bodyLarge = bodyLarge.inInter(),
        bodyMedium = bodyMedium.inInter(), bodySmall = bodySmall.inInter(),
        labelLarge = labelLarge.inInter(), labelMedium = labelMedium.inInter(),
        labelSmall = labelSmall.inInter()
    )
}

@Composable
fun YTFocusTheme(content: @Composable () -> Unit) {
    val page = colorResource(R.color.page); val ink = colorResource(R.color.ink)
    val sheet = colorResource(R.color.sheet); val quiet = colorResource(R.color.quiet)
    val outline = colorResource(R.color.rule)
    val scheme = if (isSystemInDarkTheme())
        darkColorScheme(primary = ink, onPrimary = page, background = page, onBackground = ink,
            surface = page, onSurface = ink, surfaceVariant = sheet, onSurfaceVariant = quiet,
            outline = outline, secondary = quiet, onSecondary = page)
    else
        lightColorScheme(primary = ink, onPrimary = page, background = page, onBackground = ink,
            surface = page, onSurface = ink, surfaceVariant = sheet, onSurfaceVariant = quiet,
            outline = outline, secondary = quiet, onSecondary = page)
    MaterialTheme(colorScheme = scheme, typography = ytfTypography) {
        /* inside MaterialTheme, which sets its own ripple: a visible keyboard focus ring replaces it */
        androidx.compose.runtime.CompositionLocalProvider(
            androidx.compose.foundation.LocalIndication provides FocusRingIndication(ink), content = content)
    }
}
