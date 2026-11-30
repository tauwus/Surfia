package com.ayomancing.surfia.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.ayomancing.surfia.R

// Both fonts are variable fonts (res/font), so each weight is a variation of one file.
@OptIn(ExperimentalTextApi::class)
private fun variableFamily(resId: Int, vararg weights: FontWeight) = FontFamily(
    weights.map { w ->
        Font(
            resId = resId,
            weight = w,
            variationSettings = FontVariation.Settings(FontVariation.weight(w.weight)),
        )
    }
)

/** Main app font, used on the dashboard screens (Home, Data Anak, Profil, …). */
val InterFamily = variableFamily(
    R.font.inter,
    FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold,
)

/** Used in Figma on the onboarding and auth screens (Welcome, Login, Register). */
val ArimoFamily = variableFamily(
    R.font.arimo,
    FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold,
)

private fun inter(size: Int, weight: FontWeight, lineHeight: Int? = null) = TextStyle(
    fontFamily = InterFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = (lineHeight ?: (size * 1.25f).toInt()).sp,
)

/**
 * Arimo text styles, for the onboarding/auth screens and the components built on them
 * (text fields, buttons, headers). Colors are left unset; pass `color` where needed.
 */
object ArimoStyles {
    private fun arimo(size: Float, weight: FontWeight = FontWeight.Normal, lineHeight: Float? = null) = TextStyle(
        fontFamily = ArimoFamily,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = (lineHeight ?: (size * 1.15f)).sp,
    )

    val heading = arimo(24f, FontWeight.Bold, lineHeight = 30f)   // "Notifikasi", "Selamat Datang"
    val title = arimo(18f, FontWeight.Bold, lineHeight = 28f)     // card titles: "Daftar Akun Surfia"
    val button = arimo(18f, FontWeight.Bold)                      // "Masuk", "Daftar Sekarang"
    val field = arimo(15f)                                        // text typed in a field
    val body = arimo(14f, lineHeight = 20f)                       // body copy, tab labels
    val label = arimo(12f)                                        // field labels, footer links
    val small = arimo(11f)                                        // chips: "Kategori: Perjudian"
    val caption = arimo(10f)                                      // subtitles, "Lupa kata sandi?"
}

// Type scale, from the sizes used in the Figma screens.
val Typography = Typography(
    headlineSmall = inter(24, FontWeight.Bold, lineHeight = 32), // "Selamat Datang"
    titleLarge = inter(18, FontWeight.Bold),                      // "Surfia", page titles
    titleMedium = inter(15, FontWeight.SemiBold),                 // "Hi, Naruto", section titles
    titleSmall = inter(12, FontWeight.SemiBold),                  // list item titles (domains)
    bodyLarge = inter(15, FontWeight.Normal),                     // input text, dropdown value
    bodyMedium = inter(14, FontWeight.Normal, lineHeight = 20),   // body copy, tabs
    bodySmall = inter(11, FontWeight.Normal),                     // dates under the greeting
    labelLarge = inter(18, FontWeight.Bold),                      // primary buttons ("Masuk")
    labelMedium = inter(12, FontWeight.Normal),                   // secondary links
    labelSmall = inter(10, FontWeight.Normal),                    // field labels, captions, nav labels
)
