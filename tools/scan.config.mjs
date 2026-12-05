// The app's part of the kit's jump scan and alignment check (node_modules/@beedywool/kit/tools):
// its port, the pages and interactions to play, the toolbars and dialogs to measure. A new app adds
// its own pages here (docs/design.md in the kit, "Jump scan" and "Toolbars on one centre line").
//   npm run jumpscan -- http://localhost:8080 [--only components-select,dialog] [--dialogs]
//   npm run aligncheck -- http://localhost:8080
export default {
    port: 8080,

    jumpscan: ({ BASE, wait, settle, click, snap, closeDialog, dialogStillOpen }) => ({
        scenarios: [
            { name: 'home', path: '/', run: async () => {} },
            {
                name: 'components',
                path: '/components',
                run: async (p) => p.mouse.wheel(0, 1600).then(() => settle(p)),
            },
            {
                name: 'components-select',
                path: '/components',
                run: async (p) => {
                    await click(p, p.getByRole('combobox', { name: 'City' }));
                    await settle(p);
                    await snap(p, 'open');
                    await p.keyboard.press('Escape');
                    await settle(p);
                },
            },
            {
                name: 'components-menu',
                path: '/components',
                run: async (p) => {
                    await click(p, p.getByRole('button', { name: 'Example actions' }));
                    await settle(p);
                    await snap(p, 'open');
                    await p.keyboard.press('Escape');
                    await settle(p);
                },
            },
            {
                name: 'dialog',
                path: '/components',
                run: async (p) => {
                    await click(p, p.getByRole('button', { name: 'Dialog', exact: true }));
                    await settle(p);
                    await snap(p, 'open');
                    await closeDialog(p);
                },
            },
            {
                name: 'dialog-select',
                path: '/components',
                run: async (p) => {
                    await click(p, p.getByRole('button', { name: 'Large dialog' }));
                    await settle(p);
                    await click(p, p.locator('dialog[open]').getByRole('combobox', { name: 'City' }));
                    await settle(p);
                    await snap(p, 'open');
                    await p.keyboard.press('Escape');
                    await settle(p);
                    await dialogStillOpen(p);
                    await closeDialog(p);
                },
            },
            {
                name: 'fullscreen-dialog',
                path: '/components',
                run: async (p) => {
                    await click(p, p.getByRole('button', { name: 'Full-screen dialog' }));
                    await settle(p);
                    await snap(p, 'open');
                    await closeDialog(p);
                },
            },
            {
                name: 'switches',
                path: '/components',
                run: async (p) => {
                    for (const label of ['Reveal', 'Grow', 'Collapse']) {
                        await click(p, p.getByRole('switch', { name: label }));
                        await settle(p);
                    }
                },
            },
            {
                name: 'settings',
                path: '/settings',
                run: async (p) => p.mouse.wheel(0, 1600).then(() => settle(p)),
            },
            {
                // Every tab, there and back: the height glides, nothing below jumps
                name: 'settings-tabs',
                path: '/settings',
                run: async (p) => {
                    for (const label of ['Storage', 'Account', 'Admin', 'General']) {
                        await click(p, p.locator('.ptab', { hasText: label }));
                        await settle(p);
                    }
                },
            },
            {
                name: 'settings-fold',
                path: '/settings/admin',
                run: async (p) => {
                    // every card that folds, closed then opened again
                    const heads = p.locator('.card button[aria-expanded]');
                    const n = await heads.count();
                    for (let i = 0; i < n; i++) {
                        await click(p, heads.nth(i));
                        await settle(p);
                        await click(p, heads.nth(i));
                        await settle(p);
                    }
                },
            },
            // Every dialog of the app opened once, nothing touched inside: the dialog-height probe
            // checks none of them grows or shrinks after its open animation. `--only dialogs` (or
            // `--dialogs`). A new app adds its own dialogs to the list.
            {
                name: 'dialogs',
                path: '/components',
                opt: 'dialogs',
                timeoutMs: 300000,
                run: async (p) => {
                    const list = [
                        ['/components', () => click(p, p.getByRole('button', { name: 'Dialog', exact: true }))],
                        ['/components', () => click(p, p.getByRole('button', { name: 'Large dialog' }))],
                        ['/components', () => click(p, p.getByRole('button', { name: 'Full-screen dialog' }))],
                    ];
                    // Each page load starts the probe again: what it found so far is kept on this side
                    const keep = async () => {
                        const got = await p.evaluate(() => ({
                            d: window.__dialogs ?? [],
                            seen: window.__dialogsSeen ?? [],
                        }));
                        p.__dialogs.push(...got.d);
                        p.__dialogsSeen.push(...got.seen);
                    };
                    for (const [path, open] of list) {
                        await keep();
                        await p.goto(BASE + path, { waitUntil: 'load' });
                        await p.evaluate(() => (window.__sampling = true));
                        await wait(p, 1500);
                        await open().catch(() => {});
                        await wait(p, 1800);
                        await p.keyboard.press('Escape');
                        await wait(p, 600);
                    }
                },
            },
            // Proves the detector: a block put above the page without animation must be caught
            {
                name: 'selftest',
                path: '/settings',
                selftest: true,
                run: async (p) => {
                    await p.evaluate(() => {
                        const d = document.createElement('div');
                        d.className = 'card';
                        d.style.height = '80px';
                        document.querySelector('.page')?.prepend(d);
                    });
                    await wait(p, 600);
                },
            },
        ],
    }),

    aligncheck: () => ({
        pages: ['/', '/components', '/settings', '/settings/storage', '/settings/account', '/settings/admin'],
        // Rows whose controls share one centre line, measured on every page (the top bar always is)
        toolbars: ['.bar', '.card-head', '.btn-group', '.segmented'],
        // Dialogs of the Components page, opened by their button: their head and actions
        componentDialogs: ['Dialog', 'Large dialog', 'Full-screen dialog'],
    }),
};
