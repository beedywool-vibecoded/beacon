// The app's id and name are written in a few places: they must agree.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { APP, NAV } from './app.ts';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');

test('the page title and the Capacitor config carry the name', () => {
    assert.match(read('../index.html'), new RegExp(`<title>${APP.name}</title>`));
    const cap = read('../capacitor.config.ts');
    assert.match(cap, new RegExp(`appName: '${APP.name}'`));
    assert.match(cap, /appId: 'casa\.mignon\.beacon'/);
});

test('every section fits the bottom bar: no hub', () => {
    assert.ok(NAV.length <= 4);
});

test('no service worker in the Capacitor app', () => {
    assert.match(read('./main.ts'), /pwa: false/);
});
