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
import com.pova.ui.components.GlassDialog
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
    state.shell.pinAction?.let { action ->
        var wrong by remember { mutableStateOf(false) }
        var waitMs by remember { mutableLongStateOf(state.pin.waitMs) }
        LaunchedEffect(waitMs > 0L) {
            while (waitMs > 0L) {
                delay(500)
                waitMs = state.pin.waitMs
            }
        }
        PinDialog(
            "For grown-ups", when {
                waitMs > 0L -> "Too many tries. Wait ${waitMs / 1_000L + 1} seconds"
                wrong -> "That is not the PIN. Try again"
                else -> "Enter the PIN to go on"
            },
            isProblem = wrong || waitMs > 0L, enabled = waitMs <= 0L, onDismiss = { state.shell.pinAction = null },
        ) { pin ->
            if (state.pin.opens(pin)) {
                state.shell.pinAction = null
                action()
            } else {
                wrong = true
                waitMs = state.pin.waitMs
            }
        }
    }
    if (state.shell.choosingPin) {
        var first by remember { mutableStateOf<String?>(null) }
        var differs by remember { mutableStateOf(false) }
        PinDialog(
            if (first == null) "Choose a PIN" else "Enter it once more",
            if (differs) "Those were not the same. Choose again" else "Four digits that lead out of a kids profile. Remember them: nobody can look them up.",
            isProblem = differs, onDismiss = { state.shell.choosingPin = false },
        ) { pin ->
            when (first) {
                null -> { first = pin; differs = false }
                pin -> {
                    state.pin.set(pin)
                    state.shell.choosingPin = false
                    state.toastMessage = "PIN saved"
                }
                else -> { first = null; differs = true }
            }
        }
    }
}

@Composable
internal fun PinDialog(title: String, text: String, isProblem: Boolean, onDismiss: () -> Unit, enabled: Boolean = true, onPin: (String) -> Unit) {
    val c = LocalPovaColors.current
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
    GlassDialog(onDismiss, title) {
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
                        Modifier.size(16.dp).clip(CircleShape).background(if (index < typed.length) c.accent else Color.Transparent)
                            .border(1.5.dp, if (index < typed.length) c.accent else Color.White.copy(alpha = 0.45f), CircleShape),
                    )
                }
            }
            listOf("123", "456", "789", " 0<").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(PovaSpace.roomy)) {
                    row.forEach { key ->
                        if (key == ' ') Box(Modifier.size(60.dp))
                        else Box(
                            Modifier.size(60.dp).pane(CircleShape).clickable(enabled = enabled) { if (key == '<') typed = typed.dropLast(1) else type(key) },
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
}
