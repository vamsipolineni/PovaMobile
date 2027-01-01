package com.pova.ui.components

import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.material3.LocalTextStyle
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import coil3.toBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.pova.ui.data.CatalogItem
import com.pova.ui.theme.CardCorner
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize

val RatingGold = Color(0xFFFFD34D)

/** Lets a picture fade out downwards, so it melts into the card it lies on. */
fun Modifier.meltDown(from: Float = 0.30f, to: Float = 1f): Modifier = melt(Brush.verticalGradient(from to Color.Black, to to Color.Transparent))

/** Lets a picture come in from the right. */
fun Modifier.meltLeft(from: Float = 0f, to: Float = 0.62f): Modifier = melt(Brush.horizontalGradient(from to Color.Transparent, to to Color.Black))

private fun Modifier.melt(mask: Brush): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(mask, blendMode = BlendMode.DstIn)
    }

/** The card pictures melt into. Opaque enough to read on, and without a live blur, so many of them can scroll. */
@Composable
fun Modifier.pictureCard(shape: Shape, fades: Boolean = false): Modifier {
    val c = LocalPovaColors.current
    val live = com.pova.ui.theme.LocalLiveAccent.current
    // On the page of a title the cards take on its colour together with the page.
    if (fades && live != null && c.look == com.pova.ui.theme.PovaLook.ARTWORK) return clip(shape).drawBehind {
        val top = lerp(lerp(live.value, Color.Black, 0.76f), live.value, 0.16f)
        drawRect(Brush.verticalGradient(listOf(top, lerp(top, Color.Black, 0.26f))))
    }.border(1.dp, cardRim, shape)
    val top = lerp(c.glassTint, c.accent, 0.16f)
    return clip(shape).background(Brush.verticalGradient(listOf(top, lerp(top, Color.Black, 0.26f)))).border(1.dp, cardRim, shape)
}

val cardRim = Brush.verticalGradient(0f to Color.White.copy(alpha = 0.30f), 0.5f to Color.White.copy(alpha = 0.08f), 1f to Color.White.copy(alpha = 0.16f))

/** Profile colours, a little quieter, so they sit next to any artwork. */
fun Color.softened(): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(toArgb(), hsv)
    hsv[1] *= 0.80f
    hsv[2] = hsv[2].coerceAtMost(0.90f)
    return Color(android.graphics.Color.HSVToColor(hsv))
}

fun Color.profileFill(): Brush = softened().let { Brush.linearGradient(listOf(lerp(it, Color.White, 0.20f), it, lerp(it, Color.Black, 0.22f))) }

