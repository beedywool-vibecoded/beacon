// Reference screenshots for docs/reference (and the README) from a running app, started with
// AUTH=none. Uses Playwright's Chromium.
//   node tools/screenshots.cjs http://localhost:8080 docs/reference
const { chromium } = require('playwright');
const { mkdirSync } = require('node:fs');
const { join } = require('node:path');

const BASE = process.argv[2] ?? 'http://localhost:8080';
const OUT = process.argv[3] ?? 'docs/reference';
mkdirSync(OUT, { recursive: true });
const ID = process.env.APP_ID ?? 'template';

async function context(browser, { mode = 'dark', seed = '#6750A4', phone = false } = {}) {
    const ctx = await browser.newContext({
        colorScheme: mode,
        ...(phone
            ? { viewport: { width: 412, height: 860 }, isMobile: true, hasTouch: true, deviceScaleFactor: 2 }
            : { viewport: { width: 1440, height: 1000 }, deviceScaleFactor: 1 }),
    });
    await ctx.addInitScript(
        ([id, m, s]) => {
            localStorage.setItem(`${id}.mode`, m);
            localStorage.setItem(`${id}.seed`, s);
        },
        [ID, mode, seed]
    );
    return ctx;
}

const settle = (p, ms = 1200) => p.waitForTimeout(ms);

(async () => {
    const browser = await chromium.launch();
    const shot = (p, name, opts = {}) => p.screenshot({ path: join(OUT, `${name}.png`), ...opts });

    // Shell, dark and light, with a few items
    let ctx = await context(browser);
    let p = await ctx.newPage();
    await p.goto(BASE + '/');
    await settle(p);
    for (const t of ['Check the tyre pressure', 'Book the train to Lyon', 'Renew the passport']) {
        await p.fill('input[aria-label="New item"]', t);
        await p.press('input[aria-label="New item"]', 'Enter');
        await settle(p, 400);
    }
    await p.locator('.item .tick').last().click();
    await settle(p, 600);
    await shot(p, 'shell-dark');
    await p.goto(BASE + '/settings');
    await settle(p);
    await shot(p, 'settings-dark');

    // Every component, then one area at a time
    await p.goto(BASE + '/components');
    await settle(p);
    await shot(p, 'components-dark', { fullPage: true });
    for (const el of await p.locator('[data-ref]').all()) {
        await el.screenshot({ path: join(OUT, `ref-${await el.getAttribute('data-ref')}.png`) });
    }
    await p
        .locator('.ccard, [class*="ccard"]')
        .first()
        .screenshot({ path: join(OUT, 'ref-collapsible.png') })
        .catch(() => {});
    // Windows and feedback
    await p.getByRole('button', { name: 'Dialog', exact: true }).click();
    await settle(p, 600);
    await shot(p, 'dialog');
    await p.keyboard.press('Escape');
    await settle(p, 400);
    await p.getByRole('button', { name: 'Example actions' }).click();
    await settle(p, 400);
    const box = await p.locator('[data-ref="windows"]').boundingBox();
    await shot(p, 'menu', { clip: { x: box.x, y: box.y, width: box.width, height: box.height + 200 } });
    await p.keyboard.press('Escape');
    await p.getByRole('button', { name: 'Confirm and snackbar' }).click();
    await settle(p, 500);
    await shot(p, 'confirm');
    await p.getByRole('button', { name: 'Send', exact: true }).click();
    await settle(p, 500);
    await shot(p, 'snackbar');
    await ctx.close();

    // Light theme, another seed
    ctx = await context(browser, { mode: 'light', seed: '#006A6A' });
    p = await ctx.newPage();
    await p.goto(BASE + '/');
    await settle(p);
    await shot(p, 'shell-light');
    await p.goto(BASE + '/components');
    await settle(p);
    await shot(p, 'components-light', { fullPage: true });
    await ctx.close();

    // Phone
    ctx = await context(browser, { phone: true });
    p = await ctx.newPage();
    await p.goto(BASE + '/');
    await settle(p);
    await shot(p, 'phone-home');
    await p.goto(BASE + '/components');
    await settle(p);
    await shot(p, 'phone-components');
    await p.getByRole('button', { name: 'Full-screen dialog' }).click();
    await settle(p, 700);
    await shot(p, 'fullscreen-dialog');
    await ctx.close();

    await browser.close();
    console.log('screenshots written to', OUT);
})();
