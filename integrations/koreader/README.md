# Ydict for KOReader on Android

Copy the ydict.koplugin folder into the active KOReader data directory under plugins, and restart KOReader. Open a reflowable book, long-press a word to bring up the selection actions, then tap Ydict. The existing Dictionary action remains available.

The plugin sends the selection, source sentence, and a zero-based Unicode code-point offset to yomudict via an Android VIEW intent. Passage extraction uses KOReader text pointers. Japanese sentence punctuation is handled separately when the reader's sentence API cannot extend the selection. If a source range is unavailable, such as in the PDF paging backend, Ydict sends the selected text.

In yomudict, configure a term card format in Settings → Anki Cards. Map the sentence field to the highlighted sentence template and choose Append. A checkmark means the active format's first field matches an Anki note with a card in its configured deck. Tap it to apply the saved update rules directly.
