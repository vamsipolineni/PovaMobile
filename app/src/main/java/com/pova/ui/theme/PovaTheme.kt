package com.pova.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import androidx.compose.ui.graphics.lerp
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.pova.ui.R
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb

/** What pova's colours come from. [accent] is null where they follow the artwork or the reader's own choice. */
enum class PovaLook(val label: String, val note: String, val accent: Color?) {
    ARTWORK("Artwork", "Follows the poster on screen", null),
    MIDNIGHT("Midnight", "True black, easy on the battery", Color(0xFFE9ECF2)),
    AURORA("Aurora", "Blue and violet glow", Color(0xFF8FA8FF)),
    EMBER("Ember", "Red and copper, like the logo", Color(0xFFFF7458)),
    FROST("Frost", "Cool silver", Color(0xFFCFE3F2)),
    CUSTOM("Your colour", "Any colour you like", null),
}

/** How much the phone has to draw. The layouts are the same in each. */
enum class Effects(val label: String) { AUTOMATIC("Automatic"), FULL("Full"), LIGHT("Light") }

@Immutable
data class PovaColors(
    val look: PovaLook,
    val background: Color,
    val card: Color,
    val cardElevated: Color,
    val navBar: Color,
    val accent: Color,
    val onAccent: Color,
    val textPrimary: Color = Color.White,
    val textSecondary: Color = Color(0x99FFFFFF),
    val textMuted: Color = Color(0x66FFFFFF),
    /** What pop-ups, menus and the dock are tinted with. */
    val glassTint: Color = lerp(accent, Color.Black, 0.76f),
    /** From clear (0) to tinted (1). Null when surfaces are solid. */
    val glass: Float? = 1f,
    /** Soft lights behind every page: top left, right, bottom left. Empty when the artwork lights the page. */
    val glow: List<Color> = emptyList(),
    /** For weak phones and battery saver: no live blur, no glow behind Home, short animations. */
    val light: Boolean = false,
)

val PresetAccents = listOf(
    Color(0xFF48B861), // PoVa Green
    Color(0xFFC87E52), // Copper Logo
    Color(0xFFFFFFFF), // White
    Color(0xFFF59E0B), // Amber
    Color(0xFF3B82F6), // Blue
    Color(0xFFEF4444), // Red
    Color(0xFFA855F7), // Purple
    Color(0xFF14B8A6), // Teal
)


/** How long colours and the picture behind Home take to change with the film. */
internal const val ARTWORK_FADE_MS = 520

/** The accent on its way to a new artwork. Read it only while drawing: composing a page for every step makes it stutter. */
val LocalLiveAccent = staticCompositionLocalOf<androidx.compose.runtime.State<Color>?> { null }

// Tracked per reader: the accent changes with the artwork, and only what shows it should redraw.
val LocalPovaColors = compositionLocalOf {
    PovaColors(
        look = PovaLook.ARTWORK, background = Color.Black, card = Color(0xFF111214), cardElevated = Color(0xFF1A1C1F),
        navBar = Color(0xFF050506), accent = Color(0xFF48B861), onAccent = Color(0xFF151319),
    )
}

@OptIn(ExperimentalTextApi::class)
val PovaDisplayFont = FontFamily(
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(500),
            FontVariation.Setting("opsz", 36f),
            FontVariation.Setting("SOFT", 50f),
            FontVariation.Setting("WONK", 0f),
        ),
    ),
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(600),
            FontVariation.Setting("opsz", 48f),
            FontVariation.Setting("SOFT", 50f),
            FontVariation.Setting("WONK", 0f),
        ),
    ),
    Font(
        resId = R.font.fraunces_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(
            FontVariation.weight(700),
            FontVariation.Setting("opsz", 72f),
            FontVariation.Setting("SOFT", 40f),
            FontVariation.Setting("WONK", 0f),
        ),
    ),
)

