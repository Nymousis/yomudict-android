package com.yomidict.app.ui

import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import java.util.UUID

@Composable
internal fun AnkiSettingsScreen() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cards = remember(context, scope) { AnkiCards(context, scope) }
    val installed = context.packageManager.resolveContentProvider("com.ichi2.anki.flashcards", 0) != null
    var allowed by remember {
        mutableStateOf(context.checkSelfPermission(ANKI_PERMISSION) == PackageManager.PERMISSION_GRANTED)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it }
    var catalog by remember { mutableStateOf<Pair<List<AnkiCards.Deck>, List<AnkiCards.Model>>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(0) }
    LaunchedEffect(allowed, retry) {
        if (installed && allowed) {
            error = null
            try {
                catalog = cards.collection()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                error = exception.message ?: "Could not read the AnkiDroid collection."
            }
        }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Text(ui("Anki Cards"), Modifier.padding(top = 16.dp, bottom = 8.dp),
            style = MaterialTheme.typography.headlineSmall)
        when {
            !installed -> Text(ui("Install AnkiDroid to configure card formats."))
            !allowed -> {
                Text(ui("Allow yomudict to read decks and add cards."))
                Button(onClick = { permission.launch(ANKI_PERMISSION) }) { Text(ui("Grant access")) }
            }
            error != null -> {
                Text(ui(error.orEmpty()), color = MaterialTheme.colorScheme.error)
                OutlinedButton(onClick = { retry++ }) { Text(ui("Retry")) }
            }
            catalog == null -> LinearProgressIndicator(Modifier.fillMaxWidth())
            else -> {
                val (decks, models) = checkNotNull(catalog)
                var type by remember { mutableStateOf("term") }
                TabRow(selectedTabIndex = if (type == "term") 0 else 1) {
                    Tab(selected = type == "term", onClick = { type = "term" }, text = { Text(ui("Term")) })
                    Tab(selected = type == "kanji", onClick = { type = "kanji" }, text = { Text(ui("Kanji")) })
                }
                val termEdits = remember { AnkiFormatEdits() }
                val kanjiEdits = remember { AnkiFormatEdits() }
                androidx.compose.runtime.key(type) {
                    AnkiFormatEditor(cards, type, decks, models, if (type == "term") termEdits else kanjiEdits)
                }
            }
        }
    }
}

private class AnkiFormatEdits {
    var drafts by mutableStateOf<Map<String, AnkiCards.Format>>(emptyMap())
    var selectedId by mutableStateOf<String?>(null)
}

