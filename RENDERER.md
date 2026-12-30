# Structured Content in Android WebView

Upstream [Yomitan commit 93f66dd291bf3ed82a8841ed3cc8bc12c7141f0b](https://github.com/yomidevs/yomitan/tree/93f66dd291bf3ed82a8841ed3cc8bc12c7141f0b) supplies the following unmodified files under `app/src/main/assets/yomitan/`. Keep the copyright notices and bundled GPLv3 license. The upstream source headers specify GPL-3.0-or-later.

| Upstream | Local |
| --- | --- |
| ext/js/display/structured-content-generator.js | display/structured-content-generator.js |
| ext/js/language/text-utilities.js | language/text-utilities.js |
| ext/js/language/CJK-util.js | language/CJK-util.js |
| ext/js/language/ja/japanese.js | language/ja/japanese.js |
| ext/js/language/zh/chinese.js | language/zh/chinese.js |
| ext/css/structured-content.css | structured-content.css |
| ext/js/display/pronunciation-generator.js | display/pronunciation-generator.js |
| ext/css/display-pronunciation.css | display-pronunciation.css |
| LICENSE | LICENSE |
| ext/js/display/display-generator.js | display/display-generator.js |
| ext/js/dictionary/dictionary-data-util.js | dictionary/dictionary-data-util.js |
| ext/js/dom/html-template-collection.js | dom/html-template-collection.js |
| ext/js/core/extension-error.js | core/extension-error.js |
| ext/js/core/safe-performance.js | core/safe-performance.js |
| ext/templates-display.html | templates-display.html |
| ext/css/display.css | display.css |
| ext/css/material.css | material.css |

## Display integration

HtmlRenderer.displayPage serializes lookup groups, tags, metadata and dictionary styles into inert template text. entries.js converts these records into the objects used by DisplayGenerator.createTermEntry and createKanjiEntry. The Android subclass selects media by dictionary ID and uses the existing WebView image adapter. Dictionary styles use CSS @scope on each definition, which requires a recent WebView. Selectors targeting ancestors outside the scope can differ from the extension. The sentence overview and reverse lookup retain the app layout. Choosing a token opens a full entry.

The local fetch and log adapters replace extension services. data/anki-note-data-creator.js contains only getFrequencyNumbers and getFrequencyHarmonic extracted from the pinned upstream module. The native popup retains its close and expand controls. Extension audio, Anki, hotkeys, browser navigation and the stroke order font are not bundled. The SQLite importer stores kanji statistics without their category metadata, so they appear together under miscellaneous statistics.

DictWebView serves scripts, templates, CSS and media locally. Reimport dictionaries installed before media support to populate the image directory.

## Verification

Run `python tools/test_renderer.py` with Chrome installed, or set CHROME to the Chromium executable. This exercises the actual JS module graph and stylesheet against two sample dictionaries in a local browser. It simulates the Android request interceptor.

For device testing, build with Gradle 8.9 and SDK 35. Import the same archive in Yomitan and Android, then check the same entry in both the main view and the Android selection popup. Inspect data-sc attributes, tables, ruby, details, image sizing, internal query navigation, theme changes and conflicting styles from a second dictionary.

Generate the two test archives with `python tools/test_renderer.py --export app/build/fixtures`. Import both and search for 猫. The two entries should show red and blue text with matching rectangles of different widths. Tap the 犬 link to open 犬 and verify "Link OK".

## Pitch accent

entries.js matches the headword and kana reading and supplies pitch records to DisplayGenerator for downstep notation, annotated morae and SVG graphs. An exact spelling can also show pitch metadata without a definition. The dictionary label is the archive's index title. The two NHK archives label themselves NHK and NHK 1998. Pitch tags use their raw labels.

The browser test checks both array and scalar nasal and devoicing positions, including a flat accent and a final downstep. For device checks use 揚げ足取り (4 and 3) and 独り決め (0 and 5).

## AnkiDroid

Settings → Anki Cards uses the app's Compose Material 3 theme. Save a deck, note type, field mapping and update rules as the active term or kanji format. The entry button applies that format directly. AnkiDroid matching checks the first field and the selected deck before adding or updating. The Sentence field defaults to the highlighted cloze template and Append. An unavailable duplicate check stops the write.

The renderer uses the pinned upstream AnkiNoteBuilder, AnkiTemplateRenderer, note data creator, default field template and inline style data. The bundled Handlebars interpreter comes from yomitan-handlebars commit 12aff5e3550954d7d3a98a5917ff7d579f3cce25 with Handlebars 4.7.8. The WebView uses its native DOM and fetches the bundled styles locally. AnkiCards implements the AnkiDroid FlashCards provider calls.

Sentence context comes from the lookup text or the sentence supplied in the dialog. Anki card CSS controls the appearance of the example-sentence and highlight classes. Audio, screenshots, clipboard capture, and copying dictionary images into Anki media are not wired up.