@OptIn(ExperimentalTextApi::class)
val PovaBodyFont = FontFamily(
    Font(
        resId = R.font.plus_jakarta_sans_var,
        weight = FontWeight.Normal,
        variationSettings = FontVariation.Settings(FontVariation.weight(400)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_var,
        weight = FontWeight.Medium,
        variationSettings = FontVariation.Settings(FontVariation.weight(500)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_var,
        weight = FontWeight.SemiBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(600)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_var,
        weight = FontWeight.Bold,
        variationSettings = FontVariation.Settings(FontVariation.weight(700)),
    ),
    Font(
        resId = R.font.plus_jakarta_sans_var,
        weight = FontWeight.ExtraBold,
        variationSettings = FontVariation.Settings(FontVariation.weight(800)),
    ),
)

private val PovaTypography = Typography(
    displayLarge = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 40.sp, lineHeight = 44.sp, letterSpacing = (-0.8).sp),
    displayMedium = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 34.sp, lineHeight = 38.sp, letterSpacing = (-0.6).sp),
    displaySmall = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
    headlineLarge = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineMedium = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.Medium, fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.35).sp),
    headlineSmall = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.Medium, fontSize = 20.sp, lineHeight = 24.sp, letterSpacing = (-0.25).sp),
    titleLarge = TextStyle(fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp, letterSpacing = (-0.25).sp),
    titleMedium = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp),
    titleSmall = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.Normal, fontSize = 14.5.sp, lineHeight = 21.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.5.sp, letterSpacing = 0.sp),
    bodySmall = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.Normal, fontSize = 11.5.sp, lineHeight = 16.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.Bold, fontSize = 13.5.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, lineHeight = 15.sp, letterSpacing = 0.15.sp),
    labelSmall = TextStyle(fontFamily = PovaBodyFont, fontWeight = FontWeight.Bold, fontSize = 10.sp, lineHeight = 13.sp, letterSpacing = 0.35.sp),
)

private fun Color.deepSurfaceTone(satScale: Float, minSat: Float, maxSat: Float, value: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.rgb((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()),
        hsv,
    )
    if (hsv[1] < 0.08f) {
        hsv[1] = 0f
    } else {
        hsv[1] = (hsv[1] * satScale).coerceIn(minSat, maxSat)
    }
    hsv[2] = value
    return Color(android.graphics.Color.HSVToColor(hsv))
}

private fun Color.balanceAccent(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(
        android.graphics.Color.rgb((red * 255).toInt(), (green * 255).toInt(), (blue * 255).toInt()),
        hsv,
    )
    // Gently soften overly punchy peach/orange skin-tone skew so warm backdrops harmonize with yellow/white logos
    if (hsv[0] in 12f..38f && hsv[1] > 0.45f) {
        hsv[1] = (hsv[1] * 0.92f).coerceAtMost(0.74f)
        hsv[2] = hsv[2].coerceIn(0.76f, 0.96f)
        return Color(android.graphics.Color.HSVToColor(hsv))
    }
    return this
}

/** [seed] is the artwork's colour, or the reader's own one for [PovaLook.CUSTOM]. The other looks bring theirs. */
@Composable
fun PovaTheme(
    seed: Color,
    look: PovaLook = PovaLook.ARTWORK,
    glass: Float? = 1f,
    light: Boolean = false,
    /** What is only drawn fades to this already, while the rest still has the colour of [seed]. */
    ahead: Color = seed,
    content: @Composable () -> Unit,
) {
    fun accentOf(from: Color) = when (look) {
        PovaLook.ARTWORK -> from.balanceAccent()
        PovaLook.CUSTOM -> from.readableAccent()
        else -> look.accent ?: from
    }
    val wanted = accentOf(seed)
    val live = androidx.compose.animation.animateColorAsState(
        accentOf(ahead), if (light) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(ARTWORK_FADE_MS, easing = PovaMotion.ease), label = "Artwork palette",
    )
    val scheme = remember(wanted, look) { schemeFor(wanted, look) }
    MaterialTheme(colorScheme = scheme, typography = PovaTypography) {
        val colors = remember(wanted, look, glass, scheme, light) { povaColors(look, wanted, glass, scheme).copy(light = light) }
        CompositionLocalProvider(LocalPovaColors provides colors, LocalLiveAccent provides live, content = content)
    }
}

/** The page colour and accent of a theme, for its preview. */
internal fun lookColours(look: PovaLook, own: Color): Pair<Color, Color> {
    val accent = look.accent ?: own
    return surfacesOf(look, accent).let { (it.glow.firstOrNull() ?: it.elevated) to accent }
}

/** The upper and the lower colour of a page. */
internal fun pageTones(look: PovaLook, accent: Color): Pair<Color, Color> = surfacesOf(look, accent).let { it.elevated to it.background }

/** What a page is painted with, for each step of a fade: the page and its cards. */
internal fun pagePaint(look: PovaLook, accent: Color): Pair<Color, Color> = surfacesOf(look, accent).let { it.background to it.card }

