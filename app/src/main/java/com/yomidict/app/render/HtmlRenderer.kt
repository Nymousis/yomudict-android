package com.yomidict.app.render

import com.yomidict.app.db.TermRow
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.yomidict.app.db.KanjiRow
import com.yomidict.app.search.JapaneseUtils
import com.yomidict.app.search.LookupResult
import com.yomidict.app.search.MatchedTerm
import com.yomidict.app.search.SentenceToken
import java.net.URLEncoder

object HtmlRenderer {

    fun renderLookup(
        result: LookupResult,
        darkMode: Boolean,
        showKanjiSection: Boolean = true,
        selectedTokenIndex: Int? = null,
        contextSentence: String? = null,
        contextOffset: Int? = null
    ): String {
        val sb by lazy { StringBuilder(htmlHeader(darkMode, result.dictionaryStyles)) }

        if (result.query.isEmpty()) {
            sb.append("""<div class="empty">Enter a Japanese word or sentence, romaji, or a Russian translation.</div>""")
            sb.append(htmlFooter())
            return sb.toString()
        }

        // Reverse search results (Russian/English -> Japanese)
        if (result.reverseMatches.isNotEmpty() && result.matchedTerms.isEmpty() && result.sentenceTokens.isEmpty()) {
            sb.append("""<div class="section-title">Translation matches (${result.reverseMatches.size})</div>""")
            for (item in result.reverseMatches) {
                val qEnc = urlEnc(item.expression)
                sb.append("""<a class="rev-card" href="?query=$qEnc">""")
                sb.append("""<div class="rev-head"><span class="rev-expr">${esc(item.expression)}</span>""")
                if (item.reading.isNotEmpty() && item.reading != item.expression) {
                    sb.append(""" <span class="rev-read">${esc(item.reading)}</span>""")
                }
                sb.append("</div>")
                if (item.preview.isNotEmpty()) {
                    sb.append("""<div class="rev-prev">${esc(item.preview)}</div>""")
                }
                sb.append("</a>")
            }
            sb.append(htmlFooter())
            return sb.toString()
        }

        if (selectedTokenIndex == null && result.showSentenceOverview && result.sentenceTokens.size >= 2) {
            renderSentenceBreakdown(sb, result, showKanjiSection)
            sb.append(htmlFooter())
            return sb.toString()
        }

        val token = selectedTokenIndex?.let { result.sentenceTokens.getOrNull(it) }
        val query = token?.surface ?: result.query
        val terms = token?.matches ?: result.matchedTerms
        val grammar = if (token == null) result.grammarMatches else emptyList()
        val kanji = if (token == null && showKanjiSection) result.kanjiRows else emptyList()
        return displayPage(result, query, (terms + grammar).distinctBy { it.row.id }, kanji, darkMode,
            contextSentence ?: result.query,
            if (contextSentence != null) contextOffset?.plus(token?.startIndex ?: 0) else token?.startIndex)
    }

    private val gson = com.google.gson.Gson()

    private fun displayPage(
        result: LookupResult?, query: String, terms: List<MatchedTerm>, kanji: List<KanjiRow>, dark: Boolean,
        sourceSentence: String? = null, tokenOffset: Int? = null
    ): String {
        val groups = terms.groupBy { it.row.expression to it.row.reading }.values
            .sortedWith(compareByDescending<List<MatchedTerm>> { group -> group.maxOf { it.matchedSource.length } }
                .thenBy { group -> group.minOf { result?.dictPriorities?.get(it.row.dictId) ?: 999 } })
            .map { group -> group.sortedBy { result?.dictPriorities?.get(it.row.dictId) ?: 999 } }
        val payload = gson.toJson(mapOf(
            "query" to query, "sourceSentence" to sourceSentence, "tokenOffset" to tokenOffset, "groups" to groups, "kanji" to kanji,
            "meta" to result?.metaByExpr.orEmpty(), "tags" to result?.tagDetails.orEmpty(),
            "styles" to result?.dictionaryStyles.orEmpty()
        ))
        return """
<!doctype html>
<html lang="en" data-page-type="popup" data-theme="${if (dark) "dark" else "light"}"
 data-term-display-mode="ruby" data-frequency-display-mode="split-tags" data-average-frequency="false"
 data-show-pronunciation-text="true" data-show-pronunciation-graph="true"
 data-show-pronunciation-downstep-position="true" data-compact-tags="true" data-anki-enabled="false" data-audio-enabled="false">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; connect-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:">
<link rel="stylesheet" href="/yomitan/material.css">
<link rel="stylesheet" href="/yomitan/display.css">
<link rel="stylesheet" href="/yomitan/display-pronunciation.css">
<link rel="stylesheet" href="/yomitan/structured-content.css">
<link rel="stylesheet" href="/yomitan/android.css">
<script type="module" src="/yomitan/entries.js"></script>
</head><body><template id="payload">${esc(payload)}</template>
<main id="dictionary-entries"></main><div id="tip-toast" hidden></div></body></html>
"""
    }

