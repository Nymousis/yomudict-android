"""Run with Python 3 and a local Chromium browser (CHROME can override its path)."""
import html
import json
import os
from pathlib import Path
import shutil
import subprocess
import tempfile
import sys
import zipfile
import struct
import zlib
import threading
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer

assets = Path(__file__).resolve().parents[1] / 'app/src/main/assets'
chrome = os.getenv('CHROME') or shutil.which('chromium') or shutil.which('google-chrome') or 'C:/Program Files/Google/Chrome/Application/chrome.exe'
items = ['one\ntwo', {'type': 'structured-content', 'content': [
    {'tag': 'span', 'title': 'tip', 'data': {'content': 'test', 'fooBar': 'ok'},
     'style': {'marginLeft': 2, 'position': 'fixed'}, 'content': '日本語'},
    {'tag': 'ruby', 'content': ['字', {'tag': 'rt', 'content': 'じ'}]},
    {'tag': 'details', 'open': True, 'content': {'tag': 'summary', 'content': '例'}},
    {'tag': 'table', 'content': {'tag': 'tr', 'content': {'tag': 'td', 'colSpan': 2, 'rowSpan': 3}}},
    {'tag': 'a', 'href': '?query=猫', 'content': '猫'},
    {'tag': 'a', 'href': 'javascript:alert(1)', 'content': 'unsafe'},
    {'tag': 'img', 'path': 'a & b.svg', 'width': 64, 'height': 32},
    {'tag': 'script', 'content': 'alert(1)'},
]}, {'type': 'image', 'path': 'a & b.svg', 'description': 'photo'}]
def export_fixture(directory, index, color):
    # A small PNG with a different aspect ratio in each dictionary.
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data))

    width, height = 60 * index, 30
    rgb = bytes([220, 32, 32] if index == 1 else [32, 32, 220])
    pixels = (bytes([0]) + rgb * width) * height
    png = (bytes.fromhex("89504e470d0a1a0a") +
           chunk(b"IHDR", struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)) +
           chunk(b"IDAT", zlib.compress(pixels)) + chunk(b"IEND", b""))
    content = json.loads(json.dumps(items[1]["content"]))
    del content[0]["style"]["position"]
    content[0]["content"] = "日本語 " + color
    content[4].update(href="?query=犬", content="犬")
    content = content[:5] + [{"tag": "img", "path": "img/a & b.png"}]
    bank = [["猫", "ねこ", "", "", 0, [{"type": "structured-content", "content": content}], 1, ""],
            ["犬", "いぬ", "", "", 0, ["Link OK"], 2, ""]]
    with zipfile.ZipFile(directory / f"Renderer-{color}.zip", "w") as archive:
        archive.writestr("index.json", json.dumps({"title": "Renderer " + color, "format": 3, "revision": "1"}))
        archive.writestr("term_bank_1.json", json.dumps(bank))
        archive.writestr("styles.css", f"[data-sc-content=test]{{color:{color}}}")
        archive.writestr("img/a & b.png", png)


if len(sys.argv) == 3 and sys.argv[1] == "--export":
    folder = Path(sys.argv[2])
    folder.mkdir(parents=True, exist_ok=True)
    for number, name in enumerate(["red", "blue"], 1):
        export_fixture(folder, number, name)
    raise SystemExit(0)

page = """<!doctype html><meta charset=utf-8>
<meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data:">
<link rel="stylesheet" href="/yomitan/display-pronunciation.css">
<link rel="stylesheet" href="/yomitan/pitch.css">
<script type=module src="/yomitan/pitch.js"></script>
<script type=module src="/yomitan/render.js"></script>
<script type=module src="/check.js"></script><div id="tip-toast"></div>"""
page += """<div hidden class="pitch-source" data-dictionary="NHK">
{"reading":"ひとりぎめ","pitches":[{"position":0,"devoice":[1],"nasal":[4]},
{"position":5,"devoice":1,"nasal":4}]}</div>"""
for index, color in enumerate(['red', 'blue'], 1):
    page += f"""<template id="css-{index}">[data-sc-content=test]{{color:{color}}}</template>
    <div class="definition-item" data-id="{index}" data-dictionary="Test">{html.escape(json.dumps(items))}</div>"""
