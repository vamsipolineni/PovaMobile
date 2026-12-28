package com.pova.ui.player

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Forward10
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay10
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.pova.ui.components.Icon
import com.pova.ui.components.Text
import com.pova.ui.components.accentFill
import com.pova.ui.components.overVideo
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.delay

/** One round button of the player. [text] takes the place of the icon, as in "1.5×". */
class PlayerButton(val name: String, val icon: ImageVector, val active: Boolean = false, val text: String? = null, val tint: Color? = null, val onClick: () -> Unit)

/** These buttons carry no names, so holding one shows what it does. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun PlayerRound(button: PlayerButton, below: Boolean = false, bare: Boolean = false) {
    val c = LocalPovaColors.current
    val touches = remember { MutableInteractionSource() }
    var held by remember { mutableStateOf(false) }
    LaunchedEffect(held) {
        if (held) {
            delay(1_600)
            held = false
        }
    }
    Box(contentAlignment = Alignment.Center) {
        Box(
            Modifier.size(42.dp).clip(CircleShape)
                .then(if (button.active) Modifier.accentFill() else if (bare) Modifier else Modifier.overVideo())
                .combinedClickable(
                    interactionSource = touches, indication = androidx.compose.foundation.LocalIndication.current,
                    onClickLabel = button.name, onLongClick = { held = true }, onClick = button.onClick,
                ),
            Alignment.Center,
        ) {
            val tint = button.tint ?: if (button.active) c.onAccent else Color.White
            if (button.text != null) Text(button.text, color = tint, fontSize = PovaTextSize.label, fontWeight = FontWeight.Bold, maxLines = 1)
            else Icon(button.icon, button.name, tint = tint, modifier = Modifier.size(if (bare) 24.dp else 20.dp))
        }
        if (held) Box(
            Modifier.wrapContentSize(unbounded = true).offset(y = if (below) 38.dp else (-38).dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.80f))
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) { Text(button.name, color = Color.White, fontSize = PovaTextSize.label, fontWeight = FontWeight.SemiBold, maxLines = 1) }
    }
}

/** Ten seconds back, play or pause, ten seconds on. With [channels] the outer two change the channel. */
@Composable
internal fun PlayerCentre(playing: Boolean, modifier: Modifier = Modifier, channels: Boolean = false, steps: Boolean = true, onStep: (Long) -> Unit, onPlay: () -> Unit) {
    @Composable
    fun Step(icon: ImageVector, name: String, step: Long) = Box(
        Modifier.size(68.dp).clip(CircleShape).clickable { onStep(step) },
        Alignment.Center,
    ) { Icon(icon, name, Modifier.size(44.dp), tint = Color.White) }
    Row(modifier, Arrangement.spacedBy(56.dp), Alignment.CenterVertically) {
        if (!steps) Unit else if (channels) Step(Icons.Rounded.SkipPrevious, "Previous channel", -1L) else Step(Icons.Rounded.Replay10, "Rewind ten seconds", -10_000L)
        Box(Modifier.size(88.dp).clip(CircleShape).clickable(onClick = onPlay), Alignment.Center) {
            Icon(if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, if (playing) "Pause" else "Play", Modifier.size(72.dp), tint = Color.White)
        }
        if (!steps) Unit else if (channels) Step(Icons.Rounded.SkipNext, "Next channel", 1L) else Step(Icons.Rounded.Forward10, "Forward ten seconds", 10_000L)
    }
}
