package com.yomidict.app.ui

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.webkit.WebView
import android.widget.Toast
import com.google.gson.Gson
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.resume

internal const val ANKI_PERMISSION = "com.ichi2.anki.permission.READ_WRITE_DATABASE"

internal class AnkiCards(private val context: Context, private val scope: CoroutineScope) {
    private companion object { val writes = Mutex() }

    private val resolver = context.contentResolver
    private val provider = Uri.parse("content://com.ichi2.anki.flashcards")
    private val preferences = context.getSharedPreferences("anki", Context.MODE_PRIVATE)
    private val gson = Gson()

    data class Deck(val id: Long, val name: String)
    data class Model(val id: Long, val name: String, val fields: List<String>)

    data class Format(
        val id: String, val name: String, val deck: Long, val model: Long, val tags: String,
        val templates: Map<String, String>, val modes: Map<String, String>, val icon: String = "＋"
    )

    enum class WriteMode(val label: String) {
        KEEP("Keep existing"), FILL("Fill if empty"), REPLACE("Replace"),
        APPEND("Append"), PREPEND("Prepend")
    }

    val sentenceTemplate =
        """<div class="example-sentence">{cloze-prefix}<span class="highlight">{cloze-body}</span>{cloze-suffix}</div>"""

    private data class Existing(val id: Long, val fields: List<String>)
    private data class EntryButton(val index: Int, val type: String)

    fun formats(type: String): MutableList<Format> {
        val json = preferences.getString("formats.$type", null) ?: return mutableListOf()
        return runCatching { gson.fromJson(json, Array<Format>::class.java).toMutableList() }
            .getOrDefault(mutableListOf())
    }

    fun saveFormat(type: String, format: Format) {
        val formats = formats(type)
        val index = formats.indexOfFirst { it.id == format.id }
        if (index < 0) formats.add(format) else formats[index] = format
        preferences.edit().putString("formats.$type", gson.toJson(formats))
            .putString("active.$type", format.id).apply()
    }

    fun activeFormat(type: String): Format? {
        val saved = formats(type)
        val id = preferences.getString("active.$type", null)
        return saved.firstOrNull { it.id == id } ?: saved.firstOrNull()
    }

    fun refreshButtons(view: WebView, page: Any?) = scope.launch {
        if (context.checkSelfPermission(ANKI_PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return@launch
        }
        val formats = listOf("term", "kanji").mapNotNull { type -> activeFormat(type)?.let { type to it } }.toMap()
        if (formats.isEmpty()) return@launch
        try {
            val entries = withTimeout(4_000) {
                var raw: String? = null
                while (raw == null || raw == "null") {
                    if (view.tag != page) return@withTimeout emptyArray<EntryButton>()
                    raw = evaluate(view, "window.ankiEntryButtons?.() ?? null")
                    if (raw == null || raw == "null") delay(80)
                }
                gson.fromJson(raw, Array<EntryButton>::class.java)
            }
            val models = withContext(Dispatchers.IO) { models().associateBy { it.id } }
            for ((index, type) in entries) {
                if (view.tag != page) return@launch
                val format = formats[type] ?: continue
                val model = models[format.model] ?: continue
                val first = model.fields.firstOrNull() ?: continue
                val template = format.templates[first]?.takeIf { it.isNotBlank() } ?: continue
                val fields = try {
                    render(view, index, page, Deck(format.deck, ""), model.copy(fields = listOf(first)),
                        mapOf(first to template), emptyList(), "")
                } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
                    continue
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    continue
                }
                val exists = withContext(Dispatchers.IO) {
                    runCatching { findExisting(model, fields.first())?.any { isInDeck(it.id, format.deck) } }
                        .getOrNull()
                }
                if (view.tag == page && exists != null) {
                    view.evaluateJavascript("window.setAnkiEntryState?.($index,$exists)", null)
                }
            }
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            // The page may contain no dictionary entries.
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("YomudictAnki", "Could not read card status", error)
        }
    }

