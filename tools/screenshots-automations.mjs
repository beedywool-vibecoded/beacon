// Screenshots of the 0.2 pages and dialogs (automations, the step editor, chores, Settings' new
// cards) with the fake bridge, and their spacing MEASURED from computed styles (not by eye): every
// state logs the main column's padding, the page's gap, each card's padding and head, each open
// dialog's padding and gaps, linked lists' corners and gaps, and any element that uses a margin.
//   cd web && npm run build && npx vite preview --port 4173 &
//   node tools/screenshots-automations.mjs http://localhost:4173 screenshots/0.2.0/web
// Writes the PNGs and spacing.json (the audit's numbers, docs/audit-0.2.0.md) into the folder.
import { mkdirSync, writeFileSync } from 'node:fs';
import { join } from 'node:path';
import { chromiumPath, loadChromium } from '../node_modules/@beedywool/kit/tools/browser.mjs';

const BASE = process.argv[2] ?? 'http://localhost:4173';
const OUT = process.argv[3] ?? 'screenshots/0.2.0/web';
mkdirSync(OUT, { recursive: true });

const now = Date.now();
const H = 3600e3;
const D = 24 * H;
const step = (id, type, f = {}) => ({ id, type, ...f });
const AUTOMATIONS = [
    {
        id: 'a1',
        key: 'k1aaaaaaaaaaaaaaaaaaaaaa',
        name: 'Bedtime',
        icon: 'bedtime',
        confirm: 'none',
        onError: 'continue',
        v: 2,
        turns: [
            [
                step('s1', 'dnd', { mode: 'on' }),
                step('s2', 'lights', { mode: 'white', white: 10, level: 20 }),
                step('s3', 'volume', { stream: 'media', level: 20 }),
                step('s4', 'wait', { seconds: 5 }),
                step('s5', 'if', {
                    conds: [{ type: 'time', from: '22:00', to: '07:00' }],
                    then: [step('s6', 'alarm', { hour: 7, minute: 30, text: 'Up' })],
                    else: [],
                }),
                step('s7', 'popup', { title: 'Good night', text: 'Alarm at 07:30.', seconds: 4 }),
            ],
        ],
    },
    {
        id: 'a2',
        key: 'k2aaaaaaaaaaaaaaaaaaaaaa',
        name: 'Desk focus',
        icon: 'focus',
        confirm: 'popup',
        onError: 'stop',
        v: 2,
        turns: [
            [step('t1', 'dnd', { mode: 'on' }), step('t2', 'shield', { mode: 'on' })],
            [step('t3', 'dnd', { mode: 'off' }), step('t4', 'shield', { mode: 'off' })],
        ],
    },
    {
        id: 'a3',
        key: 'k3aaaaaaaaaaaaaaaaaaaaaa',
        name: 'Shopping list',
        icon: 'shopping',
        confirm: 'none',
        onError: 'continue',
        v: 2,
        turns: [
            [
                // A print step saved by 0.2.0 (printing is gone since 0.2.1): shown as not available
                step('u1', 'print_page', { mode: 'checklist', title: 'Shopping', items: ['Milk', 'Eggs'], date: true }),
                step('u2', 'http', { method: 'POST', url: 'https://example.com/hook', headers: [], body: '{"done": true}', auth: 'none', timeout: 10 }), // prettier-ignore
            ],
        ],
    },
];
const RUNS = [
    {
        at: now - 20 * 60e3,
        id: 'a1',
        name: 'Bedtime',
        source: 'tag',
        turn: 1,
        ok: false,
        steps: [
            { id: 's1', type: 'dnd', result: 'ok', note: 'On' },
            { id: 's2', type: 'lights', result: 'failed', note: 'The strip is out of reach' },
            { id: 's3', type: 'volume', result: 'ok', note: '20 %' },
            { id: 's4', type: 'wait', result: 'ok' },
            { id: 's5', type: 'if', result: 'ok', note: 'Yes' },
            { id: 's6', type: 'alarm', result: 'ok' },
            { id: 's7', type: 'popup', result: 'ok' },
        ],
    },
    {
        at: now - 3 * H,
        id: 'a2',
        name: 'Desk focus',
        source: 'confirm',
        turn: 2,
        ok: true,
        steps: [
            { id: 't3', type: 'dnd', result: 'ok', note: 'Off' },
            { id: 't4', type: 'shield', result: 'ok' },
        ],
    },
];
const CHORES = [
    { id: 'c1', key: 'ck1', name: 'Water the plants', icon: 'plant', schedule: { kind: 'every', every: 3, unit: 'days' }, created: now - 30 * D }, // prettier-ignore
    { id: 'c2', key: 'ck2', name: 'Take the bins out', icon: 'trash', schedule: { kind: 'weekly', days: [2, 5], time: '20:00' }, created: now - 30 * D }, // prettier-ignore
    { id: 'c3', key: 'ck3', name: 'Feed the cat', icon: 'feed', schedule: { kind: 'every', every: 12, unit: 'hours' }, created: now - 30 * D }, // prettier-ignore
];
const DONE = {
    c1: [now - 7 * D, now - 4 * D, now - 1 * D],
    c3: [now - 2 * D, now - 25 * H, now - 14 * H],
};
// Tags in the library: two run Bedtime, one a chore (the Automations cards name them)
const TAGS = [
    { uid: '04:11:22:33:44:55:66', name: 'Bedside', place: 'Bedroom', icon: 'bed', type: 'NTAG215', lastScanned: now - 2 * H, automation: 'a1' }, // prettier-ignore
    { uid: '04:11:22:33:44:55:77', name: 'Hall', place: '', icon: 'door', type: 'NTAG213', lastScanned: now - 3 * D, automation: 'a1' }, // prettier-ignore
    { uid: '04:11:22:33:44:55:88', name: 'Plants', place: 'Kitchen', icon: 'plant', type: 'NTAG213', lastScanned: now - D, chore: 'c1' }, // prettier-ignore
];
const BLANK_TAG = {
    uid: '04:A2:3B:91:C2:5E:80',
    techs: ['NfcA', 'MifareUltralight', 'Ndef'],
    type: 'NTAG215',
    size: 496,
    used: 27,
    ndef: true,
    writable: true,
    canLock: true,
    formatable: false,
    password: 'yes',
    protected: false,
    records: [{ kind: 'url', fields: { url: 'https://beedywool.com' } }],
    raw: 'd1011755046265656479776f6f6c2e636f6d',
};
const SEED = {
    'beacon.tags': TAGS,
    'beacon.automations': AUTOMATIONS,
    'beacon.runs': RUNS,
    'beacon.vars': { waterings: '12', mode: 'yes' },
    'beacon.turns': { a2: 3 },
    'beacon.chores': CHORES,
    'beacon.choreDone': DONE,
    'beacon.light': { address: 'BE:16:F8:21:0A:33', name: 'ELK-BLEDOM' },
};

