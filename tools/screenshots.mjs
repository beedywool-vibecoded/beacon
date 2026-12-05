// Screenshots of every page and dialog, from the built web app in Chromium with the fake NFC bridge
// (web/src/lib/nfcFake.ts) standing in for the phone. One browser, one page at a time.
//   cd web && npm run build && npx vite preview --port 4173 &
//   PW_MODULES=<a node_modules with playwright-core> node tools/screenshots.mjs http://localhost:4173 screenshots/0.1.0/all
import { mkdirSync } from 'node:fs';
import { join } from 'node:path';
import { chromiumPath, loadChromium } from '../node_modules/@beedywool/kit/tools/browser.mjs';

const BASE = process.argv[2] ?? 'http://localhost:4173';
const OUT = process.argv[3] ?? 'screenshots/all';
mkdirSync(OUT, { recursive: true });

const NTAG215 = {
    uid: '04:A2:3B:91:C2:5E:80',
    techs: ['NfcA', 'MifareUltralight', 'Ndef'],
    type: 'NTAG215',
    size: 496,
    used: 61,
    ndef: true,
    writable: true,
    canLock: true,
    formatable: false,
    password: 'yes',
    protected: false,
    records: [
        { kind: 'url', fields: { url: 'https://beedywool.com' } },
        { kind: 'wifi', fields: { ssid: 'Maison', password: 'secret123', auth: 'WPA' } },
    ],
    raw: 'd1011755046265656479776f6f6c2e636f6d',
};
const CLASSIC = {
    ...NTAG215,
    uid: '7A:1C:44:09',
    techs: ['NfcA', 'MifareClassic', 'NdefFormatable'],
    type: 'MIFARE Classic 1K',
    size: null,
    used: null,
    ndef: false,
    canLock: false,
    formatable: true,
    password: 'no',
    records: [],
    raw: '',
};
const now = Date.now();
const TAGS = [
    {
        uid: '04:A2:3B:91:C2:5E:80',
        name: 'Front door',
        place: 'Hallway',
        icon: 'door',
        type: 'NTAG215',
        lastScanned: now - 5 * 60e3,
    },
    {
        uid: '04:11:22:33:44:55:66',
        name: 'Bedside',
        place: 'Bedroom',
        icon: 'bed',
        type: 'NTAG213',
        lastScanned: now - 3 * 3600e3,
        automation: 'a1b2c3',
    },
    {
        uid: '04:77:88:99:AA:BB:CC',
        name: 'Car',
        place: '',
        icon: 'car',
        type: 'NTAG216',
        lastScanned: now - 2 * 86400e3,
    },
];
const AUTOMATIONS = [
    {
        id: 'a1b2c3',
        key: '00112233445566778899aabb',
        name: 'Bedtime',
        actions: [
            { type: 'dnd', mode: 'on' },
            { type: 'volume', stream: 'media', level: 20 },
            { type: 'flashlight', mode: 'off' },
        ],
    },
    {
        id: 'd4e5f6',
        key: '112233445566778899aabbcc',
        name: 'In the car',
        actions: [{ type: 'open_app', package: 'com.spotify.music', label: 'Spotify' }, { type: 'bluetooth' }],
    },
];

const { chromium } = await loadChromium();
const browser = await chromium.launch({ executablePath: chromiumPath() });
let n = 0;

