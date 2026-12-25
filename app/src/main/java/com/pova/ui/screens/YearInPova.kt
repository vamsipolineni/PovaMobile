package com.pova.ui.screens

import com.pova.ui.components.accentFill
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import com.pova.ui.components.Text
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.material.icons.rounded.Share
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.pova.ui.components.EmptyMessageCard
import com.pova.ui.components.RealPosterImage
import com.pova.ui.data.YearSummary
import com.pova.ui.data.summariseYear
import com.pova.ui.data.watchedLabel
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaDisplayFont
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

/** A look back at what this profile watched, as a card to share. */
@Composable
internal fun YearInPova(state: PovaAppState) {
    val c = LocalPovaColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val profile = state.activeProfile
    var summary by remember(profile.id) { mutableStateOf<YearSummary?>(null) }
    LaunchedEffect(profile.id) {
        val rows = state.storage.loadWatchTime()
        val year = LocalDate.now().year
        val current = summariseYear(rows, profile.id, year)
        // Early in January last year is still the interesting one.
        val previous = summariseYear(rows, profile.id, year - 1)
        val lookBack = LocalDate.now().monthValue == 1 && previous.watchedMs > current.watchedMs
        summary = if (lookBack) previous else current
    }
    val year = summary ?: return
    if (year.watchedMs < 60_000L) {
        EmptyMessageCard("Nothing to look back on yet", "Watch something, and your hours, genres and favourites will collect here.", "")
        return
    }
    val layer = rememberGraphicsLayer()
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.roomy)) {
        YearCard(year, Modifier.drawWithContent {
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        })
        com.pova.ui.components.MainButton("Share card", Modifier.fillMaxWidth(), androidx.compose.material.icons.Icons.Rounded.Share, 52.dp) {
            scope.launch {
                val shared = runCatching { share(context, layer.toImageBitmap().asAndroidBitmap(), year.year) }
                if (shared.isFailure) state.toastMessage = "The card could not be shared"
            }
        }
        Text(
            "Counted on this device since this feature was added. Nothing leaves it unless you share the card.",
            Modifier.fillMaxWidth(), color = Color.White.copy(alpha = 0.60f), fontSize = PovaTextSize.small, textAlign = TextAlign.Center,
        )
    }
}

@Composable
internal fun YearCard(year: YearSummary, modifier: Modifier = Modifier) {
    val c = LocalPovaColors.current
    val shape = RoundedCornerShape(28.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Brush.linearGradient(listOf(lerp(c.accent, Color.Black, 0.45f), lerp(c.accent, Color.Black, 0.80f), Color(0xFF0B0D0E))))
            .border(1.dp, Color.White.copy(alpha = 0.16f), shape)
            .padding(24.dp),
        Arrangement.spacedBy(PovaSpace.large),
    ) {
        Column {
            Text("My ${year.year} in pova", color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.title, fontWeight = FontWeight.SemiBold)
            Text(watchedLabel(year.watchedMs), color = Color.White, fontSize = 44.sp, lineHeight = 50.sp, fontFamily = PovaDisplayFont, fontWeight = FontWeight.Bold)
            Text(
                "across " + (if (year.titles == 1) "1 title" else "${year.titles} titles") +
                    (year.busiestMonth?.let { ", most of it in " + Month.of(it).getDisplayName(TextStyle.FULL, Locale.ENGLISH) } ?: ""),
                color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.strong,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.snug)) {
            year.favourites.forEach { title ->
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.hair)) {
                    RealPosterImage(title.posterUrl, title.title, Modifier.fillMaxWidth().aspectRatio(.69f).clip(RoundedCornerShape(com.pova.ui.theme.CardCorner.poster)))
                    NameText(title.title, color = Color.White, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(watchedLabel(title.watchedMs), color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.label)
                }
            }
            // One or two favourites keep the size they would have among three.
            repeat(3 - year.favourites.size) { Box(Modifier.weight(1f)) }
        }
        if (year.genres.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
            val most = year.genres.first().second.coerceAtLeast(0.01f)
            year.genres.forEach { (genre, share) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(genre, Modifier.weight(0.38f), color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Box(Modifier.weight(0.62f).height(8.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.12f))) {
                        Box(Modifier.fillMaxWidth((share / most).coerceIn(0.02f, 1f)).height(8.dp).clip(CircleShape).background(c.accent))
                    }
                }
            }
        }
        Text("pova", color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.body, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
    }
}

private suspend fun share(context: Context, card: Bitmap, year: Int) {
    val file = withContext(Dispatchers.IO) {
        File(context.cacheDir, "shared").apply { mkdirs() }.resolve("pova-$year.png").also { target ->
            // A hardware bitmap has to be copied before it can be written.
            val plain = if (card.config == Bitmap.Config.HARDWARE) card.copy(Bitmap.Config.ARGB_8888, false) else card
            target.outputStream().use { plain.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The preview in the share sheet reads the image through the clip.
    send.clipData = android.content.ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(send, "Share your year"))
}
