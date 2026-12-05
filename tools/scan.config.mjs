// Beacon's part of the kit's jump scan and alignment check (node_modules/@beedywool/kit/tools): the
// port of `vite preview` (web/, fake NFC bridge), the pages and interactions to play, the toolbars and
// dialogs to measure (docs/design.md in the kit, "Jump scan" and "Toolbars on one centre line").
//   cd web && npm run build && npx vite preview --port 4173
//   npm run jumpscan -- http://localhost:4173 [--only tags-scan,automation-new] [--dialogs]
//   npm run aligncheck -- http://localhost:4173
const scan = (p) => p.getByRole('button', { name: 'Scan a tag' }).first();
const newAutomation = (p) => p.getByRole('button', { name: /New automation|New/ }).first();

export default {
    port: 4173,

    jumpscan: ({ BASE, wait, settle, click, snap, closeDialog }) => ({
        scenarios: [
            { name: 'tags', path: '/', run: async () => {} },
            {
                // The fake bridge taps a tag after 1.5 s: the dialog, then the tag's page
                name: 'tags-scan',
                path: '/',
                run: async (p) => {
                    await click(p, scan(p));
                    await settle(p);
                    await snap(p, 'open');
                    await wait(p, 2500);
                    await settle(p);
                },
            },
            { name: 'write', path: '/write', run: async (p) => p.mouse.wheel(0, 1600).then(() => settle(p)) },
            { name: 'automations', path: '/automations', run: async () => {} },
            {
                name: 'automation-new',
                path: '/automations',
                run: async (p) => {
                    await click(p, newAutomation(p));
                    await settle(p);
                    await snap(p, 'open');
                    await closeDialog(p);
                },
            },
            { name: 'settings', path: '/settings', run: async (p) => p.mouse.wheel(0, 1600).then(() => settle(p)) },
            {
                name: 'dialogs',
                path: '/',
                opt: 'dialogs',
                timeoutMs: 120000,
                run: async (p) => {
                    const list = [
                        ['/', () => click(p, scan(p))],
                        ['/automations', () => click(p, newAutomation(p))],
                    ];
                    for (const [path, open] of list) {
                        await p.goto(BASE + path, { waitUntil: 'load' });
                        await p.evaluate(() => (window.__sampling = true));
                        await wait(p, 1500);
                        await open().catch(() => {});
                        await wait(p, 1000);
                        await p.keyboard.press('Escape');
                        await wait(p, 600);
                    }
                },
            },
        ],
    }),

    aligncheck: () => ({
        pages: ['/', '/write', '/automations', '/settings'],
        toolbars: ['.card-head', '.page-title'],
        dialogs: [
            { name: 'scan', path: '/', open: (p) => scan(p).click() },
            { name: 'automation', path: '/automations', open: (p) => newAutomation(p).click() },
        ],
        componentDialogs: [],
    }),
};