checks = """
window.addEventListener('load', () => {
    const roots = [...document.querySelectorAll('.definition-item')].map(x => x.shadowRoot);
    const q = s => roots[0].querySelector(s);
    const span = q('[data-sc-foo-bar=ok]');
    span.click();
    const accents = [...document.querySelectorAll('.pitch-source:not([hidden]) .pronunciation')];
    const tests = {
        variants: accents.map(a => a.querySelector('.pronunciation-downstep-notation').textContent).join() === '[0],[5]',
        graphs: accents.every(a => a.querySelector('svg.pronunciation-graph').getBoundingClientRect().height > 0),
        markers: accents.every(a => {
            const morae = a.querySelectorAll('.pronunciation-mora');
            return morae.length === 5 && morae[0].querySelector('.pronunciation-devoice-indicator') &&
                   morae[3].querySelector('.pronunciation-nasal-indicator');
        }),
        language: span.lang === 'ja',
        tooltip: document.querySelector('#tip-toast').textContent === 'tip',
        css: getComputedStyle(span).color === 'rgb(255, 0, 0)' &&
             getComputedStyle(roots[1].querySelector('.gloss-sc-span')).color === 'rgb(0, 0, 255)',
        style: span.style.marginLeft === '2em' && !span.style.position,
        ruby: q('ruby rt').textContent === 'じ',
        details: q('details').open,
        table: q('.gloss-sc-table-container td').colSpan === 2 && q('td').rowSpan === 3 &&
               getComputedStyle(q('table')).borderCollapse === 'collapse',
        safe: !q('script') && !q('[data-external=true]').hasAttribute('href'),
        link: new URL(q('.gloss-link').href).searchParams.get('query') === '猫',
        media: q('img').height > 0 && q('img').naturalWidth === 1 && roots[1].querySelector('img').naturalWidth === 2 &&
               q('.gloss-image-description').textContent === 'photo' &&
               roots[1].querySelector('.gloss-item:last-child .gloss-image-sizer').style.paddingTop === '50%',
    };
    document.body.textContent = Object.keys(tests).filter(k => !tests[k]).join(',') || 'PASS';
});
"""

# Exercise the complete DisplayGenerator through the same data boundary as Kotlin.
def metadata(mode, value):
    return dict(mode=mode, dictTitle=mode, dictId=3, dataJson=json.dumps(value))


payload = dict(query='猫', sourceSentence='🐈 猫と猫を見た。', tokenOffset=5, tags={}, styles={'1': '[data-sc-content=test]{color:red}',
                                         '2': '[data-sc-content=test]{color:blue}'},
    groups=[[dict(reasons=['past'], row=dict(expression='猫', reading='ねこ', dictId=i,
        dictTitle='Test' + str(i), termTags='noun', defTags='test', rules='n',
        glossJson=json.dumps(items))) for i in (1, 2)]],
    meta={'猫': [metadata('pitch', dict(reading='ねこ', pitches=[dict(position=1), dict(position=0)])),
                 metadata('pitch', dict(reading='びょう', pitches=[dict(position=2)])),
                 metadata('freq', dict(reading='ねこ', frequency=dict(value=42, displayValue='42★')))]},
    kanji=[dict(character='猫', dictTitle='Kanji', meaningsJson='["cat"]', statsJson='{"strokes":11}',
                onyomi='ビョウ', kunyomi='ねこ', tags='')])