    private fun renderSentenceBreakdown(sb: StringBuilder, result: LookupResult, showKanjiSection: Boolean) {
        val wordTokens = result.sentenceTokens.filter { !it.isParticle }
        val particleTokens = LinkedHashMap<String, SentenceToken>().apply {
            for (t in result.sentenceTokens) {
                if (t.isParticle && t.surface !in this) put(t.surface, t)
            }
        }.values.toList()

        // 1. Content words in sentence order
        if (wordTokens.isNotEmpty()) {
            sb.append("""<div class="section-title">Words (${wordTokens.size})</div>""")
            for (tok in wordTokens) {
                renderTokenCard(sb, tok, result.dictPriorities)
            }
        }

        // 2. Grammar constructions detected across the sentence (e.g., from Naminori / DOJG)
        if (result.grammarMatches.isNotEmpty()) {
            sb.append("""<div class="section-title">Grammar and patterns (${result.grammarMatches.size})</div>""")
            renderGrammarCards(sb, result.grammarMatches, result.dictPriorities)
        }

        // 3. Dedicated category for grammatical particles (は, が, を, に, で, の, ので...)
        if (particleTokens.isNotEmpty()) {
            sb.append("""<div class="section-title">Particles (${particleTokens.size})</div>""")
            for (tok in particleTokens) {
                renderTokenCard(sb, tok, result.dictPriorities)
            }
        }

        // 4. Kanji in sentence
        if (showKanjiSection && result.kanjiRows.isNotEmpty()) {
            sb.append("""<div class="section-title">Kanji (${result.kanjiRows.size})</div>""")
            for (kr in result.kanjiRows) {
                renderKanjiCard(sb, kr)
            }
        }
    }

    private fun renderTokenCard(sb: StringBuilder, tok: SentenceToken, dictPrio: Map<Long, Int>) {
        val sortedMatches = tok.matches.sortedWith(
            compareBy<MatchedTerm> { dictPrio[it.row.dictId] ?: 999 }
                .thenByDescending { it.row.score }
                .thenBy { it.reasons.size }
        )
        val first = sortedMatches.firstOrNull()
        val cardClass = if (tok.isParticle) "entry-card particle-card" else "entry-card"
        sb.append("""<div class="$cardClass">""")
        sb.append("""<div class="headword-row">""")
        sb.append("""<div class="headword-main">""")
        if (first != null && first.row.reading.isNotEmpty() && first.row.reading != first.row.expression) {
            sb.append("""<div class="reading">${esc(first.row.reading)}</div>""")
        }
        sb.append("""<div class="expression token-expr">""")
        sb.append(renderClickableExpression(tok.surface))
        val targetQ = first?.row?.expression ?: tok.surface
        if (first != null && first.row.expression != tok.surface) {
            sb.append(""" <a class="base-form" href="?query=${urlEnc(targetQ)}">(${esc(first.row.expression)})</a>""")
        } else {
            sb.append(""" <a class="base-form" href="?query=${urlEnc(targetQ)}">↗</a>""")
        }
        sb.append("</div></div>")
        if (tok.isParticle) {
            sb.append("""<span class="prt-pill">particle</span>""")
        }
        sb.append("</div>")

        if (first != null && first.reasons.isNotEmpty()) {
            sb.append("""<div class="deinflect">${esc(tok.surface)} → ${esc(first.reasons.joinToString(" ← "))}</div>""")
        }

        if (sortedMatches.isEmpty()) {
            sb.append("""<div class="muted-note">No dictionary entry</div>""")
        } else {
            // Show up to 1 top entry per dictionary (ordered strictly by dictionary priority)
            val seenDicts = HashSet<Long>()
            for (mt in sortedMatches) {
                if (!seenDicts.add(mt.row.dictId)) continue
                sb.append("""<div class="dict-block">""")
                sb.append("""<span class="dict-badge">${esc(mt.row.dictTitle)}</span>""")
                sb.append("""<div class="gloss-body">""")
                renderGlossArray(sb, mt.row)
                sb.append("</div></div>")
            }
        }
        sb.append("</div>")
    }

