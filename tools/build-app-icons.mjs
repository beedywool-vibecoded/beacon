// App icons (favicon, PWA icons, maskable, Apple touch icon) with Lock, Parcel and Escale's exact style:
// the same 12-wave "sunny" shape in #4f378b with the glyph in #eaddff, and #eaddff behind the
// maskable and Apple icons, at the same proportions as Escale's files. Uses rsvg-convert, else ImageMagick, else Playwright's Chromium.
// Run: node tools/build-app-icons.mjs
import { readFileSync, writeFileSync, mkdtempSync } from 'node:fs';
import { execFileSync } from 'node:child_process';
import { join } from 'node:path';
import { tmpdir } from 'node:os';
import { createRequire } from 'node:module';

const root = join(import.meta.dirname, '..');
const pub = join(root, 'web/public');
const fav = readFileSync(join(pub, 'favicon.svg'), 'utf8');
// The shape is the first path of the favicon (0..100 coordinates, the 12-wave "sunny" shape of
// every app). The glyph is a Material Symbols Rounded outline in font units (960 per em, y up):
// tools/README.md says how to take another one out of the icon font.
const shape = fav.match(/<path d="(M99[^"]+)"/)?.[1];
if (!shape) throw new Error('shape path not found in favicon.svg');
// Material Symbols Rounded "widgets" (outlined, like the font subset draws it)
const GLYPH =
    'M638 468 468 638Q462 644 459.5 651.0Q457 658 457.0 666.0Q457 674 459.5 681.0Q462 688 468 694L638 864Q644 870 651.0 872.5Q658 875 666.0 875.0Q674 875 681.0 872.5Q688 870 694 864L864 694Q870 688 872.5 681.0Q875 674 875.0 666.0Q875 658 872.5 651.0Q870 644 864 638L694 468Q688 462 681.0 459.5Q674 457 666.0 457.0Q658 457 651.0 459.5Q644 462 638 468ZM120 560V800Q120 817 131.5 828.5Q143 840 160 840H400Q417 840 428.5 828.5Q440 817 440 800V560Q440 543 428.5 531.5Q417 520 400 520H160Q143 520 131.5 531.5Q120 543 120 560ZM520 160V400Q520 417 531.5 428.5Q543 440 560 440H800Q817 440 828.5 428.5Q840 417 840 400V160Q840 143 828.5 131.5Q817 120 800 120H560Q543 120 531.5 131.5Q520 143 520 160ZM120 160V400Q120 417 131.5 428.5Q143 440 160 440H400Q417 440 428.5 428.5Q440 417 440 400V160Q440 143 428.5 131.5Q417 120 400 120H160Q143 120 131.5 131.5Q120 143 120 160ZM200 600H360V760H200ZM667 552 780 665 667 778 554 665ZM600 200H760V360H600ZM200 200H360V360H200ZM360 600ZM554 665ZM360 360ZM600 360Z';

const PURPLE = '#4f378b';
const LAVENDER = '#eaddff';
// Glyph: flipped from font units to SVG (y down), centred, as large as Lock's padlock
const glyph = `<g transform="translate(50 50) scale(0.05625) translate(-480 480) scale(1 -1)"><path d="${GLYPH}" fill="${LAVENDER}"/></g>`;
const mark = `<path d="${shape}" fill="${PURPLE}"/>${glyph}`;

/** `size` px icon; the mark spans `frac` of it, centred, over `bg` (none: transparent). */
function svg(frac, bg) {
    const pad = (100 / frac - 100) / 2;
    const vb = `${-pad} ${-pad} ${100 + 2 * pad} ${100 + 2 * pad}`;
    const back = bg
        ? `<rect x="${-pad}" y="${-pad}" width="${100 + 2 * pad}" height="${100 + 2 * pad}" fill="${bg}"/>`
        : '';
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${vb}">${back}${mark}</svg>`;
}

const pending = [];
const tmp = mkdtempSync(join(tmpdir(), 'app-icons-'));
function png(name, size, frac, bg) {
    const src = join(tmp, `${name}.svg`);
    writeFileSync(src, svg(frac, bg));
    // rsvg-convert when installed, ImageMagick otherwise
    const out = join(pub, 'icons', `${name}.png`);
    try {
        execFileSync('rsvg-convert', ['-w', String(size), '-h', String(size), '-o', out, src]);
    } catch {
        try {
            execFileSync(
                'convert',
                [
                    '-background',
                    'none',
                    '-density',
                    String(Math.ceil((size / 100) * 96 * 4)),
                    src,
                    '-resize',
                    `${size}x${size}`,
                    out,
                ],
                { stdio: 'ignore' }
            );
        } catch {
            pending.push({ src, out, size });
        }
    }
    console.log(`icons/${name}.png ${size}px`);
}

// Proportions matched to Escale's icons (shape bounding box): plain 100 %, maskable 72 % (safe zone), Apple 80 %
writeFileSync(join(pub, 'favicon.svg'), `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100">${mark}</svg>`);
png('icon-192', 192, 1.0);
png('icon-512', 512, 1.0);
png('maskable-v2-192', 192, 0.72, LAVENDER);
png('maskable-v2-512', 512, 0.72, LAVENDER);
png('apple-touch-icon', 180, 0.803, LAVENDER);

// No SVG converter installed: Playwright's Chromium draws them (npm i -D playwright in web/)
if (pending.length) {
    const { chromium } = createRequire(import.meta.url)('playwright');
    const browser = await chromium.launch();
    const page = await browser.newPage();
    for (const { src, out, size } of pending) {
        await page.setViewportSize({ width: size, height: size });
        await page.setContent(
            `<style>html,body{margin:0;background:transparent}svg{width:${size}px;height:${size}px;display:block}</style>${readFileSync(src, 'utf8')}`
        );
        await page.locator('svg').screenshot({ path: out, omitBackground: true });
    }
    await browser.close();
}