entry_page = """<!doctype html><meta charset=utf-8>
<link rel="stylesheet" href="/yomitan/display.css">
<link rel="stylesheet" href="/yomitan/display-pronunciation.css">
<link rel="stylesheet" href="/yomitan/structured-content.css">
<link rel="stylesheet" href="/yomitan/android.css">
<script type=module src="/yomitan/entries.js"></script>
<template id="payload">""" + html.escape(json.dumps(payload)) + """</template>
<main id="dictionary-entries"></main><script type=module>
const host = document.querySelector('main');
let started = false;
const check = async () => {
    if (!host.childElementCount || started) return;
    started = true;
    const q = sel => host.querySelector(sel);
    const colors = [...host.querySelectorAll('[data-sc-content=test]')].map(x=>getComputedStyle(x).color);
    const tests = {
        ruby: q('.headword ruby rt')?.textContent === 'ねこ',
        kanji: q('.kanji-glyph')?.textContent === '猫',
        inflection: q('.inflection')?.textContent.includes('past'),
        frequency: q('.frequency-group-list')?.textContent.includes('42★'),
        pitch: host.querySelectorAll('.pronunciation-graph').length === 2,
        media: q('.definition-item[data-dict-id="2"] img')?.src.includes('id=2'),
        styles: colors.join('|') === 'rgb(255, 0, 0)|rgb(0, 0, 255)',
    };
    const sentenceTemplate = '<div class="example-sentence">{cloze-prefix}<span class="highlight">{cloze-body}</span>{cloze-suffix}</div>';
    window.prepareAnkiFields('termFields', 0,
        {deck: 'Test', model: 'Test', fields: {Sentence: {value: sentenceTemplate}}},
        [], '');
    window.prepareAnkiFields('kanjiFields', 1,
        {deck: 'Test', model: 'Test', fields: {Character: {value: '{character}'}}},
        [], '');
    await new Promise(resolve => {
        const timer = setInterval(() => {
            if (window.termFields && window.kanjiFields) {
                clearInterval(timer);
                resolve();
            }
        }, 30);
    });
    const preview = document.createElement('div');
    preview.innerHTML = window.termFields.fields?.Sentence || '';
    tests.sentenceMarkup = preview.querySelector('.example-sentence > .highlight')?.textContent === '猫' &&
        preview.textContent === '🐈 猫と猫を見た。' &&
        preview.querySelector('.highlight')?.previousSibling?.textContent === '🐈 猫と';
    tests.kanjiNote = window.kanjiFields.fields?.Character === '猫';
    document.body.textContent = Object.keys(tests).filter(k=>!tests[k]).join(',') || 'PASS';
};
new MutationObserver(check).observe(host, {childList:true});
check();
</script>"""


class Handler(SimpleHTTPRequestHandler):
    def __init__(self, *args):
        super().__init__(*args, directory=str(assets))

    def do_GET(self):
        if self.path == '/entries':
            mime, body = 'text/html', entry_page
        elif self.path == '/':
            mime, body = 'text/html', page
        elif self.path == '/check.js':
            mime, body = 'text/javascript', checks
        elif self.path.startswith('/media?'):
            width = int(self.path[10])
            mime = 'image/svg+xml'
            body = f'<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="1"/>'
        else:
            return super().do_GET()
        self.send_response(200)
        self.send_header('Content-Type', mime + '; charset=utf-8')
        self.end_headers()
        self.wfile.write(body.encode())

with ThreadingHTTPServer(('127.0.0.1', 0), Handler) as server, tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as tmp:
    threading.Thread(target=server.serve_forever, daemon=True).start()
    for route in ('', 'entries'):
        result = subprocess.run([chrome, '--headless', '--disable-gpu', '--no-first-run',
                                 '--user-data-dir=' + tmp, '--virtual-time-budget=3000', '--dump-dom', f'http://127.0.0.1:{server.server_port}/{route}'],
                                capture_output=True, timeout=30)
        if b'<body>PASS</body>' not in result.stdout:
            raise SystemExit(result.stderr.decode(errors='replace')[-400:] + result.stdout.decode(errors='replace').split('<main')[-1][:500])
    server.shutdown()
    print('Structured content and DisplayGenerator tests passed')