const { chromium } = await loadChromium();
const browser = await chromium.launch({ executablePath: chromiumPath() });
const spacing = {};
let n = 0;

async function open({ width = 360, height = 780, dark = false, seed = SEED, perms = {} } = {}) {
    const ctx = await browser.newContext({
        viewport: { width, height },
        deviceScaleFactor: 2,
        hasTouch: width < 760,
        isMobile: width < 760,
        colorScheme: dark ? 'dark' : 'light',
    });
    await ctx.addInitScript(
        ([seed, dark, perms]) => {
            if (!sessionStorage.getItem('seeded')) {
                sessionStorage.setItem('seeded', '1');
                for (const [k, v] of Object.entries(seed))
                    localStorage.setItem(`CapacitorStorage.${k}`, JSON.stringify(v));
                localStorage.setItem('beacon.mode', dark ? 'dark' : 'light');
            }
            window.beaconFake = {
                state: { supported: true, enabled: true },
                tag: null,
                auto: null,
                fail: null,
                permissions: {
                    dnd: true,
                    writeSettings: false,
                    notifications: true,
                    location: false,
                    bluetooth: true,
                    localNetwork: false,
                    callPhone: false,
                    sendSms: false,
                    exactAlarm: false,
                    installApps: false,
                    ...perms,
                },
                tap() {},
            };
        },
        [seed, dark, perms]
    );
    return ctx.newPage();
}
const settle = (p, ms = 700) => p.waitForTimeout(ms);
async function go(p, path) {
    await p.goto(BASE + path);
    await p.waitForSelector('.page');
    await settle(p);
}

