package com.pova.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import com.pova.ui.components.Icon
import com.pova.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import com.pova.ui.components.GlassDialog
import com.pova.ui.components.HoldsRemote
import com.pova.ui.components.SerifName
import com.pova.ui.data.PinLock
import com.pova.ui.model.PinAsked
import com.pova.ui.model.UserProfile
import com.pova.ui.components.pane
import com.pova.ui.components.panel
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.delay

/** Asks for the PIN, or for a new one, whenever something needs it. */
@Composable
internal fun PinQuestions(state: PovaAppState) {
    state.shell.pinAsked?.let { asked -> androidx.compose.runtime.key(asked) { PinQuestion(state, asked) } }
    if (state.shell.choosingPin) NewPin("Choose a PIN", "Four digits that lead out of a kids profile. Remember them: nobody can look them up.", { state.shell.choosingPin = false }) {
        state.pin.set(it)
        state.toastMessage = "PIN saved"
    }
    state.shell.choosingPinOf?.let { person ->
        NewPin(
            "PIN for ${person.name}",
            if (state.pin.isSet) "Four digits, asked every time. If they are forgotten, the PIN for grown-ups opens the profile too."
            else "Four digits, asked every time. Remember them: nobody can look them up.",
            { state.shell.choosingPinOf = null },
        ) {
            state.profilesModel.lock(person, it)
            state.toastMessage = "PIN saved"
        }
    }
}

@Composable
private fun PinQuestion(state: PovaAppState, asked: PinAsked) {
    val person = asked.person
    val own = remember { person?.let { PinLock(state.storage, it.id) } }
    // The grown-ups can open every profile.
    val locks = remember { listOfNotNull(own, state.pin.takeIf { it.isSet }) }
    fun wait() = locks.maxOfOrNull { it.waitMs } ?: 0L
    var wrong by remember { mutableStateOf(false) }
    var waitMs by remember { mutableLongStateOf(wait()) }
    LaunchedEffect(waitMs > 0L) {
        while (waitMs > 0L) {
            delay(500)
            waitMs = wait()
        }
    }
    val text = when {
        waitMs > 0L -> "Too many tries. Wait ${waitMs / 1_000L + 1} seconds"
        wrong -> "That is not the PIN. Try again"
        person != null -> "Enter the PIN"
        else -> "Enter the PIN to go on"
    }
    val close = { state.shell.pinAsked = null }
    val check = { pin: String ->
        if (locks.any { it.opens(pin) }) {
            own?.forgive()
            close()
            asked.then()
        } else {
            wrong = true
            waitMs = wait()
        }
    }
    val problem = wrong || waitMs > 0L
    if (person != null && state.showWhoWatching) PinPage(person, text, problem, waitMs <= 0L, close, check)
    else PinDialog(person?.name ?: "For grown-ups", text, problem, close, waitMs <= 0L, check)
}

/** A new PIN, typed twice. */
@Composable
private fun NewPin(title: String, text: String, onClose: () -> Unit, onPin: (String) -> Unit) {
    var first by remember { mutableStateOf<String?>(null) }
    var differs by remember { mutableStateOf(false) }
    PinDialog(if (first == null) title else "Enter it once more", if (differs) "Those were not the same. Choose again" else text, isProblem = differs, onDismiss = onClose) { pin ->
        when (first) {
            null -> { first = pin; differs = false }
            pin -> { onPin(pin); onClose() }
            else -> { first = null; differs = true }
        }
    }
}

@Composable
internal fun PinDialog(title: String, text: String, isProblem: Boolean, onDismiss: () -> Unit, enabled: Boolean = true, onPin: (String) -> Unit) =
    GlassDialog(onDismiss, title) { PinPad(text, isProblem, enabled, onPin = onPin) }

/** The PIN of [person], in place of the first screen. */
@Composable
private fun PinPage(person: UserProfile, text: String, isProblem: Boolean, enabled: Boolean, onBack: () -> Unit, onPin: (String) -> Unit) = HoldsRemote {
    BackHandler(onBack = onBack)
    val colour = whoColour(person)
    val line = colour.value.asLine()
    BoxWithConstraints(Modifier.fillMaxSize().whoLight(colour).clickable(enabled = false) {}.statusBarsPadding().navigationBarsPadding(), Alignment.Center) {
        @Composable fun Face() = Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.medium)) {
            LockedCircle(person, 80.dp, locked = true, line)
            SerifName(person.name, size = 20.sp)
        }
        // Low, wide screens such as a TV have the face next to the digits.
        if (maxHeight < 620.dp) Row(horizontalArrangement = Arrangement.spacedBy(72.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.large)) { Face(); GlassPill("Back", onClick = onBack) }
            Column(Modifier.width(300.dp)) { PinPad(text, isProblem, enabled, accent = line, onPin = onPin) }
        } else Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(PovaSpace.large)) {
            Face()
            Column(Modifier.width(300.dp)) { PinPad(text, isProblem, enabled, 68.dp, line, onPin) }
            GlassPill("Back", onClick = onBack)
        }
    }
}

/** What is asked, four dots and the digits. */
@Composable
private fun PinPad(text: String, isProblem: Boolean, enabled: Boolean, size: Dp = 60.dp, accent: Color = LocalPovaColors.current.accent, onPin: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    fun type(digit: Char) {
        if (!enabled || typed.length >= 4) return
        typed += digit
        if (typed.length == 4) {
            val pin = typed
            typed = ""
            onPin(pin)
        }
    }
    Column(
        Modifier.fillMaxWidth().onPreviewKeyEvent {
            // Number keys of a remote or keyboard.
            val digit = it.utf16CodePoint.toChar()
            (digit in '0'..'9').also { isDigit -> if (isDigit && it.type == KeyEventType.KeyDown) type(digit) }
        },
        Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterHorizontally,
    ) {
        Text(text, color = if (isProblem) Color(0xFFFF9C9C) else Color.White.copy(alpha = 0.78f), fontSize = PovaTextSize.body, textAlign = TextAlign.Center)
        Row(Modifier.padding(vertical = PovaSpace.small), Arrangement.spacedBy(PovaSpace.roomy)) {
            repeat(4) { index ->
                Box(
                    Modifier.size(16.dp).clip(CircleShape).background(if (index < typed.length) accent else Color.Transparent)
                        .border(1.5.dp, if (index < typed.length) accent else Color.White.copy(alpha = 0.45f), CircleShape),
                )
            }
        }
        listOf("123", "456", "789", " 0<").forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.roomy)) {
                row.forEach { key ->
                    if (key == ' ') Box(Modifier.size(size))
                    else Box(
                        Modifier.size(size).pane(CircleShape).clickable(enabled = enabled) { if (key == '<') typed = typed.dropLast(1) else type(key) },
                        Alignment.Center,
                    ) {
                        val ink = Color.White.copy(alpha = if (enabled) 1f else 0.4f)
                        if (key == '<') Icon(Icons.AutoMirrored.Rounded.Backspace, "Delete digit", tint = ink, modifier = Modifier.size(22.dp))
                        else Text("$key", color = ink, fontSize = PovaTextSize.heading, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
