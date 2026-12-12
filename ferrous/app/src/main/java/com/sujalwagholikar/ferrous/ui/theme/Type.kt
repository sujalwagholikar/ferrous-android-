package com.sujalwagholikar.ferrous.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.sujalwagholikar.ferrous.R

/**
 * Three-family system, deliberately used for distinct jobs rather than
 * mixed freely:
 *
 *   - Geist       -> UI chrome: nav labels, buttons, body text, metadata,
 *                    settings rows. Geist is a geometric grotesk built for
 *                    screen UI, so it carries all the "functional" text.
 *   - Fraunces    -> Expressive display type: Home screen section headers
 *                    ("Made for you", "Recently played"), onboarding
 *                    headlines. Fraunces is a warm, slightly editorial
 *                    serif with real personality at large sizes, which is
 *                    where Spotify/Apple Music-style apps earn their
 *                    "designed" feeling rather than looking templated.
 *   - Instrument Serif -> the single most prominent moment only: the
 *                    Now Playing screen's track title. One serif display
 *                    face reserved for one job reads as intentional; using
 *                    it everywhere would read as a font demo.
 *
 * Font files are NOT bundled here (variable/static .ttf binaries aren't
 * something this environment can author) — drop the actual font files
 * into app/src/main/res/font/ with the exact names referenced below
 * before building. See docs/FONTS.md for exact download sources
 * (Google Fonts serves all three).
 */

private val GeistFamily = FontFamily(
    Font(R.font.geist_regular, FontWeight.Normal),
    Font(R.font.geist_medium, FontWeight.Medium),
    Font(R.font.geist_semibold, FontWeight.SemiBold),
    Font(R.font.geist_bold, FontWeight.Bold),
)

private val FrauncesFamily = FontFamily(
    Font(R.font.fraunces_regular, FontWeight.Normal),
    Font(R.font.fraunces_medium, FontWeight.Medium),
    Font(R.font.fraunces_semibold, FontWeight.SemiBold),
)

private val InstrumentSerifFamily = FontFamily(
    Font(R.font.instrument_serif_regular, FontWeight.Normal),
)

object FerrousFonts {
    val geist = GeistFamily
    val fraunces = FrauncesFamily
    val instrumentSerif = InstrumentSerifFamily
}

val FerrousTypography = Typography(
    // --- Geist: functional UI text ---
    bodyLarge = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
    titleMedium = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontFamily = GeistFamily, fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),

    // --- Fraunces: section headlines (Home screen rows, onboarding) ---
    headlineLarge = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.SemiBold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.SemiBold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.Medium, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontFamily = FrauncesFamily, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 26.sp),

    // --- Instrument Serif: reserved for the Now Playing track title only ---
    displayLarge = TextStyle(fontFamily = InstrumentSerifFamily, fontWeight = FontWeight.Normal, fontSize = 34.sp, lineHeight = 40.sp),
    displayMedium = TextStyle(fontFamily = InstrumentSerifFamily, fontWeight = FontWeight.Normal, fontSize = 28.sp, lineHeight = 34.sp),
)