/** The spacing of what is on screen, from computed styles. */
async function measure(p, label) {
    const m = await p.evaluate(() => {
        const px = (v) =>
            v
                .split(' ')
                .map((x) => Math.round(parseFloat(x) * 10) / 10)
                .join(' ');
        const vis = (e) => e.getClientRects().length > 0 && getComputedStyle(e).visibility !== 'hidden';
        const name = (e) =>
            e.tagName.toLowerCase() + (e.classList.length ? '.' + [...e.classList].filter((c) => !c.startsWith('data-v')).join('.') : ''); // prettier-ignore
        const out = {};
        const dlg = [...document.querySelectorAll('dialog[open]')].filter(vis).pop();
        const scope = dlg ?? document.querySelector('main') ?? document.body;
        if (!dlg) {
            const main = document.querySelector('.main-col');
            const page = document.querySelector('.page');
            if (main) out.mainPadding = px(getComputedStyle(main).padding);
            if (page) out.pageGap = px(getComputedStyle(page).rowGap);
            const grid = document.querySelector('.card-grid');
            if (grid && vis(grid)) out.cardGridGap = px(getComputedStyle(grid).gap);
        } else {
            const cs = getComputedStyle(dlg);
            // M3Dialog: .body; the full-screen dialog: .content and its form
            // (a full-screen dialog's own .content, not a closed small dialog nested in it)
            const fs = dlg.matches('.fs') ? dlg.querySelector(':scope > .content') : null;
            const body = fs ? (fs.firstElementChild ?? fs) : (dlg.querySelector(':scope > .body') ?? dlg);
            const bcs = getComputedStyle(body);
            out.dialog = {
                width: Math.round(dlg.getBoundingClientRect().width),
                radius: cs.borderTopLeftRadius,
                padding: px(cs.padding),
                bodyPadding: px(bcs.padding),
                bodyGap: px(bcs.rowGap),
                ...(fs ? { contentPadding: px(getComputedStyle(fs).padding) } : {}),
            };
            const head = fs ? dlg.querySelector(':scope > header.bar') : body.querySelector(':scope > header');
            if (head) out.dialog.headGap = px(getComputedStyle(head).columnGap);
            const foot = fs ? dlg.querySelector(':scope > footer.foot') : body.querySelector(':scope > footer');
            if (foot) out.dialog.footerGap = px(getComputedStyle(foot).columnGap);
        }
        out.cards = [...scope.querySelectorAll('.card')].filter(vis).map((c) => {
            const head = c.querySelector(':scope > .card-head');
            return {
                card: name(c),
                padding: px(getComputedStyle(c).padding),
                ...(head ? { headGap: px(getComputedStyle(head).columnGap), headBelow: px(getComputedStyle(head).marginBottom) } : {}), // prettier-ignore
            };
        });
        out.linked = [...scope.querySelectorAll('.linked')].filter(vis).map((l) => {
            const rows = [...l.children].filter(vis);
            return rows
                .map((r, i) => {
                    const cs = getComputedStyle(r);
                    const gap = i ? Math.round(r.getBoundingClientRect().top - rows[i - 1].getBoundingClientRect().bottom) : 0; // prettier-ignore
                    const radii = [cs.borderTopLeftRadius, cs.borderTopRightRadius, cs.borderBottomRightRadius, cs.borderBottomLeftRadius]; // prettier-ignore
                    return `${radii.map((x) => parseFloat(x)).join(' ')}${i ? ` gap ${gap}` : ''}`;
                })
                .join(' | ');
        });
        // Settings-like columns of cards, and the kit's setting rows (design.md §5: gap 16; rows 14 0, gap 16)
        const cols = [...scope.querySelectorAll('.cols')].filter(vis);
        if (cols.length) {
            out.cols = [
                ...new Set(cols.map((c) => `${px(getComputedStyle(c).columnGap)}/${px(getComputedStyle(c).rowGap)}`)),
            ].join(', ');
            out.colGap = [
                ...new Set([...scope.querySelectorAll('.col')].filter(vis).map((c) => px(getComputedStyle(c).rowGap))),
            ].join(', ');
        }
        const rows = [...scope.querySelectorAll('.setting')].filter(vis);
        if (rows.length)
            out.settingRows = [
                ...new Set(
                    rows.map(
                        (r) => `padding ${px(getComputedStyle(r).padding)}, gap ${px(getComputedStyle(r).columnGap)}`
                    )
                ),
            ].join('; ');
        // Flex rows of buttons: their gap
        out.buttonRows = [
            ...new Set(
                [...scope.querySelectorAll('.btn')]
                    .filter(vis)
                    .map((b) => b.parentElement)
                    .filter((r) => r && [...r.children].filter((c) => c.classList.contains('btn')).length > 1)
                    .map((r) => `${name(r)} gap ${px(getComputedStyle(r).columnGap)}`)
            ),
        ];
        // Margins: every visible element of the page or dialog with a margin (spacing must be gaps)
        out.margins = [
            ...new Set(
                [...scope.querySelectorAll('*')]
                    .filter(vis)
                    .map((e) => {
                        const cs = getComputedStyle(e);
                        const mm = [cs.marginTop, cs.marginRight, cs.marginBottom, cs.marginLeft];
                        if (mm.every((x) => x === '0px')) return null;
                        if (cs.position === 'absolute' || cs.position === 'fixed') return null;
                        // The kit's own: section labels, a card head's 12 px below, a sheet's sticky header and footer
                        const kit = e.matches('.sec-label, .card-head, dialog.sheet > .body > header, dialog.sheet > .body > footer'); // prettier-ignore
                        // margin-left: auto pushing the last item of a flex row to its end
                        const par = e.parentElement && getComputedStyle(e.parentElement);
                        const auto = par?.display.includes('flex') && e === e.parentElement.lastElementChild && parseFloat(cs.marginLeft) > 0 && mm[0] === '0px' && mm[2] === '0px'; // prettier-ignore
                        return `${name(e)} margin ${auto ? 'auto (pushed to the end)' : px(mm.join(' '))}${kit ? ' [kit]' : ''}`;
                    })
                    .filter(Boolean)
            ),
        ];
        return out;
    });
    spacing[label] = m;
}
async function shot(p, name, full = true) {
    n++;
    const file = join(OUT, `${String(n).padStart(2, '0')}-${name}.png`);
    await p.screenshot({ path: file, fullPage: full });
    await measure(p, name);
    console.log(file);
}
const dialog = (p) => p.locator('dialog[open]').last();
const close = async (p) => {
    await p.keyboard.press('Escape');
    await settle(p, 400);
};

