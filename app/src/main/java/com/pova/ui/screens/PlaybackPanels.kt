package com.pova.ui.screens

import com.pova.ui.components.glass
import com.pova.ui.components.PovaButton
import androidx.compose.foundation.shape.CircleShape
import com.pova.ui.components.fieldColors
import com.pova.ui.components.GlassSheet
import com.pova.ui.components.accentFill
import com.pova.ui.components.pane
import com.pova.ui.theme.PovaShape
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SourceSheet(state: PovaAppState) {
    val c = LocalPovaColors.current
    var queuedTick by remember { mutableIntStateOf(0) }
    var searching by remember { mutableStateOf(false) }
    var showQueuedPill by remember { mutableStateOf(false) }
    LaunchedEffect(queuedTick) {
        if (queuedTick > 0) {
            showQueuedPill = true
            kotlinx.coroutines.delay(3400)
            showQueuedPill = false
        }
    }
    GlassSheet({ state.showStreamPicker = false }, "Available sources") {
        Box(Modifier.fillMaxWidth().fillMaxHeight(.94f)) {
            Column(Modifier.fillMaxSize().padding(horizontal = PovaSpace.large)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(PovaSpace.small), Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
                        com.pova.ui.components.SerifName(state.streamItem?.title ?: state.streamTargetLabel, size = 24.sp, lines = 2)
                        if (state.streamItem?.isSeries == true) androidx.compose.material3.Text(state.streamTargetLabel, color = Color.White.copy(alpha = 0.80f), fontSize = PovaTextSize.body, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(sourceSummary(state), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    com.pova.ui.components.PictureButton(Icons.Rounded.Refresh, "Refresh") { state.retrySources() }
                    com.pova.ui.components.PictureButton(Icons.Rounded.Search, "Search sources", main = searching) { searching = !searching }
                }
                SourceList(
                    state,
                    c.accent,
                    false,
                    Modifier.weight(1f, fill = false),
                    onQueued = { queuedTick++ },
                    searching = searching,
                ) { state.playSource(it) }
            }
            androidx.compose.animation.AnimatedVisibility(
                visible = showQueuedPill,
                enter = androidx.compose.animation.slideInVertically(
                    animationSpec = androidx.compose.animation.core.spring(dampingRatio = 0.78f, stiffness = 380f),
                ) { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = PovaSpace.large, vertical = PovaSpace.roomy),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .glass(CircleShape, dense = true)
                        .padding(start = 16.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(PovaSpace.small)) {
                        Icon(Icons.Rounded.CheckCircle, null, tint = c.accent, modifier = Modifier.size(18.dp))
                        Text("Added to Downloads", color = Color.White, fontSize = PovaTextSize.body, fontWeight = FontWeight.Bold)
                    }
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .accentFill()
                            .clickable {
                                showQueuedPill = false
                                state.showStreamPicker = false
                                state.selectedDetails = null
                                state.librarySubTab = "Downloads"
                                state.currentTab = com.pova.ui.model.MainTab.LIBRARY
                            }
                            .padding(horizontal = PovaSpace.roomy, vertical = PovaSpace.tight),
                    ) {
                        Text("Open", color = c.onAccent, fontSize = PovaTextSize.small, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PlayerOption(text:String,selected:Boolean=false,onClick:()->Unit) {
    val accent = LocalPovaColors.current.accent
    Row(Modifier.fillMaxWidth().clip(PovaShape.small).background(if(selected)accent.copy(.17f) else Color.Transparent)
        .clickable(onClick=onClick).padding(12.dp),verticalAlignment=Alignment.CenterVertically){
        Text(text,Modifier.weight(1f),color=Color.White,fontSize=PovaTextSize.body,maxLines=2,overflow=TextOverflow.Ellipsis)
        if(selected)Icon(Icons.Rounded.Check,null,tint=accent)
    }
}
