// Only bundled templates are available in the Android host.
export async function fetchText(url) {
    if (url !== '/templates-display.html') throw new Error('Unknown template');
    const response = await fetch('/yomitan/templates-display.html');
    if (!response.ok) throw new Error('Cannot load display templates');
    return response.text();
}
