// The app's id and name are written in a few places (docs/new-app.md, "Name it"): they must agree,
// or the service worker's caches, the theme's storage and the server's SSO client drift apart.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { APP, NAV } from './app.ts';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');

test('the service worker uses the app id and name', () => {
    const sw = read('../public/sw.js');
    assert.match(sw, new RegExp(`app: '${APP.id}'`));
    assert.match(sw, new RegExp(`name: '${APP.name}'`));
    assert.match(sw, /importScripts\('\/sw-kit\.js'\)/);
});

test('the server has the same id and name', () => {
    const server = read('../../server/src/app.ts');
    assert.match(server, new RegExp(`appId: '${APP.id}'`));
    assert.match(server, new RegExp(`appName: '${APP.name}'`));
});

test('the page title and manifest carry the name', () => {
    assert.match(read('../index.html'), new RegExp(`<title>${APP.name}</title>`));
    assert.equal(JSON.parse(read('../public/manifest.webmanifest')).short_name, APP.name);
});

test('at most four sections in the bottom bar', () => {
    assert.ok(NAV.filter((n) => n.mobile !== false).length <= 4);
});