// --- Automations --------------------------------------------------------------------------------
for (const [w, h, dark, tag] of [
    [360, 780, false, '360'],
    [1200, 860, false, '1200'],
    [360, 780, true, 'dark-360'],
]) {
    const p = await open({ width: w, height: h, dark });
    await go(p, '/automations');
    await shot(p, `automations-${tag}`);
    await p.close();
}
let p = await open({ seed: { ...SEED, 'beacon.automations': [], 'beacon.runs': [] } });
await go(p, '/automations');
await shot(p, 'automations-empty-360');
await p.getByRole('button', { name: 'New automation' }).click();
await settle(p);
await shot(p, 'gallery-360', false);
await dialog(p).getByText('Bedtime', { exact: true }).click();
await settle(p, 900);
await shot(p, 'editor-from-gallery-360', false);
await p.close();

p = await open();
await go(p, '/automations');
await p.getByRole('button', { name: 'Bedtime actions' }).click();
await settle(p, 300);
await p.getByRole('menuitem', { name: 'Edit' }).click();
await settle(p, 900);
await shot(p, 'editor-360', false);
// A small step: a floating dialog
await dialog(p).locator('.sen').nth(0).click();
await settle(p);
await shot(p, 'step-small-360', false);
await dialog(p)
    .getByRole('button', { name: 'More options' })
    .click()
    .catch(() => {});
await settle(p, 500);
await shot(p, 'step-more-options-360', false);
await close(p);
// "Only if…": full screen, with conditions and the steps inside
await dialog(p).locator('.sen').nth(4).click();
await settle(p);
await shot(p, 'step-if-360', false);
await close(p);
// Lights
await dialog(p).locator('.sen').nth(1).click();
await settle(p);
await shot(p, 'step-lights-360', false);
await close(p);
// Add a step
await dialog(p).getByRole('button', { name: 'Add a step' }).last().click();
await settle(p);
await shot(p, 'picker-360', false);
await dialog(p).getByRole('radio', { name: 'Web' }).click();
await settle(p, 400);
await shot(p, 'picker-web-360', false);
await dialog(p).getByText('Web request', { exact: true }).click();
await settle(p);
await shot(p, 'step-http-360', false);
await dialog(p).getByRole('button', { name: 'Cancel' }).click();
await settle(p);
await dialog(p).getByRole('button', { name: 'Add a step' }).last().click();
await settle(p);
await dialog(p).getByLabel('Search steps').fill('timer');
await settle(p, 400);
await shot(p, 'picker-search-360', false);
await dialog(p)
    .getByRole('button', { name: 'Close' })
    .first()
    .click()
    .catch(() => p.keyboard.press('Escape'));
await settle(p);
await dialog(p)
    .getByText('More options', { exact: true })
    .last()
    .click()
    .catch(() => {});
await settle(p, 500);
await shot(p, 'editor-more-options-360', false);
await p.close();

// A step this version no longer has (a 0.2.0 print step): "not available", Remove
p = await open();
await go(p, '/automations');
await p.getByRole('button', { name: 'Shopping list actions' }).click();
await settle(p, 300);
await p.getByRole('menuitem', { name: 'Edit' }).click();
await settle(p, 900);
await shot(p, 'editor-gone-step-360', false);
await dialog(p).locator('.sen').nth(0).click();
await settle(p);
await shot(p, 'step-gone-360', false);
await p.close();