    private suspend fun evaluate(view: WebView, expression: String): String? =
        suspendCancellableCoroutine { continuation ->
            view.evaluateJavascript(expression) {
                if (continuation.isActive) continuation.resume(it)
            }
        }

    fun saveEntry(view: WebView, index: Int, page: Any?, type: String, onFailure: (String) -> Unit) = scope.launch {
        val format = activeFormat(type)
        if (format == null) {
            onFailure(if (type == "kanji") "Save a kanji card format first." else "Save a term card format first.")
            return@launch
        }
        try {
            val (decks, models) = collection()
            val deck = decks.find { it.id == format.deck } ?: error("The saved deck is no longer available.")
            val model = models.find { it.id == format.model } ?: error("The saved note type is no longer available.")
            val templates = model.fields.associateWith { format.templates[it].orEmpty() }
            val tags = format.tags.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }.distinct()
            val fields = render(view, index, page, deck, model, templates, tags, "")
            check(plain(fields.first()).isNotBlank()) { "The first Anki field is empty. Check its template." }
            if (view.tag != page) return@launch
            val result = withContext(Dispatchers.IO) {
                writes.withLock {
                    val matches = findExisting(model, fields.first())
                        ?: error("AnkiDroid could not verify duplicates. Open AnkiDroid and try again.")
                    val inDeck = matches.filter { isInDeck(it.id, deck.id) }
                    check(inDeck.size <= 1) { "More than one matching note is in the selected deck. Resolve it in AnkiDroid." }
                    val previous = inDeck.singleOrNull()
                    if (previous == null) add(deck, model, fields, tags)
                    else {
                        val updated = merge(model, previous.fields, fields, format)
                        if (updated == previous.fields) "Already in ${deck.name}" else updateNote(previous.id, updated)
                    }
                }
            }
            message(result)
            if (view.tag == page) refreshButtons(view, page)
        } catch (_: kotlinx.coroutines.TimeoutCancellationException) {
            onFailure("Anki fields took too long to render. Check the saved templates.")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            onFailure(error.message ?: "Could not save the Anki note.")
        }
    }

    suspend fun collection(): Pair<List<Deck>, List<Model>> = withContext(Dispatchers.IO) {
        (decks() to models()).also { (decks, models) ->
            check(decks.isNotEmpty() && models.isNotEmpty()) { "Open AnkiDroid and set up your collection first." }
        }
    }

    fun deleteFormat(type: String, id: String) {
        val remaining = formats(type).filter { it.id != id }
        preferences.edit().putString("formats.$type", gson.toJson(remaining)).apply()
    }

    private fun decks(): List<Deck> = resolver.query(
        provider.buildUpon().appendPath("decks").build(), null, null, null, null
    )?.use { cursor ->
        val id = cursor.getColumnIndexOrThrow("deck_id")
        val name = cursor.getColumnIndexOrThrow("deck_name")
        val dynamic = cursor.getColumnIndex("deck_dyn")
        buildList {
            while (cursor.moveToNext()) {
                if (dynamic < 0 || cursor.getString(dynamic) in setOf("0", "false")) add(Deck(cursor.getLong(id), cursor.getString(name)))
            }
        }.sortedBy { it.name }
    }.orEmpty()

    private fun models(): List<Model> = resolver.query(
        provider.buildUpon().appendPath("models").build(), null, null, null, null
    )?.use { cursor ->
        val id = cursor.getColumnIndexOrThrow("_id")
        val name = cursor.getColumnIndexOrThrow("name")
        val fields = cursor.getColumnIndexOrThrow("field_names")
        buildList {
            while (cursor.moveToNext()) {
                add(Model(cursor.getLong(id), cursor.getString(name), cursor.getString(fields).split('\u001f')))
            }
        }.sortedBy { it.name }
    }.orEmpty()

    private suspend fun render(
        view: WebView, index: Int, page: Any?, deck: Deck, model: Model,
        templates: Map<String, String>, tags: List<String>, sentence: String
    ): List<String> = withTimeout(12_000) {
        val key = gson.toJson("anki-" + java.util.UUID.randomUUID())
        val format = gson.toJson(mapOf("deck" to deck.name, "model" to model.name,
            "fields" to templates.mapValues { mapOf("value" to it.value) }))
        view.evaluateJavascript(
            "window.prepareAnkiFields($key,$index,$format,${gson.toJson(tags)},${gson.toJson(sentence)})", null
        )
        try {
            var result: String? = null
            while (result == null || result == "null") {
                check(view.tag == page) { "The lookup changed. Open Anki from the current entry." }
                delay(80)
                result = evaluate(view, "window[$key] ?? null")
            }
            val response = JsonParser.parseString(result).asJsonObject
            response.get("error")?.let { error(it.asString) }
            val values = response.getAsJsonObject("fields")
            model.fields.map { values.get(it)?.asString.orEmpty() }
        } finally {
            view.evaluateJavascript("delete window[$key]", null)
        }
    }

    private val notes get() = Uri.withAppendedPath(provider, "notes")

    private fun isInDeck(noteId: Long, deckId: Long): Boolean {
        val cards = Uri.withAppendedPath(Uri.withAppendedPath(notes, noteId.toString()), "cards")
        val result = resolver.query(cards, arrayOf("deck_id"), null, null, null)
            ?: error("AnkiDroid could not verify the card's deck.")
        return result.use { cursor ->
            val deck = cursor.getColumnIndexOrThrow("deck_id")
            while (cursor.moveToNext()) {
                if (cursor.getLong(deck) == deckId) return@use true
            }
            false
        }
    }

    private fun findExisting(model: Model, firstField: String): List<Existing>? {
        val key = plain(firstField)
        check(key.isNotEmpty()) { "The first field must contain text for Anki matching." }
        // AnkiDroid's Instant-Add API v2 indexes a checksum of the first field.
        val stripped = firstField
            .replace(Regex("""<img src=["']?([^"'>]+)["']? ?/?>"""), " $1 ")
            .replace(Regex("""(?is)<(style|script)\b[^>]*>.*?</\1>"""), "")
            .replace(Regex("<[^>]*>"), "").replace("&nbsp;", " ")
        val normalized = Regex("&#?\\w+;").replace(stripped) { entity ->
            android.text.Html.fromHtml(entity.value, 0).toString()
        }
        val digest = java.security.MessageDigest.getInstance("SHA-1")
            .digest(normalized.toByteArray(Charsets.UTF_8))
        val checksum = java.nio.ByteBuffer.wrap(digest).int.toLong() and 0xffffffffL
        fun find(uri: Uri, filter: String): List<Existing>? {
            val query = resolver.query(uri, arrayOf("_id", "mid", "flds"), filter, null, null) ?: return null
            return query.use { cursor ->
                val id = cursor.getColumnIndexOrThrow("_id")
                val mid = cursor.getColumnIndexOrThrow("mid")
                val fields = cursor.getColumnIndexOrThrow("flds")
                buildList {
                    while (cursor.moveToNext()) {
                        val values = cursor.getString(fields).split('\u001f')
                        if (cursor.getLong(mid) == model.id && plain(values.first()) == key) {
                            add(Existing(cursor.getLong(id), values))
                        }
                    }
                }
            }
        }
        val v2 = Uri.withAppendedPath(provider, "notes_v2")
        val indexed = runCatching { find(v2, "mid=${model.id} and csum in ($checksum)") }.getOrNull()
        if (indexed != null) return indexed

        fun quote(value: String) = value.replace("\\", "\\\\").replace("\"", "\\\"")
        val search = "note:\"${quote(model.name)}\" \"${quote("${model.fields.first()}:$key")}\""
        return runCatching { find(notes, search) }.getOrNull()
    }

    private fun merge(model: Model, previous: List<String>, rendered: List<String>, format: Format): List<String> {
        check(previous.size == rendered.size) { "The Anki note fields changed. Reopen the format." }
        return model.fields.indices.map { index ->
            val old = previous[index]
            val value = rendered[index]
            val mode = WriteMode.entries.firstOrNull { it.name == format.modes[model.fields[index]] }
                ?: WriteMode.FILL
            if (value.isBlank()) old else when (mode) {
                WriteMode.KEEP -> old
                WriteMode.FILL -> if (plain(old).isEmpty() && !old.contains("<img", true) &&
                    !old.contains("[sound:", true)) value else old
                WriteMode.REPLACE -> value
                WriteMode.APPEND, WriteMode.PREPEND -> when {
                    old.isBlank() -> value
                    old.contains(value) -> old
                    mode == WriteMode.APPEND -> "$old<br>$value"
                    else -> "$value<br>$old"
                }
            }
        }
    }

    private fun plain(html: String) = android.text.Html.fromHtml(html, 0).toString().trim()

    private fun updateNote(id: Long, fields: List<String>): String {
        require(fields.none { '\u001f' in it }) { "Anki fields cannot contain the unit separator." }
        val count = resolver.update(Uri.withAppendedPath(notes, id.toString()), ContentValues().apply {
            put("flds", fields.joinToString("\u001f"))
        }, null, null)
        check(count > 0) { "AnkiDroid could not update the note." }
        return "Updated existing Anki note"
    }

    private fun add(deck: Deck, model: Model, fields: List<String>, tags: List<String>): String {
        require(fields.none { '\u001f' in it }) { "Anki fields cannot contain the unit separator." }
        val note = resolver.insert(notes, ContentValues().apply {
            put("mid", model.id)
            put("flds", fields.joinToString("\u001f"))
            put("tags", tags.joinToString(" ", prefix = " ", postfix = " "))
        }) ?: error("AnkiDroid did not add the note.")
        val cards = Uri.withAppendedPath(note, "cards")
        try {
            resolver.query(cards, arrayOf("ord"), null, null, null)?.use { cursor ->
                check(cursor.moveToFirst())
                do {
                    val card = Uri.withAppendedPath(cards, cursor.getString(0))
                    check(resolver.update(card, ContentValues().apply { put("deck_id", deck.id) }, null, null) > 0)
                } while (cursor.moveToNext())
            } ?: error("Could not read generated cards.")
        } catch (_: Exception) {
            return "Note ${note.lastPathSegment} was created. Check its deck in AnkiDroid."
        }
        return "Added to ${deck.name}"
    }

    fun defaultMarker(name: String, index: Int, type: String) = when (name.lowercase().filter { it.isLetter() }) {
        "front", "word", "expression", "vocab", "term" -> if (type == "kanji") "{character}" else "{expression}"
        "back" -> if (type == "kanji") "{glossary}" else "{furigana}<br>{glossary}"
        "reading", "kana" -> "{reading}"
        "meaning", "definition", "glossary" -> "{glossary}"
        "sentence" -> sentenceTemplate
        "context" -> "{sentence}"
        "character", "kanji" -> "{character}"
        "onyomi" -> "{onyomi}"
        "kunyomi" -> "{kunyomi}"
        "pitch", "pitchaccent" -> "{pitch-accent-graphs}"
        "frequency" -> "{frequencies}"
        "glossarybrief" -> "{glossary-brief}"
        "glossarycompact" -> "{glossary}"
        "furigana" -> "{furigana}"
        "furiganaplain" -> "{furigana-plain}"
        "pitchaccents" -> "{pitch-accents}"
        "pitchaccentgraphs" -> "{pitch-accent-graphs}"
        "pitchaccentpositions" -> "{pitch-accent-positions}"
        "clozeprefix" -> "{cloze-prefix}"
        "clozebody" -> "{cloze-body}"
        "clozesuffix" -> "{cloze-suffix}"
        "frequencies" -> "{frequencies}"
        else -> if (index == 0) { if (type == "kanji") "{character}" else "{expression}" } else ""
    }

    private fun message(text: String) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()
}
