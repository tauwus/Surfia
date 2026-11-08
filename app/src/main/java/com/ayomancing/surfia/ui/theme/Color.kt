package com.ayomancing.surfia.ui.theme

import androidx.compose.ui.graphics.Color

// Surfia palette, taken from Figma: "High Fidelity" → "Collor Pallete" (node 280:1902).
// Names follow the Figma swatch labels. In the status triads, "Dc" is the light tint,
// "Pm" the strong main color, and "Text" the dark text color drawn on the tint.

// Brand
val SurfiaPrimary = Color(0xFF1E40AF)      // PRIMARY
val SurfiaBgStart = Color(0xFFBFDBFE)      // BG START: onboarding/auth backgrounds
val SurfiaDecoration = Color(0xFFCEE4FF)   // DECORATION: background squiggles/blobs

// Surfaces and lines
val SurfiaCardInCard = Color(0xFFF1F5F9)   // CARD IN CARD: a card nested inside a card
val SurfiaStrokeCic = Color(0xFFAEB8C5)    // STROKE CIC: input and card borders
val SurfiaBackground = Color(0xFFE2E8F0)   // BACKGROUND: grey screen background
val SurfiaSurfaceMuted = Color(0xFFEEF2F6)
val SurfiaWhite = Color(0xFFFFFFFF)
val SurfiaBorder = Color(0xFFE2E8F0)

// Text
val SurfiaTextPrimary = Color(0xFF0F172A)
val SurfiaTextSecondary = Color(0xFF64748B)

// Status: Savior OFF (amber)
val SurfiaDcOff = Color(0xFFFEF3C7)
val SurfiaPmOff = Color(0xFFFFAD2A)
val SurfiaPmOffText = Color(0xFF915F0A)

// Status: Savior ON / positive (green)
val SurfiaDcOn = Color(0xFFD1FAE5)
val SurfiaPmOn = Color(0xFF10B981)

// Colors used across screens that aren't in the Figma palette frame
val SurfiaTextStrong = Color(0xFF404040)     // headings and body on grey screens
val SurfiaTextMuted = Color(0xFF737373)      // secondary labels
val SurfiaTextHint = Color(0xFF939393)       // timestamps in lists
val SurfiaTextWarm = Color(0xFF4A3525)       // titles on the Pilih Pengguna / Pilih Anak cards
val SurfiaDividerSoft = Color(0xFFECE8E8)    // card borders and dividers on Data Anak
val SurfiaAccentAmber = Color(0xFFFFBF00)    // left edge of pending notification cards
val SurfiaInfoContainer = Color(0xFFE0F2FE)  // icon tile behind "Orang Tua"
val SurfiaPositiveTint = Color(0xFFE5F6FD)   // circle behind positive (smile) activity icons
val SurfiaNegativeTint = Color(0xFFFCE5E8)   // circle behind negative (frown) activity icons
val SurfiaSegmentBorder = Color(0xFFA8A8A8)  // segmented tab outline

// Status: blocked / negative (red)
val SurfiaBlockedDc = Color(0xFFFFE4E6)
val SurfiaBlockedPm = Color(0xFFEF4444)
val SurfiaBlockedText = Color(0xFFA42828)
