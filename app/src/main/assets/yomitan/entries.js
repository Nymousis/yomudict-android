import {DisplayGenerator} from './display/display-generator.js';
import {AndroidMediaManager} from './templates/anki-template-renderer-content-manager.js';
import {AndroidGenerator} from './render.js';

const ankiEntries = [];
const data = JSON.parse(document.querySelector('#payload').content.textContent);
const container = document.querySelector('#dictionary-entries');
const words = s => (s || '').split(/\s+/).filter(Boolean);
const positions = n => Array.isArray(n) ? n : Number.isInteger(n) ? [n] : [];
const hira = s => s.replace(/[ァ-ヶ]/g, c => String.fromCharCode(c.charCodeAt(0) - 96));
const dict = row => ({dictionary: row.dictTitle, dictionaryAlias: row.dictTitle});
function tags(row, text) {
    return words(text).map(name => {
        const [category, notes, score] = data.tags[row.dictId]?.[name.split(':')[0]] || [];
        return {name, category: category || 'default', content: notes ? [notes] : [],
            score: Number(score) || 0, dictionaries: [row.dictTitle], redundant: false};
    });
}
function parse(value, fallback) {
    try { return JSON.parse(value); } catch { return fallback; }
}

class AndroidDisplay extends DisplayGenerator {
    constructor(manager) {
        super(manager, null);
        this._structuredContentGenerator = new AndroidGenerator(manager, document, window);
    }
    _createTermDefinition(definition, ...rest) {
        this.contentManager.id = definition.id;
        const node = super._createTermDefinition(definition, ...rest);
        node.dataset.dictId = definition.id;
        return node;
    }
}
const display = new AndroidDisplay(new AndroidMediaManager(null));

function termEntry(term, reading, matches) {
    const headword = {term, reading, tags: [], wordClasses: [],
        sources: [{matchType: 'exact', matchSource: 'term', isPrimary: true,
            originalText: matches[0]?.matchedSource || term, transformedText: matches[0]?.matchedSource || term,
            deinflectedText: term}]};
    const definitions = matches.map(({row}) => {
        headword.tags.push(...tags(row, row.termTags));
        headword.wordClasses.push(...words(row.rules));
        const raw = parse(row.glossJson, [row.glossJson]);
        const entries = (Array.isArray(raw) ? raw : [raw]).filter(x => x != null)
            .map(x => x.type === 'text' ? x.text : x);
        return {...dict(row), id: row.dictId, sequences: [row.seq], tags: tags(row, row.defTags), entries, headwordIndices: [0]};
    });
    const pronunciations = [], frequencies = [];
    for (const row of data.meta[term] || []) {
        const meta = parse(row.dataJson, null);
        if (meta == null || (meta.reading && hira(meta.reading) !== hira(reading))) continue;
        const base = {...dict(row), headwordIndex: 0};
        if (row.mode === 'pitch' && Array.isArray(meta.pitches)) {
            const pitches = meta.pitches.filter(p => Number.isInteger(p?.position) ||
                (typeof p?.position === 'string' && /^[HL]+$/.test(p.position)));
            pronunciations.push({...base, pronunciations: pitches.map(p => ({
                type: 'pitch-accent', positions: p.position, nasalPositions: positions(p.nasal),
                devoicePositions: positions(p.devoice), tags: tags(row, p.tags?.join(' '))
            }))});
        } else if (row.mode === 'freq') {
            const f = meta.frequency ?? meta;
            const value = f.value ?? f;
            frequencies.push({...base, hasReading: !!meta.reading, frequency: parseFloat(value) || 0,
                displayValue: f.displayValue != null ? String(f.displayValue) : typeof value === 'string' ? value : null});
        }
    }
    const reasons = matches[0]?.reasons || [];
    const inflectionRuleChainCandidates = reasons.length ? [{source: 'algorithm',
        inflectionRules: reasons.map(name => ({name, description: name}))}] : [];
    const entry = {type: 'term', headwords: [headword], definitions,
        pronunciations, frequencies, inflectionRuleChainCandidates, isPrimary: true};
    return withAnkiButton(display.createTermEntry(entry, []), entry);
}

