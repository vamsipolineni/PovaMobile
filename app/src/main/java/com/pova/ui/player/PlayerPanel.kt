package com.pova.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.Icon
import com.pova.ui.components.OptPill
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.glass
import com.pova.ui.components.pictureCard
import com.pova.ui.theme.LocalPovaColors

private val Soft = Color.White.copy(alpha = 0.68f)
private val Faint = Color.White.copy(alpha = 0.46f)

/** The menu at the side of the player. [onBack] leads to the menu it was opened from; [action] stands at the end of the top line, [foot] stays in sight below the list. */
@Composable
internal fun PlayerPanel(title: String, modifier: Modifier = Modifier, onBack: (() -> Unit)?, onClose: () -> Unit, scrolls: Boolean = true, action: PlayerButton? = null, foot: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxHeight().clip(RoundedCornerShape(24.dp)).background(lerp(LocalPovaColors.current.glassTint, Color.Black, 0.45f)).glass(RoundedCornerShape(24.dp), dense = true).clickable(remember { MutableInteractionSource() }, indication = null) {}) {
        Row(Modifier.fillMaxWidth().height(60.dp).padding(start = if (onBack != null) 12.dp else 20.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) PlayerRound(PlayerButton("Back", Icons.AutoMirrored.Rounded.ArrowBack, onClick = onBack), below = true, bare = true)
            SerifTitle(title, Modifier.weight(1f).padding(start = if (onBack != null) 10.dp else 0.dp))
            if (action != null) PlayerRound(action, below = true, bare = true)
            if (onBack == null) PlayerRound(PlayerButton("Close", Icons.Rounded.Close, onClick = onClose), below = true, bare = true)
        }
        Column(Modifier.weight(1f).then(if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(horizontal = 12.dp).padding(bottom = 12.dp), content = content)
        if (foot != null) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) { foot() }
        }
    }
}

/** What belongs together, on a card like those of the settings. */
@Composable internal fun PanelCard(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth().padding(bottom = 10.dp).pictureCard(RoundedCornerShape(20.dp)), content = content)
@Composable internal fun PanelHead(name: String) = SerifTitle(name, Modifier.padding(start = 6.dp, top = 2.dp, bottom = 7.dp), size = 16.sp)
private fun Modifier.underlined() = drawBehind { drawRect(Color.White.copy(alpha = 0.08f), androidx.compose.ui.geometry.Offset(0f, size.height - 1.dp.toPx()), androidx.compose.ui.geometry.Size(size.width, 1.dp.toPx())) }

/** One answer of a list. The chosen one is lit and has a tick; [note] stands at the end, such as how many there are. */
@Composable
internal fun PanelRow(name: String, chosen: Boolean = false, note: String? = null, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().background(if (chosen) LocalPovaColors.current.accent.copy(alpha = 0.22f) else Color.Transparent).underlined().clickable(onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 16.dp, vertical = 6.dp),
    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
) {
    Text(name, Modifier.weight(1f), color = if (chosen) Color.White else Color.White.copy(alpha = 0.80f), fontSize = 14.sp, fontWeight = if (chosen) FontWeight.SemiBold else FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (note != null) Text(note, color = Faint, fontSize = 13.sp)
    if (chosen) Icon(Icons.Rounded.Check, "Selected", Modifier.size(19.dp), tint = LocalPovaColors.current.accent)
}

/** A line that opens another menu, or holds a switch in [end]. */
@Composable
internal fun PanelLink(name: String, icon: ImageVector? = null, value: String? = null, modifier: Modifier = Modifier.fillMaxWidth(), end: (@Composable () -> Unit)? = null, onClick: () -> Unit) = Row(
    modifier.underlined().clickable(onClick = onClick).height(46.dp).padding(horizontal = 16.dp),
    Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
) {
    if (icon != null) Icon(icon, null, Modifier.size(20.dp), tint = LocalPovaColors.current.accent)
    Text(name, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (value != null) Text(value, color = Soft, fontSize = 14.sp, maxLines = 1)
    if (end != null) end() else Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Faint)
}

/** What is chosen now, large enough to read at a glance. Faded where there is nothing to choose. */
@Composable
internal fun PanelTile(name: String, value: String, icon: ImageVector, modifier: Modifier, enabled: Boolean = true, onClick: () -> Unit) = Column(
    modifier.alpha(if (enabled) 1f else 0.45f).pictureCard(RoundedCornerShape(18.dp)).clickable(enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 11.dp),
    Arrangement.spacedBy(5.dp),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(17.dp), tint = LocalPovaColors.current.accent)
        Text(name, color = Soft, fontSize = 13.sp, maxLines = 1)
    }
    Text(value, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Named(name: String, value: String? = null, below: @Composable () -> Unit) = Column(Modifier.fillMaxWidth().underlined().padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
    Row { Text(name, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold); if (value != null) Text(value, color = Soft, fontSize = 13.sp) }
    below()
}

/** A few answers side by side. */
@Composable
internal fun PanelChoice(name: String, options: List<String>, chosen: Int, onChoose: (Int) -> Unit) = Named(name) {
    Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) { options.forEachIndexed { n, option -> OptPill(option, n == chosen) { onChoose(n) } } }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
internal fun PanelSlider(name: String, words: String, value: Float, range: ClosedFloatingPointRange<Float>, steps: Int = 0, fromMiddle: Boolean = false, onChange: (Float) -> Unit) = Named(name, words) {
    androidx.compose.material3.Slider(
        value, onChange, Modifier.fillMaxWidth().height(26.dp), valueRange = range, steps = steps,
        thumb = { Box(Modifier.size(17.dp).clip(CircleShape).background(Color.White)) },
        track = {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.24f))) {
                if (!fromMiddle) Box(Modifier.fillMaxWidth(((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)).height(4.dp).background(LocalPovaColors.current.accent))
            }
        },
    )
}