@Composable
fun ProfileCircle(initial: String, color: Color, size: Dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(color.profileFill()).border(1.dp, Color.White.copy(alpha = 0.30f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(initial, color = Color.White, fontSize = (size.value * 0.42f).sp, fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold)
    }
}

/** "112 min" and "112" as 1h 52m. Anything else stays as it was sent. */
fun lengthLabel(runtime: String): String {
    val value = runtime.trim().takeUnless { it.equals("null", true) || it == "N/A" }.orEmpty()
    val minutes = Regex("""(?i)([0-9]+) *(?:m|min|minutes)?""").matchEntire(value)?.groupValues?.get(1)?.toIntOrNull()
    return when {
        minutes == null -> value
        minutes == 0 -> ""
        minutes < 60 -> "${minutes}m"
        minutes % 60 == 0 -> "${minutes / 60}h"
        else -> "${minutes / 60}h ${minutes % 60}m"
    }
}

/** Year, genre labels and length, as far as they are known. */
/** "2026-" as 2026 and "2020-2025" as 2020–2025. Whether a show goes on is said elsewhere. */
internal fun yearLabel(year: String): String {
    val (from, to) = Regex("""^\s*(\d{4})\s*(?:[-–—]\s*(\d{4})?)?.*$""").find(year)?.destructured ?: return year.trim()
    return if (to.isEmpty() || to == from) from else "$from–$to"
}

fun CatalogItem.facts(length: Boolean = true, genreLabel: String? = genres.firstOrNull(), wholeYears: Boolean = false): String =
    listOfNotNull(if (wholeYears) yearLabel(year) else year.take(4), genreLabel, if (length) lengthLabel(runtime) else null)
        .map { it.trim() }.filter { it.isNotEmpty() && !it.equals("null", true) && it != "N/A" }.joinToString(" · ")

fun CatalogItem.score(): String? = rating.trim().toFloatOrNull()?.takeIf { it > 0f && it <= 10f }?.let { "★ $rating" }

/**
 * The rating on a poster, in its top right corner. Nothing when nobody rated it.
 * It is painted and not laid out: it is on every poster that scrolls by, and there are only about a hundred ratings, so the words are made once.
 */
@Composable
fun Modifier.ratingPill(item: CatalogItem): Modifier {
    val fonts = LocalFontFamilyResolver.current
    val density = LocalDensity.current
    val family = LocalTextStyle.current.fontFamily
    val rating = item.rating
    val words = remember(rating, fonts, density, family) { ratingWords(rating, fonts, density, family) } ?: return this
    // Not a description: that would take the place of the name when both are on one picture.
    return semantics { stateDescription = words.layoutInput.text.text }.drawWithContent {
        drawContent()
        val beside = 7.dp.toPx(); val above = 3.dp.toPx(); val edge = 6.dp.toPx()
        val pill = Size(words.size.width + 2 * beside, words.size.height + 2 * above)
        val corner = Offset(size.width - edge - pill.width, edge)
        drawRoundRect(pillBlack, corner, pill, CornerRadius(pill.height / 2))
        drawText(words, topLeft = Offset(corner.x + beside, corner.y + above))
    }
}

private val pillBlack = Color.Black.copy(alpha = 0.72f)
private data class RatingLook(val tenths: Int, val fonts: FontFamily.Resolver, val density: Float, val fontScale: Float, val family: FontFamily?)
private val ratings = android.util.LruCache<RatingLook, TextLayoutResult>(200)

private fun ratingWords(rating: String, fonts: FontFamily.Resolver, density: Density, family: FontFamily?): TextLayoutResult? {
    val tenths = ((rating.trim().toFloatOrNull()?.takeIf { it > 0f && it <= 10f } ?: return null) * 10).let(Math::round)
    val look = RatingLook(tenths, fonts, density.density, density.fontScale, family)
    return ratings.get(look) ?: TextMeasurer(fonts, density, LayoutDirection.Ltr, 0).measure(
        buildAnnotatedString {
            pushStyle(SpanStyle(color = RatingGold)); append("★ "); pop()
            append("${tenths / 10}.${tenths % 10}")
        },
        TextStyle(color = Color.White, fontSize = PovaTextSize.label, lineHeight = 13.sp, fontWeight = FontWeight.Bold, fontFamily = family), softWrap = false, maxLines = 1,
    ).also { ratings.put(look, it) }
}

/**
 * Addresses of pictures and logos that do not exist. Asking again each time costs a moment in which nothing is shown.
 * A server that is only busy is asked again.
 */
internal object GonePictures {
    private val known = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    fun note(url: String?, why: Throwable) {
        if (url != null && (why as? coil3.network.HttpException)?.response?.code in listOf(403, 404, 410)) known += url
    }
    fun forget() = known.clear()
    /** The place of the first one from [from] on that may exist, or the size of the list. */
    fun next(urls: List<String>, from: Int = 0): Int = (from..urls.lastIndex).firstOrNull { urls[it] !in known } ?: urls.size
}

/** True once something has taken long enough for an empty place to be noticed. */
@Composable
internal fun takesLong(key: Any?, ms: Long = 350): Boolean {
    var long by remember(key) { mutableStateOf(false) }
    androidx.compose.runtime.LaunchedEffect(key) { kotlinx.coroutines.delay(ms); long = true }
    return long
}

/** Dark letters on nothing. A logo on a plate of its own stays as it is, or only the plate would be left. */
internal fun isDarkLogo(logo: android.graphics.Bitmap): Boolean {
    // Pictures in the graphics memory cannot be read directly.
    val small = android.graphics.Bitmap.createScaledBitmap(logo.let { if (it.config == android.graphics.Bitmap.Config.HARDWARE) it.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else it }, 48, 24, true)
    val pixels = IntArray(48 * 24).also { small.getPixels(it, 0, 48, 0, 0, 48, 24) }
    val seen = pixels.filter { android.graphics.Color.alpha(it) > 128 }
    if (seen.isEmpty() || seen.size > pixels.size * 0.85f) return false
    return seen.map { Color(it).luminance() }.average() < 0.05
}

/** The logo of a title, from the first of [logos] that loads, or else its name in letters. */
@Composable
fun TitleLogo(
    name: String, logos: List<String>, modifier: Modifier = Modifier, height: Dp = 48.dp, width: Float = 0.72f, size: TextUnit = 22.sp, lines: Int = 1, centred: Boolean = false,
    alignment: Alignment = if (centred) Alignment.Center else Alignment.BottomStart,
    /** For small places on a dark page: a black logo would not be seen there. */
    whiteWhenDark: Boolean = false,
    /** More logos are on their way, so an empty list is not the last word. */
    waiting: Boolean = false,
    /** Whether the name may stand in for a logo by now. Null decides after a moment. */
    standIn: Boolean? = null,
) {
    // By address: the list grows while a logo from it is on the screen already.
    var loaded by remember { mutableStateOf<String?>(null) }
    var dark by remember { mutableStateOf<String?>(null) }
    // A logo that is seen already is not changed for another one.
    var place by remember(logos, Connection.round) { mutableIntStateOf(logos.indexOf(loaded).takeIf { it >= 0 } ?: GonePictures.next(logos)) }
    val logo = logos.getOrNull(place)
    val words = @Composable { place: Modifier -> SerifName(name, place, size = size, lines = lines, align = if (centred) TextAlign.Center else null) }
    if (logo == null) {
        if (!waiting || (standIn ?: takesLong(name))) words(modifier)
        return
    }
    Box(modifier.fillMaxWidth(width).height(height), alignment) {
        // The name stands in for a logo that takes its time.
        val stands = loaded != logo && (standIn ?: takesLong(logo))
        // It makes room softly, while the logo fades in.
        val seen by androidx.compose.animation.core.animateFloatAsState(if (stands) 1f else 0f, androidx.compose.animation.core.tween(180), label = "name_seen")
        if (stands || seen > 0f) words(Modifier.graphicsLayer { alpha = if (stands) 1f else seen }.wrapContentHeight(if (centred && alignment == Alignment.Center) Alignment.CenterVertically else Alignment.Bottom, unbounded = true))
        AsyncImage(
            model = logo, contentDescription = name, contentScale = ContentScale.Fit,
            alignment = alignment, colorFilter = if (dark == logo) androidx.compose.ui.graphics.ColorFilter.tint(Color.White) else null,
            onSuccess = { loaded = logo; if (whiteWhenDark && runCatching { isDarkLogo(it.result.image.toBitmap()) }.getOrDefault(false)) dark = logo },
            onError = { GonePictures.note(logo, it.result.throwable); place = GonePictures.next(logos, place + 1) },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/** One quiet line of facts, with the rating in gold at its end. */
@Composable
fun FactLine(facts: String, score: String?, modifier: Modifier = Modifier, size: TextUnit = PovaTextSize.small, centred: Boolean = false, compactFacts: String? = null) {
    Row(modifier, if (centred) Arrangement.Center else Arrangement.Start, Alignment.CenterVertically) {
        if (facts.isNotEmpty() && compactFacts == null) Text(facts, Modifier.weight(1f, fill = false), color = Color.White.copy(alpha = 0.78f), fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis)
        else if (facts.isNotEmpty() && compactFacts != null) {
            val width = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            var compact by remember(facts, score, size, width, LocalDensity.current.fontScale) { mutableStateOf(false) }
            Text(if (compact) compactFacts else facts, Modifier.weight(1f, fill = false),
                color = Color.White.copy(alpha = 0.78f), fontSize = size, maxLines = 1, overflow = TextOverflow.Ellipsis,
                onTextLayout = { if (!compact && it.hasVisualOverflow) compact = true })
        }
        if (score != null) Text(if (facts.isEmpty()) score else " · $score", color = RatingGold, fontSize = size, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** A title in pova's serif letters. Titles are names, so they are never translated. */
@Composable
fun SerifName(text: String, modifier: Modifier = Modifier, size: TextUnit = PovaTextSize.heading, lines: Int = 1, align: TextAlign? = null, color: Color = Color.White) =
    androidx.compose.material3.Text(
        text, modifier, color = color, fontSize = size, lineHeight = size * 1.14f, fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold,
        letterSpacing = (-0.3).sp, maxLines = lines, overflow = TextOverflow.Ellipsis, textAlign = align,
    )

/** A heading in serif letters, translated. */
@Composable
fun SerifTitle(text: String, modifier: Modifier = Modifier, size: TextUnit = PovaTextSize.heading) =
    Text(text, modifier.soughtAs(text), color = Color.White, fontSize = size, lineHeight = size * 1.2f, fontFamily = PovaDisplayFont, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp, maxLines = 2, overflow = TextOverflow.Ellipsis)

/** The glossy main button. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: ImageVector? = Icons.Rounded.PlayArrow, height: Dp = 48.dp, shape: Shape = CircleShape, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    Row(
        modifier.height(height).clip(shape).accentFill().clickable(onClick = onClick).padding(horizontal = PovaSpace.medium),
        Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        if (icon != null) Icon(icon, null, tint = c.onAccent, modifier = Modifier.size(21.dp))
        Text(text, color = c.onAccent, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** How far a title was watched. */
@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val c = LocalPovaColors.current
    Box(modifier.fillMaxWidth().height(height).clip(CircleShape).background(Color.White.copy(alpha = 0.20f))) {
        Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(height).clip(CircleShape).background(c.accent))
    }
}

/** An icon in a round field, a name with a line below, and something at the end. */
@Composable
fun GlassRow(
    title: String, note: String? = null, icon: ImageVector? = null, onClick: (() -> Unit)? = null, end: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().soughtAs(title).then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.medium),
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
    ) {
        if (icon != null) Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.11f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
        androidx.compose.foundation.layout.Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
            Text(title, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.SemiBold)
            if (!note.isNullOrBlank()) Text(note, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
        }
        if (end != null) end()
        else if (onClick != null) Icon(androidx.compose.material.icons.Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = Color.White.copy(alpha = 0.45f), modifier = Modifier.size(20.dp))
    }
}

/** One slice of a glass list. Rows stay lazy: only the first and last have round corners, and each draws its part of the edge. */
@Composable
fun Modifier.listSlice(first: Boolean, last: Boolean, lit: Boolean = false): Modifier {
    val c = LocalPovaColors.current
    val top = if (first) 24.dp else 0.dp
    val bottom = if (last) 24.dp else 0.dp
    val fill = if (lit) lerp(c.glassTint, c.accent, 0.36f) else lerp(lerp(c.glassTint, c.accent, 0.16f), Color.Black, 0.13f)
    return clip(androidx.compose.foundation.shape.RoundedCornerShape(top, top, bottom, bottom)).background(fill).drawWithContent {
        drawContent()
        val over = 60.dp.toPx()
        val line = 1.dp.toPx()
        val from = if (first) 0f else -over
        val to = if (last) size.height else size.height + over
        drawRoundRect(
            Color.White.copy(alpha = 0.15f), androidx.compose.ui.geometry.Offset(line / 2, from + line / 2),
            androidx.compose.ui.geometry.Size(size.width - line, to - from - line),
            androidx.compose.ui.geometry.CornerRadius(24.dp.toPx()), androidx.compose.ui.graphics.drawscope.Stroke(line),
        )
        if (!first) drawRect(Color.White.copy(alpha = 0.08f), size = androidx.compose.ui.geometry.Size(size.width, line))
    }
}

/** A round glass button that lies on a picture. */
@Composable
fun PictureButton(icon: ImageVector, label: String, modifier: Modifier = Modifier, size: Dp = 42.dp, main: Boolean = false, onClick: () -> Unit) {
    val c = LocalPovaColors.current
    Box(
        modifier.size(size).clip(CircleShape)
            .then(if (main) Modifier.accentFill() else Modifier.background(Color.Black.copy(alpha = 0.30f)).background(Color.White.copy(alpha = 0.12f)).border(1.dp, cardRim, CircleShape))
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, label, tint = if (main) c.onAccent else Color.White, modifier = Modifier.size(size * 0.48f)) }
}

@Composable
fun RowLine() = Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.08f)))