@Composable
private fun AnkiFormatEditor(
    cards: AnkiCards, type: String, decks: List<AnkiCards.Deck>, models: List<AnkiCards.Model>,
    edits: AnkiFormatEdits
) {
    var saved by remember { mutableStateOf(cards.formats(type)) }
    var activeId by remember { mutableStateOf(cards.activeFormat(type)?.id) }
    var delete by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    fun newFormat(): AnkiCards.Format {
        val active = saved.find { it.id == activeId }
        val model = models.find { it.id == active?.model } ?: models.find { it.name == "Basic" } ?: models.first()
        val deck = decks.find { it.id == active?.deck } ?: decks.first()
        val defaultName = if (type == "kanji") "Kanji" else "Expression"
        val names = (saved + edits.drafts.values).map { it.name }.toSet()
        val name = if (names.isEmpty()) defaultName
            else generateSequence(1) { it + 1 }.map { "Format $it" }.first { it !in names }
        return AnkiCards.Format(UUID.randomUUID().toString(), name, deck.id, model.id,
            active?.tags ?: "yomudict", emptyMap(), emptyMap())
    }

    val tabs = saved.map { edits.drafts[it.id] ?: it } +
        edits.drafts.values.filter { draft -> saved.none { it.id == draft.id } }
    val format = tabs.find { it.id == edits.selectedId } ?: tabs.find { it.id == activeId } ?: tabs.firstOrNull()
    fun edit(draft: AnkiCards.Format) {
        edits.drafts += draft.id to draft
        edits.selectedId = draft.id
        feedback = null
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (format != null) {
                val scroll = rememberLazyListState()
                LaunchedEffect(format.id) {
                    val index = tabs.indexOfFirst { it.id == format.id }
                    val layout = scroll.layoutInfo
                    val fullyVisible = layout.visibleItemsInfo.any {
                        it.index == index && it.offset >= layout.viewportStartOffset &&
                            it.offset + it.size <= layout.viewportEndOffset
                    }
                    if (index >= 0 && !fullyVisible) scroll.animateScrollToItem(index)
                }
                LazyRow(
                    modifier = Modifier.weight(1f).selectableGroup(),
                    state = scroll
                ) {
                    items(tabs, key = { it.id }) { tab ->
                        val selected = tab.id == format.id
                        val untitled = ui("New format")
                        val label = tab.name.ifBlank { untitled }
                        val colors = MaterialTheme.colorScheme
                        Box(
                            modifier = Modifier.widthIn(min = 104.dp, max = 208.dp).height(48.dp)
                                .selectable(selected = selected, role = Role.Tab, onClick = {
                                    edits.selectedId = tab.id
                                    feedback = null
                                }),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                if (tab.id == activeId) "$label · ${ui("Active")}" else label,
                                modifier = Modifier.padding(horizontal = 16.dp),
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) colors.primary else colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (selected) {
                                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(3.dp)
                                    .background(colors.primary))
                            }
                        }
                    }
                }
            } else {
                Text(ui("No formats yet"), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            }
            IconButton(onClick = { edit(newFormat()) }, modifier = Modifier.size(48.dp)) {
                Icon(Icons.Default.Add, contentDescription = ui("Add format"))
            }
        }
        if (format == null) return@Column
        val model = models.find { it.id == format.model }
        val deck = decks.find { it.id == format.deck }
        fun mode(field: String): AnkiCards.WriteMode =
            AnkiCards.WriteMode.entries.find { it.name == format.modes[field] }
                ?: if (field.equals("sentence", true)) AnkiCards.WriteMode.APPEND else AnkiCards.WriteMode.FILL

        val fieldScroll = androidx.compose.runtime.key(format.id) { rememberScrollState() }
        Column(
            Modifier.weight(1f).verticalScroll(fieldScroll).padding(vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedTextField(format.name, { edit(format.copy(name = it)) }, Modifier.fillMaxWidth(),
                label = { Text(ui("Format name")) }, singleLine = true)
            AnkiMenu(ui("Deck"), decks, { it.name }, deck) { edit(format.copy(deck = it.id)) }
            AnkiMenu(ui("Note type"), models, { it.name }, model) {
                if (it.id != format.model) edit(format.copy(model = it.id, templates = emptyMap(), modes = emptyMap()))
            }
            OutlinedTextField(format.tags, { edit(format.copy(tags = it)) }, Modifier.fillMaxWidth(),
                label = { Text(ui("Tags")) }, singleLine = true)
            HorizontalDivider()
            Text(ui("Fields"), style = MaterialTheme.typography.titleMedium)
            model?.fields?.forEachIndexed { index, field ->
                val value = format.templates[field] ?: cards.defaultMarker(field, index, type)
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(value, { edit(format.copy(templates = format.templates + (field to it))) },
                            Modifier.fillMaxWidth(), label = { Text(field) }, minLines = 1, maxLines = 5)
                        val highlighted = ui("Highlighted sentence (HTML)")
                        val markers = if (type == "kanji") listOf("{character}", "{onyomi}", "{kunyomi}", "{glossary}")
                        else listOf("{expression}", "{reading}", "{furigana}", "{glossary}", "{glossary-brief}",
                            "{pitch-accents}", "{pitch-accent-graphs}", "{frequencies}")
                        AnkiMenu(ui("Insert marker"), markers + listOf("{sentence}", "{cloze-prefix}", "{cloze-body}",
                            "{cloze-suffix}", highlighted), { it }, null) {
                            val updated = if (it == highlighted) cards.sentenceTemplate else value + it
                            edit(format.copy(templates = format.templates + (field to updated)))
                        }
                        val modeLabels = AnkiCards.WriteMode.entries.associateWith { ui(it.label) }
                        AnkiMenu(ui("Update existing"), AnkiCards.WriteMode.entries, modeLabels::getValue, mode(field)) {
                            edit(format.copy(modes = format.modes + (field to it.name)))
                        }
                    }
                }
            }
            TextButton(onClick = { delete = true }) {
                Text(ui(if (saved.any { it.id == format.id }) "Delete format" else "Discard format"),
                    color = MaterialTheme.colorScheme.error)
            }
        }
        HorizontalDivider()
        feedback?.let { Text(ui(it), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall) }
        Button(
            onClick = {
                val fields = checkNotNull(model).fields
                val templates = fields.mapIndexed { index, field ->
                    field to (format.templates[field] ?: cards.defaultMarker(field, index, type))
                }.toMap()
                if (templates[fields.first()].isNullOrBlank()) {
                    feedback = "Set a template for the first field."
                } else {
                    val updated = format.copy(name = format.name.trim(), templates = templates,
                        modes = fields.associateWith { mode(it).name })
                    cards.saveFormat(type, updated)
                    saved = cards.formats(type)
                    activeId = updated.id
                    edits.drafts -= updated.id
                    edits.selectedId = updated.id
                    feedback = "Saved as the active format."
                }
            },
            enabled = model != null && deck != null && format.name.isNotBlank(),
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        ) { Text(ui("Save and use format")) }
        if (delete) {
            val isSaved = saved.any { it.id == format.id }
            val action = ui(if (isSaved) "Delete" else "Discard")
            AlertDialog(
                onDismissRequest = { delete = false },
                title = { Text("$action ${format.name.ifBlank { "format" }}?") },
                dismissButton = { TextButton(onClick = { delete = false }) { Text(ui("Cancel")) } },
                confirmButton = {
                    TextButton(onClick = {
                        if (isSaved) cards.deleteFormat(type, format.id)
                        edits.drafts -= format.id
                        saved = cards.formats(type)
                        activeId = cards.activeFormat(type)?.id
                        edits.selectedId = activeId
                        delete = false
                        feedback = null
                    }) { Text(action) }
                }
            )
        }
    }
}

@Composable
private fun <T> AnkiMenu(label: String, options: List<T>, name: (T) -> String, selected: T?, select: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (selected == null) label else "$label · ${name(selected)}", Modifier.weight(1f))
                Text(" ▾")
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { item ->
                DropdownMenuItem(text = { Text(name(item)) }, onClick = {
                    open = false
                    select(item)
                })
            }
        }
    }
}
