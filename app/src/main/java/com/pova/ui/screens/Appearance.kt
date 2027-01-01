package com.pova.ui.screens

import com.pova.ui.components.christmasSnow
import com.pova.ui.components.LocalChristmas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.cardRim
import com.pova.ui.components.meltDown
import com.pova.ui.components.pictureCard
import com.pova.ui.components.chosenFrame
import com.pova.ui.theme.Effects
import com.pova.ui.theme.lookColours
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.PovaSwitch
import com.pova.ui.components.SegmentTrack
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaLook
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import com.pova.ui.theme.isWide

/** Theme, colour, glass, language and effects. Every change shows at once. */
@Composable
internal fun Appearance(state: PovaAppState) = Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
    PovaLook.entries.chunked(if (isWide) 6 else 3).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.snug)) { row.forEach { LookPreview(it, state, Modifier.weight(1f)) } }
    }
    Text(state.look.note, Modifier.fillMaxWidth(), color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    AnimatedVisibility(state.look == PovaLook.CUSTOM) {
        Box(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large)) { ColourPicker(state) }
    }
    if (LocalChristmas.current.isHere) ChristmasCard(state)
    GlassSwitchCard(state)
    GlassGroup({ ChoiceRow("Artwork language", listOf("Automatic", "English", "Original", "Text-free"),
        state.settings.artLanguage, { it }) {
        state.settings.artLanguage = it
        state.storage.saveString("art_language", it)
    } })
    FontCard(state)
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        SerifTitle("Language", size = 18.sp)
        val context = androidx.compose.ui.platform.LocalContext.current
        SegmentTrack(com.pova.ui.data.AppLanguage.entries, com.pova.ui.data.Lang.current, { it.own }) {
            state.storage.saveString("language", it.code)
            com.pova.ui.data.Lang.use(context, it)
        }
    }
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.micro)) {
            SerifTitle("Effects", size = 18.sp)
            Text(
                when (state.effects) {
                    Effects.AUTOMATIC -> if (LocalPovaColors.current.light) "Light now, to keep this device fast" else "Goes light by itself on slower phones, when the phone gets hot, and with battery saver"
                    Effects.FULL -> "Everything on"
                    Effects.LIGHT -> "Solid glass and short animations, for speed and battery"
                },
                color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small,
            )
        }
        SegmentTrack(Effects.entries, state.effects, { it.label }) { state.effects = it; state.persistPrefs() }
    }
}

/** Every font shows its own letters. Subtitles keep theirs: those are chosen under Subtitles. */
@Composable
private fun FontCard(state: PovaAppState) = Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
    SerifTitle("App font", size = 18.sp)
    com.pova.ui.theme.AppFont.entries.chunked(if (isWide) 4 else 2).forEach { row ->
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.snug)) {
            row.forEach { font ->
                val chosen = state.settings.appFont == font
                val rim by androidx.compose.animation.animateColorAsState(if (chosen) LocalPovaColors.current.accent else Color.White.copy(alpha = 0.10f), androidx.compose.animation.core.tween(com.pova.ui.theme.PovaMotion.CHOICE_MS), label = "font")
                Column(
                    Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = 0.08f)).border(2.dp, rim, RoundedCornerShape(16.dp))
                        .selectable(chosen) { state.settings.use(font) }.padding(PovaSpace.medium),
                    Arrangement.spacedBy(PovaSpace.micro),
                ) {
                    androidx.compose.material3.Text("Aa", color = Color.White, fontSize = 28.sp, lineHeight = 34.sp, fontFamily = font.display, fontWeight = FontWeight.SemiBold)
                    Text(font.label, color = Color.White.copy(alpha = if (chosen) 1f else 0.76f), fontSize = PovaTextSize.small, fontFamily = font.body, fontWeight = FontWeight.Medium, maxLines = 1)
                }
            }
        }
    }
}

