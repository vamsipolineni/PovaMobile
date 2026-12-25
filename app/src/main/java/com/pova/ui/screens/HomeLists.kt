package com.pova.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pova.ui.components.PovaInfinityLoader
import com.pova.ui.components.RoundButton
import com.pova.ui.components.RowLine
import com.pova.ui.components.SerifName
import com.pova.ui.components.SerifTitle
import com.pova.ui.components.Text
import com.pova.ui.components.fieldColors
import com.pova.ui.components.pane
import com.pova.ui.components.pictureCard
import com.pova.ui.data.Lang
import com.pova.ui.data.ListRow
import com.pova.ui.data.MdbList
import com.pova.ui.model.PovaAppState
import com.pova.ui.theme.LocalPovaColors
import com.pova.ui.theme.PovaSpace
import com.pova.ui.theme.PovaTextSize
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Lists that people made at MDBList, as rows on Home. Found by words or by the address of the list. */
@Composable
internal fun ListsOnHome(state: PovaAppState) {
    val extras = state.catalog.extras
    val scope = rememberCoroutineScope()
    var words by remember { mutableStateOf("") }
    var found by remember { mutableStateOf<List<ListRow>?>(null) }
    var problem by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf<Long?>(null) }
    var asking by remember { mutableStateOf<Job?>(null) }
    fun ask() {
        asking?.cancel()
        asking = scope.launch {
            problem = ""
            val answer = extras.search(words)
            found = answer
            problem = if (answer == null) "MDBList did not answer. Check your key and connection." else if (answer.isEmpty()) "No public list with this name." else ""
            asking = null
        }
    }
    Column(Modifier.fillMaxWidth().pictureCard(RoundedCornerShape(24.dp)).padding(vertical = PovaSpace.large), Arrangement.spacedBy(PovaSpace.medium)) {
        Column(Modifier.padding(horizontal = PovaSpace.large), Arrangement.spacedBy(PovaSpace.micro)) {
            SerifTitle("Lists on Home")
            Text("Each list becomes a row and stays up to date", color = Color.White.copy(alpha = 0.66f), fontSize = PovaTextSize.small)
        }
        if (extras.lists.isNotEmpty()) Column {
            extras.lists.forEachIndexed { index, list ->
                if (index > 0) RowLine()
                ListLine(list) { RoundButton(Icons.Rounded.Close, "Remove list", size = 38.dp) { extras.remove(list) } }
            }
        }
        OutlinedTextField(
            words, { words = it }, Modifier.padding(horizontal = PovaSpace.large).fillMaxWidth().pane(CircleShape), singleLine = true, shape = CircleShape, colors = fieldColors(),
            placeholder = { Text("Search, or paste a list link", color = Color.White.copy(alpha = 0.45f), fontSize = PovaTextSize.strong) },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { ask() }),
            trailingIcon = { RoundButton(Icons.Rounded.Search, "Search", size = 38.dp) { ask() } },
        )
        if (found == null && asking == null) Text(
            "Show popular lists", Modifier.padding(horizontal = PovaSpace.large).clickable { words = ""; ask() }.padding(vertical = PovaSpace.tight),
            color = LocalPovaColors.current.accent, fontSize = PovaTextSize.body, fontWeight = FontWeight.Bold,
        )
        if (asking != null) Box(Modifier.fillMaxWidth(), Alignment.Center) { PovaInfinityLoader(width = 40.dp, height = 16.dp) }
        if (problem.isNotBlank()) Text(problem, Modifier.padding(horizontal = PovaSpace.large), color = Color(0xFFFF9C8F), fontSize = PovaTextSize.small)
        val shown = found.orEmpty()
        if (shown.isNotEmpty()) Column {
            shown.forEachIndexed { index, list ->
                if (index > 0) RowLine()
                val here = extras.lists.any { it.id == list.id }
                ListLine(list) {
                    if (adding == list.id) PovaInfinityLoader(width = 38.dp, height = 16.dp)
                    else RoundButton(if (here) Icons.Rounded.Check else Icons.Rounded.Add, if (here) "Added" else "Add to Home", size = 38.dp) {
                        if (here || adding != null) return@RoundButton
                        adding = list.id
                        scope.launch {
                            val full = extras.lists.size >= MdbList.MOST_LISTS
                            val done = extras.add(list)
                            adding = null
                            state.toastMessage = if (done) "Added to Home" else if (full) "Ten lists are the most. Remove one first" else "This list has nothing to show"
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ListLine(list: ListRow, end: @Composable () -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = PovaSpace.large, vertical = PovaSpace.small), Arrangement.spacedBy(PovaSpace.medium), Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f), Arrangement.spacedBy(PovaSpace.micro)) {
        SerifName(list.name, size = PovaTextSize.strong)
        val facts = listOfNotNull(list.by.takeIf { it.isNotBlank() }, list.size.takeIf { it > 0 }?.let { Lang.t("$it titles") })
        androidx.compose.material3.Text(
            facts.joinToString(" · "), color = Color.White.copy(alpha = 0.62f), fontSize = PovaTextSize.small, maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    end()
}