@Composable
internal fun PanelSwitch(name: String, on: Boolean, onChange: (Boolean) -> Unit) = Row(Modifier.fillMaxWidth().underlined().padding(horizontal = 16.dp).height(50.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    com.pova.ui.components.PovaSwitch(on, onChange)
}

@Composable
internal fun PanelColours(name: String, colours: List<Pair<String, Color>>, chosen: Int, onChoose: (Int) -> Unit) = Row(Modifier.fillMaxWidth().underlined().padding(horizontal = 16.dp).height(52.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
    Text(name, Modifier.weight(1f), color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    colours.forEachIndexed { n, (word, colour) ->
        Box(Modifier.size(28.dp).clip(CircleShape).background(colour).clickable(onClickLabel = word) { onChoose(n) }, Alignment.Center) {
            if (n == chosen) Icon(Icons.Rounded.Check, word, Modifier.size(18.dp), tint = Color.Black)
        }
    }
}

/** Moves the subtitles until they match what is said. */
@Composable
internal fun PanelTiming(shiftMs: Int, onShift: (Int?) -> Unit) {
    PanelCard { PanelSlider("Subtitle delay", SubtitleTiming.label(shiftMs), (shiftMs / 1000f).coerceIn(-10f, 10f), -10f..10f, fromMiddle = true) { onShift(Math.round(it * 10) * 100 - shiftMs) } }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        @Composable fun box(onClick: () -> Unit, inside: @Composable ColumnScope.() -> Unit) = Column(
            Modifier.weight(1f).height(54.dp).pictureCard(RoundedCornerShape(18.dp)).clickable(onClick = onClick),
            Arrangement.Center, Alignment.CenterHorizontally, inside,
        )
        box({ onShift(-100) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, null, Modifier.size(18.dp), tint = Color.White); Text("Earlier", color = Soft, fontSize = 12.sp) }
        box({ onShift(null) }) { Text("Reset", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
        box({ onShift(100) }) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Color.White); Text("Later", color = Soft, fontSize = 12.sp) }
    }
}

/** For subtitles that drift away: right at two places means right everywhere. A point is a place in the film and how far they are moved there. */
@Composable
internal fun SyncPoints(first: Pair<Long, Int>?, second: Pair<Long, Int>?, onSet: (second: Boolean) -> Unit) {
    PanelHead("Two-point sync")
    PanelCard {
        Text(
            "When subtitles drift away: move them until they fit and set the first point. Do the same at least 2 minutes later. The further apart, the better.",
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp), color = Soft, fontSize = 12.sp, lineHeight = 17.sp,
        )
        fun words(point: Pair<Long, Int>?) = point?.let { formatTimeMs(it.first) + " · " + SubtitleTiming.label(it.second) } ?: "Set"
        PanelLink("First point", value = words(first)) { onSet(false) }
        PanelLink("Second point", value = words(second)) { onSet(true) }
    }
}