async function open({
    width = 360,
    height = 780,
    tags = [],
    automations = [],
    tag = NTAG215,
    dark = false,
    fake = {},
}) {
    const ctx = await browser.newContext({
        viewport: { width, height },
        deviceScaleFactor: 2,
        hasTouch: width < 760,
        isMobile: width < 760,
        colorScheme: dark ? 'dark' : 'light',
    });
    await ctx.addInitScript(
        ([tags, automations, tag, fake, dark]) => {
            if (!sessionStorage.getItem('seeded')) {
                sessionStorage.setItem('seeded', '1');
                localStorage.setItem('CapacitorStorage.beacon.tags', JSON.stringify(tags));
                localStorage.setItem('CapacitorStorage.beacon.automations', JSON.stringify(automations));
                localStorage.setItem('beacon.mode', dark ? 'dark' : 'light');
            }
            window.beaconFake = {
                state: { supported: true, enabled: true },
                tag,
                auto: null,
                fail: null,
                permissions: { dnd: false },
                tap() {},
                ...fake,
            };
        },
        [tags, automations, tag, fake, dark]
    );
    const page = await ctx.newPage();
    return page;
}
const settle = (p, ms = 700) => p.waitForTimeout(ms);
async function shot(p, name, full = true) {
    n++;
    const file = join(OUT, `${String(n).padStart(2, '0')}-${name}.png`);
    await p.screenshot({ path: file, fullPage: full });
    console.log(file);
}
/** Logs the corners and gaps of every visible linked list's rows (20 20 6 6, 6, 6 6 20 20; 2 px apart). */
async function corners(p, label) {
    const lists = await p.evaluate(() =>
        [...document.querySelectorAll('.linked')]
            .filter((l) => l.getClientRects().length)
            .map((l) => {
                const rows = [...l.children];
                return rows.map((r, i) => {
                    const cs = getComputedStyle(r);
                    const gap = i
                        ? Math.round(r.getBoundingClientRect().top - rows[i - 1].getBoundingClientRect().bottom)
                        : 0;
                    const radii = [
                        cs.borderTopLeftRadius,
                        cs.borderTopRightRadius,
                        cs.borderBottomRightRadius,
                        cs.borderBottomLeftRadius,
                    ];
                    return `${radii.map((x) => parseFloat(x)).join(' ')}${i ? ` gap ${gap}` : ''}`;
                });
            })
    );
    for (const l of lists) console.log(`${label}: ${l.join(' | ')}`);
}

async function go(p, path) {
    await p.goto(BASE + path);
    await p.waitForSelector('.page');
    await settle(p);
}
const tap = (p) => p.evaluate(() => window.beaconFake.tap());