/** What Home would look like in this theme, drawn small. */
@Composable
private fun LookPreview(look: PovaLook, state: PovaAppState, modifier: Modifier) {
    val chosen = state.look == look
    val now = LocalPovaColors.current
    val (page, accent) = lookColours(look, if (look == PovaLook.ARTWORK && chosen) now.accent else if (look == PovaLook.ARTWORK) Color(0xFF48B861) else state.accentColor)
    Column(modifier, Arrangement.spacedBy(PovaSpace.tight), Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(148.dp).chosenFrame(chosen, 22.dp)
                .clip(RoundedCornerShape(18.dp)).background(Brush.verticalGradient(listOf(page, lerp(page, Color.Black, 0.6f)))).border(1.dp, cardRim, RoundedCornerShape(18.dp))
                .selectable(chosen) { state.look = look; state.persistPrefs() }.semantics { contentDescription = look.label },
        ) {
            Scene(look.sample, Modifier.fillMaxWidth().height(74.dp).meltDown(0.45f))
            Column(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 62.dp), Arrangement.spacedBy(9.dp)) {
                Box(Modifier.fillMaxWidth(0.62f).height(9.dp).clip(CircleShape).background(accent))
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    repeat(3) { Box(Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(6.dp)).background(Color.White.copy(alpha = 0.18f))) }
                }
                Box(Modifier.fillMaxWidth().height(11.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.18f)))
            }
        }
        Text(look.label, Modifier.pointerInput(look) { detectTapGestures { state.look = look; state.persistPrefs() } }, color = Color.White.copy(alpha = if (chosen) 1f else 0.76f), fontSize = PovaTextSize.small, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

/** Only there from 1 December to 6 January. */
@Composable
private fun ChristmasCard(state: PovaAppState) = Row(
    Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).christmasSnow(24.dp)
        .toggleable(state.christmas, role = Role.Switch) { state.christmas = it; state.persistPrefs() }.padding(horizontal = 18.dp, vertical = 22.dp),
    Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
        SerifTitle("Christmas")
        Text("Lights and snow on any theme, until 6 January", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
    }
    PovaSwitch(state.christmas, { state.christmas = it; state.persistPrefs() }, Modifier.clearAndSetSemantics {}.focusProperties { canFocus = false })
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun GlassSwitchCard(state: PovaAppState) {
    val c = LocalPovaColors.current
    Box(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp))) {
        Scene(com.pova.ui.R.drawable.sample_glass, Modifier.fillMaxWidth().height(130.dp).meltDown(0.30f))
        Column(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 66.dp, bottom = 18.dp), Arrangement.spacedBy(PovaSpace.medium)) {
            Row(
                Modifier.fillMaxWidth().toggleable(state.glassOn, role = Role.Switch) { state.glassOn = it; state.persistPrefs() },
                Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                    SerifTitle("Liquid glass")
                    Text(
                        if (state.glassOn) "See-through menus and cards" else "Off: solid surfaces, lighter on the battery",
                        color = Color.White.copy(alpha = 0.76f), fontSize = PovaTextSize.small,
                    )
                }
                PovaSwitch(state.glassOn, { state.glassOn = it; state.persistPrefs() }, Modifier.focusProperties { canFocus = false }.clearAndSetSemantics { })
            }
            AnimatedVisibility(state.glassOn) {
                Column {
                    androidx.compose.material3.Slider(
                        state.glassStrength, { state.glassStrength = it }, Modifier.fillMaxWidth().semantics { contentDescription = "Glass strength" },
                        onValueChangeFinished = { state.persistPrefs() },
                        colors = androidx.compose.material3.SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = c.accent, inactiveTrackColor = Color.White.copy(alpha = 0.22f)),
                        thumb = { Box(Modifier.size(24.dp).clip(CircleShape).background(Color.White)) },
                        track = {
                            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.22f))) {
                                Box(Modifier.fillMaxWidth(state.glassStrength).height(6.dp).background(c.accent))
                            }
                        },
                    )
                    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                        listOf("Clear", "Tinted").forEach { Text(it, color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small) }
                    }
                }
            }
        }
    }
}

private fun hsv(color: Color) = FloatArray(3).also { android.graphics.Color.colorToHSV(color.toArgb(), it) }
private fun colour(hue: Float, saturation: Float) = Color(android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, 0.90f)))

@Composable
private fun ColourPicker(state: PovaAppState) {
    val (hue, saturation) = hsv(state.accentColor)
    Column(verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
        Slide("Colour", hue / 359f, (0..12).map { colour(it * 30f % 360f, 0.75f) }, state) {
            state.accentColor = colour(it * 359f, saturation.coerceAtLeast(0.2f))
        }
        Slide("Strength", saturation, listOf(colour(hue, 0.05f), colour(hue, 1f)), state) { state.accentColor = colour(hue, it.coerceAtLeast(0.05f)) }
    }
}

@Composable
private fun Slide(name: String, value: Float, colours: List<Color>, state: PovaAppState, change: (Float) -> Unit) {
    val current by rememberUpdatedState(change)
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(34.dp)
            .semantics {
                contentDescription = name
                progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f)
                setProgress { current(it.coerceIn(0f, 1f)); state.persistPrefs(); true }
            }
            .pointerInput(Unit) {
                detectTapGestures { current((it.x / size.width).coerceIn(0f, 1f)); state.persistPrefs() }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(onDragEnd = { state.persistPrefs() }) { touch, _ ->
                    current((touch.position.x / size.width).coerceIn(0f, 1f))
                }
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.fillMaxWidth().height(14.dp).clip(CircleShape).background(Brush.horizontalGradient(colours)))
        Box(
            Modifier.offset(x = (maxWidth - 28.dp) * value.coerceIn(0f, 1f)).size(28.dp).clip(CircleShape)
                .background(Color.White).padding(3.dp).clip(CircleShape).background(state.accentColor),
        )
    }
}

/** A picture that says what the look is like. */
private val PovaLook.sample get() = when (this) {
    PovaLook.ARTWORK -> com.pova.ui.R.drawable.sample_artwork
    PovaLook.MIDNIGHT -> com.pova.ui.R.drawable.sample_midnight
    PovaLook.AURORA -> com.pova.ui.R.drawable.sample_aurora
    PovaLook.EMBER -> com.pova.ui.R.drawable.sample_ember
    PovaLook.FROST -> com.pova.ui.R.drawable.sample_frost
    PovaLook.CUSTOM -> com.pova.ui.R.drawable.sample_palette
}