/**
 * The large card of a page: a picture that melts into glass, what it is, and what to do with it.
 */
@Composable
fun BigCard(
    picture: String?, name: String, modifier: Modifier = Modifier, eyebrow: String? = null, facts: String = "", score: String? = null,
    progress: Float? = null, artHeight: Dp = 210.dp, spot: PosterSpot? = null, logos: List<String> = emptyList(), onClick: (() -> Unit)? = null,
    buttons: (@Composable androidx.compose.foundation.layout.RowScope.() -> Unit)? = null,
) {
    Box(
        modifier.fillMaxWidth().pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(CardCorner.large))
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        RealPosterImage(
            picture, name,
            Modifier.fillMaxWidth().height(artHeight).then(if (spot != null) Modifier.posterSpot(spot) else Modifier).meltDown(0.36f),
        )
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = artHeight * 0.62f, bottom = 18.dp),
            Arrangement.spacedBy(PovaSpace.hair),
        ) {
            if (eyebrow != null) Text(eyebrow, color = LocalPovaColors.current.accent, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold)
            TitleLogo(name, logos, height = 58.dp, size = 24.sp, lines = 2)
            if (facts.isNotBlank() || score != null) FactLine(facts, score)
            if (progress != null) ProgressLine(progress, Modifier.padding(top = 5.dp))
            if (buttons != null) Row(Modifier.padding(top = PovaSpace.snug), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically, buttons)
        }
    }
}

/** A scene drawn for pova with a name on it, for choices such as Movie night. Posters of add-ons have words on them, and are cut off here. */
@Composable
fun PictureTile(@androidx.annotation.DrawableRes scene: Int, title: String, note: String?, icon: ImageVector?, modifier: Modifier = Modifier, height: Dp = 128.dp, onClick: () -> Unit) {
    Box(modifier.height(height).pictureCard(androidx.compose.foundation.shape.RoundedCornerShape(CardCorner.large)).clickable(onClick = onClick)) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(scene), null, Modifier.matchParentSize(),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop, alignment = androidx.compose.ui.BiasAlignment(0f, -0.4f),
        )
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(0.25f to Color.Black.copy(alpha = 0.10f), 1f to Color.Black.copy(alpha = 0.72f))))
        if (icon != null) Box(
            Modifier.padding(12.dp).size(34.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.36f)).border(1.dp, cardRim, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
        androidx.compose.foundation.layout.Column(Modifier.align(Alignment.BottomStart).padding(14.dp, 12.dp)) {
            SerifTitle(title, size = 17.sp)
            if (note != null) Text(note, color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
