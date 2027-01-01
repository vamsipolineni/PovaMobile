package com.pova.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.pova.ui.R

/** One font file in every weight pova uses. Letters it does not have, such as Hindi and Telugu, come from the phone. */
@OptIn(ExperimentalTextApi::class)
private fun family(file: Int, vararg more: FontVariation.Setting) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.SemiBold, FontWeight.Bold, FontWeight.ExtraBold).map {
        Font(file, it, variationSettings = FontVariation.Settings(FontVariation.weight(it.weight), *more))
    },
)

private val inter = family(R.font.inter_var)
private val googleSans = family(R.font.google_sans_flex, FontVariation.Setting("ROND", 0f))
private val roundSans = family(R.font.google_sans_flex, FontVariation.Setting("ROND", 100f))
private val roboto = family(R.font.roboto_flex)

/** The letters of the app. [display] is for headings and titles in words, [body] for everything else. Subtitles have their own. */
enum class AppFont(val label: String, val display: FontFamily, val body: FontFamily) {
    ORIGINAL("Pova Original", inter, inter),
    ROUNDED("Rounded", roundSans, roboto),
    GOOGLE_SANS("Google Sans Flex", googleSans, googleSans),
    SYSTEM("System default", FontFamily.Default, FontFamily.Default);

    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } ?: ORIGINAL }
}

val LocalAppFont = staticCompositionLocalOf { AppFont.ORIGINAL }
val PovaDisplayFont: FontFamily @Composable @ReadOnlyComposable get() = LocalAppFont.current.display
/** The example of the subtitles looks the same with any app font. */
internal val ExampleFont = inter