    private fun renderGrammarCards(sb: StringBuilder, matches: List<MatchedTerm>, dictPrio: Map<Long, Int>) {
        val sorted = matches.sortedWith(
            compareBy<MatchedTerm> { dictPrio[it.row.dictId] ?: 999 }
                .thenByDescending { it.matchedSource.length }
                .thenByDescending { it.row.score }
        )
        for (mt in sorted) {
            sb.append("""<div class="entry-card grammar-card">""")
            sb.append("""<div class="headword-row">""")
            sb.append("""<div class="headword-main">""")
            if (mt.row.reading.isNotEmpty() && mt.row.reading != mt.row.expression) {
                sb.append("""<div class="reading">${esc(mt.row.reading)}</div>""")
            }
            sb.append("""<div class="expression grammar-expr"><a class="token-link" href="?query=${urlEnc(mt.row.expression)}">${esc(mt.row.expression)}</a></div>""")
            sb.append("</div>")
            sb.append("""<span class="grammar-pill">${esc(mt.row.dictTitle)}</span>""")
            sb.append("</div>")
            sb.append("""<div class="gloss-body">""")
            renderGlossArray(sb, mt.row)
            sb.append("</div></div>")
        }
    }

    fun renderKanjiOnly(kanjiRows: List<KanjiRow>, charQuery: String, darkMode: Boolean): String =
        displayPage(null, charQuery, emptyList(), kanjiRows, darkMode)

    private fun renderKanjiCard(sb: StringBuilder, kr: KanjiRow) {
        sb.append("""<div class="kanji-card">""")
        sb.append("""<div class="kanji-top">""")
        sb.append("""<div class="kanji-char">${esc(kr.character)}</div>""")
        sb.append("""<div class="kanji-info">""")
        sb.append("""<span class="dict-badge">${esc(kr.dictTitle)}</span>""")
        val meanings = try {
            JsonParser.parseString(kr.meaningsJson).asJsonArray.map { it.asString }
        } catch (_: Exception) {
            emptyList()
        }
        if (meanings.isNotEmpty()) {
            sb.append("""<div class="kanji-meanings">${esc(meanings.joinToString("; "))}</div>""")
        }
        if (kr.onyomi.isNotEmpty()) {
            sb.append("""<div class="kanji-read"><b>On:</b> ${esc(kr.onyomi)}</div>""")
        }
        if (kr.kunyomi.isNotEmpty()) {
            sb.append("""<div class="kanji-read"><b>Kun:</b> ${esc(kr.kunyomi)}</div>""")
        }
        sb.append("</div></div>")

        val stats = try {
            JsonParser.parseString(kr.statsJson).asJsonObject
        } catch (_: Exception) {
            JsonObject()
        }
        if (stats.size() > 0) {
            sb.append("""<div class="kanji-stats">""")
            val labels = mapOf(
                "strokes" to "Strokes",
                "grade" to "Grade",
                "freq" to "Frequency",
                "jlpt_old" to "JLPT",
                "radical" to "Radical",
                "nanori" to "Nanori"
            )
            for ((k, v) in stats.entrySet()) {
                val lbl = labels[k] ?: k
                sb.append("""<span class="stat-chip">${esc(lbl)}: <b>${esc(v.asString)}</b></span>""")
            }
            sb.append("</div>")
        }
        sb.append("</div>")
    }

