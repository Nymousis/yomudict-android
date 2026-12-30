import {PronunciationGenerator} from './display/pronunciation-generator.js';
import {getKanaMorae} from './language/ja/japanese.js';

const generator = new PronunciationGenerator(document);
const positions = value => Array.isArray(value) ? value : Number.isInteger(value) ? [value] : [];

for (const source of document.querySelectorAll('.pitch-source')) {
    try {
        const {reading, pitches} = JSON.parse(source.textContent);
        const morae = getKanaMorae(reading);
        if (!morae.length || !Array.isArray(pitches)) continue;
        const label = document.createElement('span');
        label.className = 'dict-badge';
        label.textContent = source.dataset.dictionary;
        source.replaceChildren(label);
        const list = document.createElement('div');
        source.append(list);
        for (const pitch of pitches) {
            const value = pitch?.position;
            if (!(Number.isInteger(value) && value >= 0) &&
                !(typeof value === 'string' && /^[HL]+$/.test(value))) continue;
            const nasal = positions(pitch.nasal);
            const devoice = positions(pitch.devoice);
            const row = document.createElement('div');
            row.className = 'pronunciation';
            row.lang = 'ja';
            row.dataset.pitchAccentDownstepPosition = value;
            row.append(generator.createPronunciationDownstepPosition(value),
                generator.createPronunciationText(morae, value, nasal, devoice),
                generator.createPronunciationGraph(morae, value));
            if (Array.isArray(pitch.tags) && pitch.tags.length) {
                const tags = document.createElement('small');
                tags.textContent = pitch.tags.join(' · ');
                row.append(tags);
            }
            list.append(row);
        }
        source.hidden = !list.childElementCount;
    } catch (error) {
        console.warn('Invalid pitch record', error);
    }
}
