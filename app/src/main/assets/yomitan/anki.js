import {AnkiNoteBuilder} from './data/anki-note-builder.js';
import {AnkiTemplateRenderer} from './templates/anki-template-renderer.js';

let resources;
async function prepare() {
    const renderer = new AnkiTemplateRenderer(document, window);
    const [response] = await Promise.all([
        fetch('/yomitan/data/default-anki-field-templates.handlebars'), renderer.prepare(),
    ]);
    if (!response.ok) throw new Error('Anki field templates could not be loaded');
    return {builder: new AnkiNoteBuilder({}, renderer.templateRenderer), template: await response.text()};
}

export async function renderNote(dictionaryEntry, cardFormat, tags, query, selectedText, styles, sourceSentence = query, tokenOffset = null) {
    const {builder, template} = await (resources ??= prepare());
    const source = dictionaryEntry.headwords?.[0]?.sources?.[0];
    const originalText = source?.originalText || dictionaryEntry.character || query;
    const explicit = selectedText.trim();
    const contextText = sourceSentence || query;
    const text = explicit || (contextText.includes(originalText) ? contextText : originalText);
    const term = dictionaryEntry.headwords?.[0]?.term || originalText;
    const hasOffset = (!explicit || explicit === contextText) && Number.isInteger(tokenOffset) && tokenOffset >= 0;
    const candidates = [originalText, term];
    const target = (hasOffset
        ? candidates.find(candidate => text.startsWith(candidate, tokenOffset))
        : candidates.find(candidate => text.includes(candidate))) || '';
    const usesCloze = Object.values(cardFormat.fields).some(({value}) => /\{cloze-(?:prefix|body(?:-kana)?|suffix)\}/.test(value));
    if (explicit && !target && usesCloze) throw new Error('The source sentence must include the matched text or headword.');
    if (target && source && target !== originalText) {
        const [headword, ...otherHeadwords] = dictionaryEntry.headwords;
        dictionaryEntry = {...dictionaryEntry, headwords: [
            {...headword, sources: [{...source, originalText: target}, ...headword.sources.slice(1)]},
            ...otherHeadwords,
        ]};
    }
    const anchored = hasOffset && target;
    const index = anchored ? tokenOffset : target ? text.indexOf(target) : 0;
    const context = {query, fullQuery: text, sentence: {text, offset: [...text.slice(0, index)].length}};
    const {note, errors} = await builder.createNote({
        dictionaryEntry, cardFormat, tags, context, template,
        dictionaryStylesMap: new Map(dictionaryEntry.definitions.filter(definition => typeof definition === 'object').map(
            definition => [definition.dictionary, styles[definition.id] || ''])),
    });
    if (errors.length) throw errors[0];
    return note.fields;
}
