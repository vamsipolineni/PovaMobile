package com.pova.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Text as NameText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.LocalIsTv
import com.pova.ui.components.PovaButton
import com.pova.ui.components.SerifName
import com.pova.ui.components.Text
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.delay

/** What the player shows when nothing plays: what went wrong and what can be done, and nothing else. */
@Composable
internal fun PlayerProblem(
    title: String, message: String, other: String, head: @Composable (Modifier) -> Unit, onBack: () -> Unit, onRetry: () -> Unit, onOther: () -> Unit,
) = Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.72f)).padding(horizontal = 18.dp)) {
    val isTv = LocalIsTv.current
    val first = remember { FocusRequester() }
    if (isTv) LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        if (!isTv) PlayerRound(PlayerButton("Back", Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack), below = true)
        head(Modifier.weight(1f))
    }
    Column(Modifier.align(Alignment.Center).widthIn(max = 460.dp).padding(top = 40.dp), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterHorizontally) {
        SerifName(title)
        Text(message, color = Color.White.copy(alpha = 0.72f), fontSize = PovaTextSize.body, textAlign = TextAlign.Center)
        Row(Modifier.padding(top = PovaSpace.medium), Arrangement.spacedBy(PovaSpace.medium)) {
            PovaButton("Try again", Modifier.focusRequester(first), onClick = onRetry)
            PovaButton(other, main = false, onClick = onOther)
        }
    }
}

@Composable
internal fun PlayerHeadName(name: String, modifier: Modifier) =
    NameText(name, modifier, color = Color.White, fontSize = PovaTextSize.strong, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
