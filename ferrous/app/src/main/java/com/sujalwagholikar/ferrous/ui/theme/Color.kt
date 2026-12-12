package com.sujalwagholikar.ferrous.ui.theme

import androidx.compose.ui.graphics.Color

// Brand constants, lifted directly from the logo/splash SVG so the app
// chrome and the splash animation never visually clash.
val FerrousOrange = Color(0xFFC25E0D)       // splash accent / logo "Fe" highlight
val FerrousCharcoal = Color(0xFF1C1D21)     // logo's dark glyph color, slightly lifted from pure #111215
val FerrousOffWhite = Color(0xFFF3F3EF)     // splash glyph color / light-theme background

// ---- Dark theme (primary identity — matches splash/logo directly) ----
val DarkBackground = Color(0xFF111215)      // exact splash background
val DarkSurface = Color(0xFF1C1D21)
val DarkSurfaceElevated = Color(0xFF26272C)
val DarkOnBackground = Color(0xFFF3F3EF)
val DarkOnSurfaceMuted = Color(0xFFA3A3AA)
val DarkOutline = Color(0xFF3A3B40)

// ---- Light theme ----
val LightBackground = Color(0xFFFAFAF8)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceElevated = Color(0xFFF1F1EE)
val LightOnBackground = Color(0xFF111215)
val LightOnSurfaceMuted = Color(0xFF6B6B70)
val LightOutline = Color(0xFFE0E0DC)

// ---- Shared semantic colors (same in both themes — orange is the one
//      constant the brand keeps regardless of light/dark) ----
val AccentOrange = FerrousOrange
val AccentOrangeMuted = Color(0xFFE08A4A)
val ErrorRed = Color(0xFFD64545)
val SuccessGreen = Color(0xFF3FA66B)