private fun povaColors(look: PovaLook, accent: Color, glass: Float?, scheme: ColorScheme): PovaColors {
    val surfaces = surfacesOf(look, accent)
    return PovaColors(
        look = look,
        background = surfaces.background,
        card = surfaces.card,
        cardElevated = surfaces.elevated,
        navBar = surfaces.nav,
        accent = accent,
        onAccent = Color(0xFF151319),
        glassTint = surfaces.glassTint ?: lerp(accent, Color.Black, 0.76f),
        glass = glass,
        glow = surfaces.glow,
        textSecondary = scheme.onSurfaceVariant,
        textMuted = lerp(scheme.onSurfaceVariant, scheme.outline, 0.35f),
    )
}

private class Surfaces(
    val background: Color, val card: Color, val elevated: Color, val nav: Color,
    val glassTint: Color? = null, val glow: List<Color> = emptyList(),
)

private val midnight = Surfaces(
    Color.Black, Color(0xFF0E0F12), Color(0xFF17191D), Color.Black, Color(0xFF16181D),
)
private val aurora = Surfaces(
    Color(0xFF070A20), Color(0xFF12163A), Color(0xFF1B2050), Color(0xFF0A0E2A), Color(0xFF1A1E54),
    listOf(Color(0xFF3B32B8), Color(0xFF0F7D8C), Color(0xFF7A2FB0)),
)
private val ember = Surfaces(
    Color(0xFF120404), Color(0xFF260B09), Color(0xFF34110D), Color(0xFF180605), Color(0xFF42100C),
    listOf(Color(0xFF8F1712), Color(0xFF7A3A12), Color(0xFF4A0A18)),
)
private val frost = Surfaces(
    Color(0xFF141B22), Color(0xFF212B35), Color(0xFF2D3945), Color(0xFF18212A), Color(0xFF3A4A58),
    listOf(Color(0xFF5D7689), Color(0xFF3A4C5D), Color(0xFF70889A)),
)

/** For the artwork and a chosen colour: deep tones of the same hue. */
private fun surfacesOf(look: PovaLook, accent: Color): Surfaces = when (look) {
    PovaLook.MIDNIGHT -> midnight
    PovaLook.AURORA -> aurora
    PovaLook.EMBER -> ember
    PovaLook.FROST -> frost
    PovaLook.ARTWORK, PovaLook.CUSTOM -> Surfaces(
        background = accent.deepSurfaceTone(satScale = 1.05f, minSat = 0.42f, maxSat = 0.70f, value = 0.12f),
        card = accent.deepSurfaceTone(satScale = 0.98f, minSat = 0.36f, maxSat = 0.62f, value = 0.17f),
        elevated = accent.deepSurfaceTone(satScale = 0.92f, minSat = 0.32f, maxSat = 0.56f, value = 0.22f),
        nav = accent.deepSurfaceTone(satScale = 1.0f, minSat = 0.38f, maxSat = 0.64f, value = 0.145f),
        glow = if (look == PovaLook.ARTWORK) emptyList() else listOf(
            accent.deepSurfaceTone(satScale = 1f, minSat = 0.4f, maxSat = 0.85f, value = 0.42f),
            accent.turned(28f).deepSurfaceTone(satScale = 1f, minSat = 0.4f, maxSat = 0.85f, value = 0.32f),
            accent.turned(-24f).deepSurfaceTone(satScale = 1f, minSat = 0.4f, maxSat = 0.85f, value = 0.36f),
        ),
    )
}

private fun Color.turned(degrees: Float): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    hsv[0] = (hsv[0] + degrees + 360f) % 360f
    return Color(android.graphics.Color.HSVToColor(hsv))
}

/** Lifts a chosen colour until dark text on it, and it on dark, can both be read. */
fun Color.readableAccent(): Color {
    var color = this
    repeat(20) {
        if (color.luminance() >= 0.30f) return color
        color = lerp(color, Color.White, 0.08f)
    }
    return color
}

private fun schemeFor(accent: Color, look: PovaLook): ColorScheme {
    val surfaces = surfacesOf(look, accent)
    return artworkScheme(accent).copy(
        background = surfaces.background, surface = surfaces.card, surfaceVariant = surfaces.elevated,
    )
}

private fun artworkScheme(accent: Color): ColorScheme {
    val onAccent = Color(0xFF151319)
    return dynamicColorScheme(seedColor = accent, isDark = true, isAmoled = false, style = PaletteStyle.TonalSpot).copy(
        primary = accent,
        onPrimary = onAccent,
        onSurface = Color.White,
    )
}