function withAnkiButton(node, entry) {
    const index = ankiEntries.push(entry) - 1;
    const link = document.createElement('a');
    link.className = 'anki-add';
    link.dataset.ankiIndex = index;
    link.href = 'yomidict://anki/' + index + '?type=' + entry.type;
    link.textContent = '+';
    link.title = 'Add to Anki';
    link.setAttribute('aria-label', 'Add to Anki');
    (node.querySelector('.entry-header') || node).prepend(link);
    return node;
}

function kanjiEntry(row) {
    const misc = Object.entries(parse(row.statsJson, {})).map(([name, value]) =>
        ({name, value: String(value), content: ''}));
    const entry = {type: 'kanji', ...dict(row), character: row.character, frequencies: [],
        onyomi: words(row.onyomi), kunyomi: words(row.kunyomi), tags: tags(row, row.tags),
        definitions: parse(row.meaningsJson, []), stats: {misc, class: [], code: [], index: []}};
    return withAnkiButton(display.createKanjiEntry(entry, []), entry);
}

async function render() {
    await display.prepare();
    for (const [id, css] of Object.entries(data.styles)) {
        const style = document.createElement('style');
        style.textContent = '@scope (.definition-item[data-dict-id="' + id + '"]) { ' + css + ' }';
        document.head.append(style);
    }
    if (!data.groups.some(group => group[0].row.expression === data.query)) {
        const readings = new Set();
        for (const row of data.meta[data.query] || []) {
            const reading = parse(row.dataJson, null)?.reading;
            if (row.mode === 'pitch' && reading) readings.add(reading);
        }
        for (const reading of readings) container.append(termEntry(data.query, reading, []));
    }
    for (const group of data.groups) {
        const {expression, reading} = group[0].row;
        container.append(termEntry(expression, reading || expression, group));
    }
    for (const row of data.kanji) container.append(kanjiEntry(row));
    if (!container.childElementCount) container.textContent = 'No results for “' + data.query + '”.';
}

let timer;
container.addEventListener('click', event => {
    const target = event.target;
    const kanji = target.closest('.headword-kanji-link');
    if (kanji) {
        event.preventDefault();
        location.href = 'yomidict://kanji/' + encodeURIComponent(kanji.textContent);
        return;
    }
    const image = target.closest('.gloss-image-link');
    if (image) {
        event.preventDefault();
        image.dataset.collapsed = 'false';
        return;
    }
    const item = target.closest('[data-details],[title]');
    if (!item) return;
    const toast = document.querySelector('#tip-toast');
    toast.textContent = item.dataset.details || item.title;
    toast.hidden = false;
    clearTimeout(timer);
    timer = setTimeout(() => toast.hidden = true, 2500);
});
render().then(() => {
    window.ankiEntryButtons = () => ankiEntries.map(({type}, index) => ({index, type}));
}).catch(error => {
    console.error(error);
    container.append('Could not display entry: ' + error.message);
});

// Native code starts rendering after the user confirms the field mappings.
window.prepareAnkiFields = (request, index, format, tags, sentence) => {
    const entry = ankiEntries[index];
    import('./anki.js')
        .then(module => module.renderNote(entry, format, tags, data.query, sentence, data.styles, data.sourceSentence, data.tokenOffset))
        .then(fields => window[request] = {fields})
        .catch(error => window[request] = {error: String(error.message || error)});
};

window.setAnkiEntryState = (index, exists) => {
    const button = container.querySelector('.anki-add[data-anki-index="' + index + '"]');
    if (!button) return;
    button.textContent = exists ? '✓' : '+';
    button.dataset.ankiState = exists ? 'added' : 'new';
    button.title = exists ? 'In selected Anki deck. Update note.' : 'Add to Anki';
    button.setAttribute('aria-label', button.title);
};
