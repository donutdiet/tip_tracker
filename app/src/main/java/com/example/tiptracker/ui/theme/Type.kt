package com.example.tiptracker.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.googlefonts.Font
import androidx.compose.ui.text.googlefonts.GoogleFont
import com.example.tiptracker.R

val provider = GoogleFont.Provider(
    providerAuthority = "com.google.android.gms.fonts",
    providerPackage = "com.google.android.gms",
    certificates = R.array.com_google_android_gms_fonts_certs
)

val bodyFontFamily = FontFamily(
    Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.Medium),
    Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.SemiBold),
    Font(googleFont = GoogleFont("Inter"), fontProvider = provider, weight = FontWeight.Bold),
)

// Bundled rather than downloaded: the copy Google Fonts serves to the device drops the
// "lnum" feature, so Elo scores would render in uneven old-style figures.
@OptIn(ExperimentalTextApi::class)
val displayFontFamily = FontFamily(
    playfairFont(FontWeight.Normal),
    playfairFont(FontWeight.Bold),
)

@OptIn(ExperimentalTextApi::class)
private fun playfairFont(weight: FontWeight) = Font(
    resId = R.font.playfair_display,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight))
)

val numberFontFamily = FontFamily(
    Font(googleFont = GoogleFont("JetBrains Mono"), fontProvider = provider, weight = FontWeight.Normal),
    Font(googleFont = GoogleFont("JetBrains Mono"), fontProvider = provider, weight = FontWeight.Bold),
)

// Default Material 3 typography values
val baseline = Typography()

// Extensions
val Typography.titleLargeMono : TextStyle get() = titleLarge.copy(
    fontFamily = numberFontFamily,
    fontWeight = FontWeight.Bold
)
val Typography.titleMediumMono : TextStyle get() = titleMedium.copy(
    fontFamily = numberFontFamily,
    fontWeight = FontWeight.SemiBold
)
val Typography.titleSmallMono : TextStyle get() = titleSmall.copy(
    fontFamily = numberFontFamily,
    fontWeight = FontWeight.Medium
)

val AppTypography = Typography(
    // Playfair Display — large hero text only
    displayLarge = baseline.displayLarge.playfair(),
    displayMedium = baseline.displayMedium.playfair(),
    displaySmall = baseline.displaySmall.playfair(),

    headlineLarge = baseline.headlineLarge.playfair(),
    headlineMedium = baseline.headlineMedium.playfair(),
    headlineSmall = baseline.headlineSmall.playfair(),

    // Inter — everything functional
    titleLarge = baseline.titleLarge.copy(
        fontFamily = bodyFontFamily,
        fontWeight = FontWeight.Bold
    ),
    titleMedium = baseline.titleMedium.copy(
        fontFamily = bodyFontFamily,
        fontWeight = FontWeight.SemiBold
    ),
    titleSmall = baseline.titleSmall.copy(
        fontFamily = bodyFontFamily,
        fontWeight = FontWeight.Medium
    ),

    bodyLarge = baseline.bodyLarge.copy(
        fontFamily = bodyFontFamily,
        fontWeight = FontWeight.Medium
    ),
    bodyMedium = baseline.bodyMedium.copy(fontFamily = bodyFontFamily),
    bodySmall = baseline.bodySmall.copy(fontFamily = bodyFontFamily),

    labelLarge = baseline.labelLarge.copy(
        fontFamily = bodyFontFamily,
        fontWeight = FontWeight.Medium
    ),
    labelMedium = baseline.labelMedium.copy(fontFamily = bodyFontFamily),
    labelSmall = baseline.labelSmall.copy(fontFamily = bodyFontFamily),
)
/**
 * Playfair Display with lining figures ("lnum"): its default digits are old-style, so some
 * drop below the baseline and numbers like Elo scores look uneven.
 */
private fun TextStyle.playfair() = copy(fontFamily = displayFontFamily, fontFeatureSettings = "lnum")