// Desk focus: two taps taking turns
p = await open();
await go(p, '/automations');
await p.getByRole('button', { name: 'Desk focus actions' }).click();
await settle(p, 300);
await p.getByRole('menuitem', { name: 'Edit' }).click();
await settle(p, 900);
await shot(p, 'editor-turns-360', false);
await p.close();

// Run log
p = await open();
await go(p, '/automations');
await p.getByRole('button', { name: 'Runs' }).click();
await settle(p);
await shot(p, 'runlog-360', false);
await p.close();

// Editor at 1200 and dark
for (const [w, h, dark, tag] of [
    [1200, 860, false, '1200'],
    [360, 780, true, 'dark-360'],
]) {
    p = await open({ width: w, height: h, dark });
    await go(p, '/automations');
    await p.getByRole('button', { name: 'Bedtime actions' }).click();
    await settle(p, 300);
    await p.getByRole('menuitem', { name: 'Edit' }).click();
    await settle(p, 900);
    await shot(p, `editor-${tag}`, false);
    await dialog(p).getByRole('button', { name: 'Add a step' }).last().click();
    await settle(p);
    await shot(p, `picker-${tag}`, false);
    await p.close();
}

// --- Chores -------------------------------------------------------------------------------------
for (const [w, h, dark, tag] of [
    [360, 780, false, '360'],
    [1200, 860, false, '1200'],
    [360, 780, true, 'dark-360'],
]) {
    p = await open({ width: w, height: h, dark });
    await go(p, '/chores');
    await shot(p, `chores-${tag}`);
    await p.close();
}
p = await open({ seed: { ...SEED, 'beacon.chores': [], 'beacon.choreDone': {} } });
await go(p, '/chores');
await shot(p, 'chores-empty-360');
await p.close();
p = await open();
await go(p, '/chores');
await p.getByRole('button', { name: 'New', exact: true }).click();
await settle(p);
await shot(p, 'chore-new-360', false);
await dialog(p)
    .getByRole('radio', { name: /days and times/i })
    .click()
    .catch(() => {});
await settle(p, 400);
await shot(p, 'chore-new-weekly-360', false);
await close(p);
await p.getByRole('button', { name: 'Water the plants actions' }).click();
await settle(p, 300);
await p.getByRole('menuitem', { name: 'History' }).click();
await settle(p);
await shot(p, 'chore-history-360', false);
await p.close();

// --- A tag's page: what it does ------------------------------------------------------------------
p = await open();
await go(p, '/tag/04:11:22:33:44:55:66');
await shot(p, 'tag-linked-360');
await p.close();
p = await open({ width: 1200, height: 900 });
await go(p, '/tag/04:11:22:33:44:55:88');
await shot(p, 'tag-chore-1200');
await p.close();
p = await open({ dark: true });
await go(p, '/tag/04:11:22:33:44:55:66');
await shot(p, 'tag-linked-dark-360');
await p.close();
// A tag Beacon doesn't know, holding a plain link: it runs nothing until something is written
p = await open();
await go(p, `/tag/${BLANK_TAG.uid}`);
await p.evaluate((t) => {
    window.beaconFake.tag = t;
    window.beaconFake.auto = 300;
}, BLANK_TAG);
await p.getByRole('button', { name: 'Scan', exact: true }).click();
await settle(p, 1500);
await shot(p, 'tag-blank-360');
await p.getByRole('button', { name: 'Choose' }).click();
await settle(p);
await shot(p, 'tag-picker-360', false);
await dialog(p).getByText('Bedtime', { exact: true }).click();
await settle(p);
await shot(p, 'tag-chosen-360');
await p.close();

// --- Settings -----------------------------------------------------------------------------------
for (const [w, h, dark, tag] of [
    [360, 780, false, '360'],
    [1200, 900, false, '1200'],
    [360, 780, true, 'dark-360'],
]) {
    p = await open({ width: w, height: h, dark });
    for (const tab of ['general', 'access', 'devices', 'data']) {
        await go(p, tab === 'general' ? '/settings/general' : `/settings/${tab}`);
        await shot(p, `settings-${tab}-${tag}`);
    }
    await p.close();
}
p = await open({ seed: { ...SEED, 'beacon.light': null } });
await go(p, '/settings/devices');
await p
    .getByRole('button', { name: /Find the strip|Find/ })
    .first()
    .click();
await settle(p, 6500);
await shot(p, 'light-scan-360', false);
await p.close();

writeFileSync(join(OUT, 'spacing.json'), JSON.stringify(spacing, null, 2));
console.log(join(OUT, 'spacing.json'));
await browser.close();