    private fun renderClickableExpression(expr: String): String {
        val sb = StringBuilder()
        for (c in expr) {
            if (JapaneseUtils.isKanji(c)) {
                sb.append("""<a class="kanji-link" href="yomidict://kanji/${urlEnc(c.toString())}">${esc(c.toString())}</a>""")
            } else {
                sb.append(esc(c.toString()))
            }
        }
        return sb.toString()
    }

    // JSON stays inert until the local module reads it with textContent.
    private fun renderGlossArray(sb: StringBuilder, row: TermRow) {
        sb.append("""<div class="definition-item" data-id="${row.dictId}" data-dictionary="${esc(row.dictTitle)}">""")
        sb.append(esc(row.glossJson))
        sb.append("</div>")
    }

    private fun esc(s: String): String =
        s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")

    private fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun htmlHeader(dark: Boolean, styles: Map<Long, String>): String {
        val bg = if (dark) "#121316" else "#F6F7FA"
        val card = if (dark) "#1C1E24" else "#FFFFFF"
        val fg = if (dark) "#E8EAF0" else "#1A1C22"
        val muted = if (dark) "#9AA0AE" else "#646B7A"
        val border = if (dark) "#2C303A" else "#E3E6EE"
        val link = if (dark) "#6EA8FE" else "#1D5FD1"
        val badgeBg = if (dark) "#2B3A55" else "#E6EEF9"
        val badgeFg = if (dark) "#9EC5FE" else "#1F4E8C"
        val grammarAccent = if (dark) "#A78BFA" else "#6D28D9"
        val prtBg = if (dark) "#233B34" else "#E6F4F0"
        val prtFg = if (dark) "#6EE7B7" else "#1E6B52"

        return """
<!DOCTYPE html>
<html lang="en" data-theme="${if (dark) "dark" else "light"}">
<head>
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:">
<link rel="stylesheet" href="/yomitan/display-pronunciation.css">
<link rel="stylesheet" href="/yomitan/pitch.css">
<script type="module" src="/yomitan/pitch.js"></script>
<script type="module" src="/yomitan/render.js"></script>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=2.0">
<style>
  * { box-sizing: border-box; }
  body {
    margin: 0;
    padding: 10px 12px 36px 12px;
    background: $bg;
    color: $fg;
    font-family: -apple-system, BlinkMacSystemFont, "Noto Sans", "Noto Sans JP", sans-serif;
    font-size: 15px;
    line-height: 1.5;
    word-wrap: break-word;
  }
  a { color: $link; text-decoration: none; }
  a:active { opacity: 0.65; }
  .empty {
    text-align: center;
    color: $muted;
    padding: 48px 16px;
    font-size: 15px;
  }
  .muted-note { color: $muted; font-size: 13px; }
  .section-title {
    font-size: 13px;
    font-weight: 700;
    text-transform: uppercase;
    letter-spacing: 0.04em;
    color: $muted;
    margin: 14px 4px 8px 4px;
  }
  .entry-card, .kanji-card {
    background: $card;
    border: 1px solid $border;
    border-radius: 12px;
    padding: 12px 14px;
    margin-bottom: 10px;
  }
  .grammar-card {
    border-left: 4px solid $grammarAccent;
  }
  .particle-card {
    border-left: 4px solid $prtFg;
  }
  .headword-row {
    display: flex;
    flex-wrap: wrap;
    align-items: flex-end;
    justify-content: space-between;
    gap: 6px;
    margin-bottom: 6px;
  }
  .reading {
    font-size: 13px;
    color: $muted;
    line-height: 1.2;
  }
  .expression {
    font-size: 24px;
    font-weight: 700;
    line-height: 1.25;
  }
  .token-expr, .grammar-expr { font-size: 20px; }
  .base-form { font-size: 14px; font-weight: 400; color: $muted; }
  a.token-link { color: inherit; }
  a.kanji-link {
    color: inherit;
    border-bottom: 1px dotted $muted;
  }
  .deinflect {
    font-size: 12.5px;
    color: $muted;
    margin-bottom: 8px;
  }
  .meta-row {
    display: flex;
    flex-wrap: wrap;
    gap: 4px;
  }
  .freq-pill {
    font-size: 11px;
    font-weight: 700;
    padding: 2px 6px;
    border-radius: 5px;
    background: $badgeBg;
    color: $badgeFg;
  }
  .grammar-pill {
    font-size: 11px;
    font-weight: 700;
    padding: 2px 7px;
    border-radius: 5px;
    background: $grammarAccent;
    color: #fff;
  }
  .prt-pill {
    font-size: 11px;
    font-weight: 700;
    padding: 2px 7px;
    border-radius: 5px;
    background: $prtBg;
    color: $prtFg;
  }
  .dict-block {
    border-top: 1px solid $border;
    padding-top: 8px;
    margin-top: 8px;
  }
  .dict-block:first-of-type {
    border-top: none;
    padding-top: 2px;
    margin-top: 2px;
  }
  .dict-badge {
    display: inline-block;
    font-size: 11px;
    font-weight: 700;
    padding: 1px 7px;
    border-radius: 5px;
    background: $badgeBg;
    color: $badgeFg;
    margin-bottom: 5px;
  }
  .gloss-body ol, .gloss-body ul {
    margin: 4px 0;
    padding-left: 20px;
  }
  details > summary {
    cursor: pointer;
    user-select: none;
    padding: 2px 0;
  }
  ruby rt {
    font-size: 0.65em;
    color: $muted;
  }
  .kanji-top {
    display: flex;
    gap: 14px;
    align-items: flex-start;
  }
  .kanji-char {
    font-size: 46px;
    line-height: 1.1;
    font-weight: 500;
    min-width: 54px;
    text-align: center;
  }
  .kanji-meanings {
    font-size: 15px;
    font-weight: 600;
    margin: 4px 0;
  }
  .kanji-read {
    font-size: 13.5px;
    color: $fg;
  }
  .kanji-stats {
    display: flex;
    flex-wrap: wrap;
    gap: 6px;
    margin-top: 10px;
    padding-top: 8px;
    border-top: 1px solid $border;
  }
  .stat-chip {
    font-size: 12px;
    background: $bg;
    border: 1px solid $border;
    border-radius: 6px;
    padding: 2px 8px;
    color: $muted;
  }
  .stat-chip b { color: $fg; }
  .rev-card {
    display: block;
    background: $card;
    border: 1px solid $border;
    border-radius: 10px;
    padding: 10px 12px;
    margin-bottom: 8px;
    color: inherit;
  }
  .rev-expr { font-size: 18px; font-weight: 700; }
  .rev-read { font-size: 13px; color: $muted; margin-left: 6px; }
  .rev-prev { font-size: 13.5px; color: $muted; margin-top: 3px; }
  #tip-toast {
    position: fixed;
    left: 50%;
    bottom: 18px;
    transform: translateX(-50%);
    background: rgba(20,22,28,0.92);
    color: #fff;
    padding: 7px 14px;
    border-radius: 20px;
    font-size: 13px;
    max-width: 90%;
    text-align: center;
    opacity: 0;
    pointer-events: none;
    transition: opacity 0.2s;
    z-index: 999;
  }
  #tip-toast.show { opacity: 1; }
  :root {
    --font-size-no-units: 15;
    --line-height: 1.5;
    --text-color: $fg;
    --text-color-light2: $border;
    --text-color-light3: $muted;
    --background-color-dark1: $bg;
    --gloss-image-background-color: $bg;
    --accent-color: $link;
    --accent-color-dark: $link;
    --link-color: $link;
    --list-padding1: 1.5em;
    --list-padding2: 1.25em;
  }
  .definition-item:not([data-ready]) { visibility: hidden; }
</style>
</head>
<body>
${styles.entries.joinToString("") { (id, css) -> """<template id="css-$id">${esc(css)}</template>""" }}
""".trimIndent()
    }

    private fun htmlFooter(): String = """
<div id="tip-toast"></div>
</body>
</html>
""".trimIndent()
}
