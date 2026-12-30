import {StructuredContentGenerator} from './display/structured-content-generator.js';
import {AndroidMediaManager} from './templates/anki-template-renderer-content-manager.js';

// ZIP glossaries often omit intrinsic dimensions. The extension importer
// supplies them before rendering. WebView can read them once the file loads.
export class AndroidGenerator extends StructuredContentGenerator {
    createDefinitionImage(data, dictionary) {
        const link = super.createDefinitionImage(data, dictionary);
        const container = link.querySelector('.gloss-image-container');
        const sizer = link.querySelector('.gloss-image-sizer');
        if ((data.width && data.height) || (data.preferredWidth && data.preferredHeight)) return link;
        const img = link.querySelector('img');
        img.addEventListener('load', () => {
            if (!img.naturalWidth || !img.naturalHeight) return;
            const ratio = img.naturalHeight / img.naturalWidth;
            const width = data.preferredWidth || (data.preferredHeight ? data.preferredHeight / ratio : img.naturalWidth);
            sizer.style.paddingTop = (100 * ratio) + '%';
            container.style.width = width + 'em';
        }, {once: true});
        return link;
    }
}

let tipTimer;
function handleClick(event) {
    const image = event.target.closest('.gloss-image-link');
    if (image) {
        event.preventDefault();
        image.dataset.collapsed = 'false';
        return;
    }
    const target = event.target.closest('[title]');
    if (!target) return;
    const toast = document.getElementById('tip-toast');
    toast.textContent = target.title;
    toast.classList.add('show');
    clearTimeout(tipTimer);
    tipTimer = setTimeout(() => toast.classList.remove('show'), 2200);
}

function renderItem(node, item, generator, dictionary) {
    if (typeof item === 'string' || item.type === 'text') {
        node.style.whiteSpace = 'pre-wrap';
        node.textContent = typeof item === 'string' ? item : item.text;
    } else if (item.type === 'image') {
        node.append(generator.createDefinitionImage(item, dictionary));
        if (typeof item.description === 'string') {
            const description = document.createElement('span');
            description.className = 'gloss-image-description';
            description.textContent = item.description;
            node.append(description);
        }
    } else {
        generator.appendStructuredContent(node, item.content, dictionary);
    }
}

function renderDefinition(host) {
    const {id, dictionary} = host.dataset;
    const data = JSON.parse(host.textContent);
    const items = Array.isArray(data) ? data : [data];
    const generator = new AndroidGenerator(
        new AndroidMediaManager(id), document, window);
    // Keep dictionary selectors local, even for two dictionaries with identical titles.
    const root = host.attachShadow({mode: 'open'});
    const base = document.createElement('link');
    base.rel = 'stylesheet';
    base.href = '/yomitan/structured-content.css';
    const style = document.createElement('style');
    const css = document.getElementById('css-' + id);
    // A wrap-content WebView reports 0vh while measuring. Limit images
    // to the screen height instead of the upstream 100vh in that case.
    const android = document.createElement('style');
    android.textContent = '.gloss-image-container { max-height: max(100vh, ' + screen.height + 'px); }';
    style.textContent = css ? css.content.textContent : '';
    const wrapper = document.createElement('div');
    wrapper.className = 'definition-item';
    wrapper.dataset.dictionary = dictionary;
    wrapper.dataset.theme = document.documentElement.dataset.theme;
    const list = document.createElement(items.length > 1 ? 'ol' : 'div');
    list.className = 'gloss-list';
    list.style.margin = '0';
    if (items.length > 1) list.style.paddingLeft = '1.5em';
    wrapper.append(list);
    root.append(base, android, style, wrapper);
    root.addEventListener('click', handleClick);
    root.addEventListener('error', (event) => {
        if (event.target.tagName === 'IMG') {
            event.target.closest('.gloss-image-link').dataset.imageLoadState = 'load-error';
        }
    }, true);
    for (const item of items) {
        const entry = document.createElement(items.length > 1 ? 'li' : 'div');
        entry.className = 'gloss-item';
        const content = document.createElement('span');
        content.className = 'gloss-content';
        entry.append(content);
        list.append(entry);
        try {
            renderItem(content, item, generator, dictionary);
        } catch (error) {
            console.warn('Invalid glossary item', error);
            content.textContent = JSON.stringify(item);
        }
    }
    host.textContent = '';
}

for (const host of document.querySelectorAll('.definition-item')) {
    try {
        renderDefinition(host);
    } catch (error) {
        console.warn('Invalid definition', error);
    } finally {
        host.dataset.ready = '';
    }
}
