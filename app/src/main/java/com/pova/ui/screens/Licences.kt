package com.pova.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.R
import com.pova.ui.components.GlassRow
import com.pova.ui.components.Text
import com.pova.ui.components.pictureCard
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only what has to be named. [files] are the texts in assets/licenses. */
internal class Licence(val name: String, val note: String, vararg val files: String) {
    val route get() = "licence:" + files.first()
}

internal val licences = listOf(
    Licence("FFmpeg decoder", "GPL 3.0", "GPL-3.0.txt"),
    Licence("Android libraries", "Apache 2.0", "Apache-2.0.txt"),
    Licence("MaterialKolor, Colormath", "MIT", "MaterialKolor-MIT.txt", "Colormath-MIT.txt"),
    Licence("Fluent Emoji", "MIT · Microsoft", "FluentEmoji-MIT.txt"),
    Licence("Public Suffix List", "MPL 2.0", "MPL-2.0.txt"),
    Licence("Fonts", "SIL Open Font License 1.1", "Inter-OFL.txt", "GoogleSansFlex-OFL.txt", "RobotoFlex-OFL.txt"),
)

/** The words TMDB asks for in its terms, so they are not translated. */
private const val TMDB_NOTICE = "This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB."
private const val SOURCE_CODE = "https://github.com/vamsipolineni/PovaMobile"

/** Smaller than pova's own mark, and in its own colours: both are rules of TMDB. */
@Composable
private fun TmdbCredit() = Column(
    Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.roomy), Arrangement.spacedBy(PovaSpace.medium), Alignment.Start,
) {
    Image(painterResource(R.drawable.tmdb_logo), "TMDB", Modifier.height(28.dp))
    androidx.compose.material3.Text(TMDB_NOTICE, color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.small, lineHeight = 17.sp)
}

internal fun LazyListScope.licencesPage(state: PovaAppState) {
    item { TmdbCredit() }
    item { SmallNote("Where to watch comes from JustWatch.") }
    item { SmallNote("Openings to skip come from TheIntroDB and AniSkip, and subtitles from OpenSubtitles.") }
    item { SmallNote("pova is not made or approved by the services it can connect to.") }
    item {
        val links = LocalUriHandler.current
        val rows = licences.map { one -> @Composable { GlassRow(one.name, one.note, onClick = { state.settingsSubRoute = one.route }) } }
        // The GPL wants the way to the source code to be easy to find.
        GlassGroup(*rows.toTypedArray(), { GlassRow("Source code", "GitHub", onClick = { runCatching { links.openUri(SOURCE_CODE) } }) })
    }
}

/** A licence in pieces, because one text of 35,000 letters would hold up the page. Its lines are made for wide paper, so the phone breaks them anew. */
internal fun licencePieces(text: String): List<String> = text.replace("\r", "").split(Regex("\n[ \t]*\n")).map { it.trim().replace(Regex("\\s+"), " ") }.filter { it.isNotBlank() }

@Composable
internal fun licenceText(files: List<String>): List<String> {
    val context = LocalContext.current
    var pieces by remember(files) { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(files) {
        pieces = withContext(Dispatchers.IO) { files.flatMap { file -> runCatching { licencePieces(context.assets.open("licenses/$file").bufferedReader().use { it.readText() }) }.getOrDefault(emptyList()) } }
    }
    return pieces
}

internal fun LazyListScope.licencePage(pieces: List<String>) = items(pieces) {
    androidx.compose.material3.Text(it, color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.small, lineHeight = 18.sp, fontWeight = FontWeight.Normal)
}