// Tags
let p = await open({});
await go(p, '/');
await shot(p, 'tags-empty-360');
await p.getByRole('button', { name: 'Scan', exact: true }).click();
await settle(p);
await shot(p, 'scan-waiting-360', false);
await tap(p);
await p.waitForURL(/\/tag\//);
await settle(p, 900);
await shot(p, 'tag-read-new-360');
await p.getByRole('button', { name: 'Save' }).first().click();
await settle(p);
await p.getByLabel('Name').fill('Front door');
await p.getByLabel('Place').fill('Hallway');
await p.getByRole('radio', { name: 'door' }).click();
await settle(p, 300);
await shot(p, 'tag-save-dialog-360', false);
await p.locator('dialog[open]').getByRole('button', { name: 'Save' }).click();
await settle(p);
await shot(p, 'tag-saved-360');
await corners(p, 'tag tools');
await p.getByRole('button', { name: 'Erase' }).click();
await settle(p);
await shot(p, 'erase-confirm-360', false);
await p.getByRole('button', { name: 'Cancel' }).click();
await settle(p);
await p.getByRole('button', { name: /Make read-only/ }).click();
await settle(p);
await shot(p, 'read-only-confirm-360', false);
await p.locator('dialog[open]').getByRole('button', { name: 'Cancel' }).click();
await settle(p);
await p.getByRole('button', { name: /^Password/ }).click();
await settle(p);
await shot(p, 'password-dialog-360', false);
await p.locator('dialog[open]').getByLabel('Password', { exact: true }).fill('garage');
await p.locator('dialog[open]').getByLabel('Again').fill('garage');
await p.locator('dialog[open]').getByRole('button', { name: 'Set' }).click();
await settle(p);
await shot(p, 'password-hold-this-tag-360', false);
await tap(p);
await settle(p, 900);
await shot(p, 'password-set-360');
await p.context().close();

// A tag without NDEF and without a password feature
p = await open({ tag: CLASSIC });
await go(p, '/');
await p.getByRole('button', { name: 'Scan', exact: true }).click();
await settle(p, 300);
await tap(p);
await p.waitForURL(/\/tag\//);
await settle(p, 900);
await shot(p, 'tag-classic-no-password-360');
await p.context().close();

// Library, filled, light and dark, and the rail
p = await open({ tags: TAGS, automations: AUTOMATIONS });
await go(p, '/');
await shot(p, 'tags-list-360');
await corners(p, 'tags list');
await p.context().close();
p = await open({ tags: TAGS, automations: AUTOMATIONS, dark: true });
await go(p, '/');
await shot(p, 'tags-list-dark-360');
await p.context().close();
p = await open({ tags: TAGS, automations: AUTOMATIONS, width: 1200, height: 800 });
await go(p, '/');
await shot(p, 'tags-list-1200');
await p.getByRole('button', { name: 'Scan', exact: true }).click();
await settle(p, 300);
await tap(p);
await p.waitForURL(/\/tag\//);
await settle(p, 900);
await shot(p, 'tag-1200');
await p.context().close();

// NFC off
p = await open({ tags: TAGS, fake: { state: { supported: true, enabled: false } } });
await go(p, '/');
await shot(p, 'nfc-off-360');
await p.context().close();

// Write
p = await open({ tags: TAGS });
await go(p, '/write');
await shot(p, 'write-kinds-360');
await p.getByRole('button', { name: /Wi-Fi/ }).click();
await settle(p);
await p.locator('.rec').getByLabel('Network name').fill('Maison');
await p.locator('.rec').getByLabel('Password').fill('secret123');
await p.getByRole('button', { name: 'Add another' }).click();
await settle(p);
await shot(p, 'write-add-dialog-360', false);
await p.locator('dialog[open]').getByRole('button', { name: /Link/ }).click();
await settle(p);
await p.locator('.rec').getByLabel('Link').fill('beedywool.com');
await settle(p, 300);
await shot(p, 'write-two-records-360');
await corners(p, 'write');
await p.getByRole('button', { name: 'Write to a tag' }).click();
await settle(p, 300);
await shot(p, 'write-waiting-360', false);
await tap(p);
await settle(p, 600);
await shot(p, 'write-written-snackbar-360', false);
await p.context().close();

p = await open({});
await go(p, '/write');
await p.getByRole('button', { name: /Text/ }).click();
await settle(p);
await p.getByRole('button', { name: 'Write to a tag' }).click();
await settle(p);
await shot(p, 'write-problem-360', false);
await p.context().close();

// Automations
p = await open({ tags: TAGS });
await go(p, '/automations');
await shot(p, 'automations-empty-360');
await p.getByRole('button', { name: 'New automation' }).click();
await settle(p);
await p.getByLabel('Name').fill('Bedtime');
await p.getByRole('button', { name: 'Add an action' }).click();
await settle(p);
await shot(p, 'automation-add-action-360', false);
await corners(p, 'add an action');
await p
    .locator('dialog[open] dialog[open], dialog[open]')
    .last()
    .getByRole('button', { name: /Do Not Disturb/ })
    .click();
await settle(p);
await p.getByRole('button', { name: 'Add an action' }).click();
await settle(p);
await p
    .locator('dialog[open]')
    .last()
    .getByRole('button', { name: /Volume/ })
    .click();
await settle(p);
await p.getByRole('button', { name: 'Add an action' }).click();
await settle(p);
await p.locator('dialog[open]').last().getByRole('button', { name: /Wi-Fi/ }).click();
await settle(p);
await p.getByRole('button', { name: 'Add an action' }).click();
await settle(p);
await p
    .locator('dialog[open]')
    .last()
    .getByRole('button', { name: /Shield/ })
    .click();
await settle(p);
await shot(p, 'automation-dialog-360', false);
await corners(p, 'automation dialog');
await p.getByRole('button', { name: 'Save' }).click();
await settle(p, 900);
await shot(p, 'automations-saved-360');
await p.context().close();

p = await open({ tags: TAGS, automations: AUTOMATIONS, width: 1200, height: 800 });
await go(p, '/automations');
await shot(p, 'automations-1200');
await p.context().close();

// Settings
p = await open({ tags: TAGS, automations: AUTOMATIONS });
await go(p, '/settings');
await settle(p, 2500);
await shot(p, 'settings-360');
await p.context().close();
p = await open({ tags: TAGS, automations: AUTOMATIONS, width: 1200, height: 900 });
await go(p, '/settings');
await settle(p, 2500);
await shot(p, 'settings-1200');
await p.context().close();

await browser.close();
