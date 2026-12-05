// Beacon's icons, in the style of every app (the kit's design.md §4): the 12-wave "sunny" shape in
// #4f378b with the glyph in #eaddff. Writes the browser's favicon (web/public/favicon.svg, for
// development) and the Android adaptive icon (vector drawables: foreground, monochrome for themed
// icons, and the #eaddff background). No PNGs: minSdk 26 always uses the adaptive icon.
// The glyph is Material Symbols Rounded "contactless", from
//   python3 web/node_modules/@beedywool/kit/tools/glyph.py web/src/assets/fonts/material-symbols-rounded.woff2 contactless
// Run: node tools/build-app-icons.mjs
import { writeFileSync } from 'node:fs';
import { join } from 'node:path';

const root = join(import.meta.dirname, '..');
const res = join(root, 'android/app/src/main/res');
// The 12-wave "sunny" shape (0..100 coordinates)
const SHAPE =
    'M99.2,50.0 L98.6,53.2 L96.8,56.2 L94.5,58.9 L92.2,61.3 L90.6,63.8 L89.8,66.5 L89.7,69.6 L89.8,73.0 L89.7,76.6 L88.9,79.8 L87.0,82.4 L84.1,84.1 L80.7,85.1 L77.3,85.5 L74.1,86.0 L71.4,87.0 L69.2,88.9 L67.1,91.4 L65.0,94.2 L62.5,96.6 L59.6,98.2 L56.4,98.6 L53.1,97.7 L50.0,96.0 L47.1,94.1 L44.4,92.7 L41.6,92.0 L38.7,92.2 L35.4,93.0 L31.9,93.6 L28.5,93.7 L25.4,92.6 L23.0,90.5 L21.2,87.5 L20.1,84.1 L19.1,80.9 L17.8,78.2 L15.9,76.2 L13.2,74.6 L10.2,73.0 L7.1,71.1 L4.8,68.7 L3.5,65.8 L3.4,62.5 L4.3,59.1 L5.6,55.8 L6.8,52.8 L7.2,50.0 L6.8,47.2 L5.6,44.2 L4.3,40.9 L3.4,37.5 L3.5,34.2 L4.8,31.3 L7.1,28.9 L10.2,27.0 L13.2,25.4 L15.9,23.8 L17.8,21.8 L19.1,19.1 L20.1,15.9 L21.2,12.5 L23.0,9.5 L25.4,7.4 L28.5,6.3 L31.9,6.4 L35.4,7.0 L38.7,7.8 L41.6,8.0 L44.4,7.3 L47.1,5.9 L50.0,4.0 L53.1,2.3 L56.4,1.4 L59.6,1.8 L62.5,3.4 L65.0,5.8 L67.1,8.6 L69.2,11.1 L71.4,13.0 L74.1,14.0 L77.3,14.5 L80.7,14.9 L84.1,15.9 L87.0,17.6 L88.9,20.2 L89.7,23.4 L89.8,27.0 L89.7,30.4 L89.8,33.5 L90.6,36.2 L92.2,38.7 L94.5,41.1 L96.8,43.8 L98.6,46.8 Z';
// Font units, 960 per em, y up
const GLYPH =
    'M272 443Q269 426 276.0 410.5Q283 395 299 389Q315 383 329.5 390.0Q344 397 348 413Q352 429 354.0 446.0Q356 463 356 480Q356 497 354.0 514.0Q352 531 348 547Q344 563 329.5 570.0Q315 577 299 571Q283 565 276.0 549.5Q269 534 272 517Q274 508 275.0 498.5Q276 489 276.0 480.0Q276 471 275.0 461.5Q274 452 272 443ZM404 388Q399 371 405.5 356.0Q412 341 427 335Q443 328 458.5 335.5Q474 343 479 360Q488 389 492.0 419.0Q496 449 496.0 480.0Q496 511 492.0 541.0Q488 571 479 600Q474 617 458.5 624.5Q443 632 427 625Q412 619 405.5 604.0Q399 589 404 572Q410 550 413.0 527.0Q416 504 416.0 480.0Q416 456 413.0 433.0Q410 410 404 388ZM535 338Q530 321 535.5 305.0Q541 289 557 282Q573 275 588.5 282.0Q604 289 609 306Q623 348 629.5 391.0Q636 434 636.0 480.0Q636 526 629.5 569.0Q623 612 609 654Q604 671 588.5 678.0Q573 685 557 678Q541 671 535.5 655.0Q530 639 535 622Q546 588 551.0 552.5Q556 517 556.0 480.0Q556 443 551.0 407.5Q546 372 535 338ZM480 80Q397 80 324.0 111.5Q251 143 197.0 197.0Q143 251 111.5 324.0Q80 397 80 480Q80 563 111.5 636.0Q143 709 197.0 763.0Q251 817 324.0 848.5Q397 880 480 880Q563 880 636.0 848.5Q709 817 763.0 763.0Q817 709 848.5 636.0Q880 563 880 480Q880 397 848.5 324.0Q817 251 763.0 197.0Q709 143 636.0 111.5Q563 80 480 80ZM480 160Q614 160 707.0 253.0Q800 346 800 480Q800 614 707.0 707.0Q614 800 480 800Q346 800 253.0 707.0Q160 614 160 480Q160 346 253.0 253.0Q346 160 480 160ZM480 480Q480 480 480.0 480.0Q480 480 480 480Q480 480 480.0 480.0Q480 480 480 480Q480 480 480.0 480.0Q480 480 480 480Q480 480 480.0 480.0Q480 480 480 480Z';

const PURPLE = '#4f378b';
const LAVENDER = '#eaddff';

const svgGlyph = `<g transform="translate(50 50) scale(0.05625) translate(-480 480) scale(1 -1)"><path d="${GLYPH}" fill="${LAVENDER}"/></g>`;
writeFileSync(
    join(root, 'web/public/favicon.svg'),
    `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100"><path d="${SHAPE}" fill="${PURPLE}"/>${svgGlyph}</svg>`
);

// Android vector groups apply one transform each, nested like the SVG's chain above
const glyphGroups = (color) => `
        <group android:translateX="50" android:translateY="50">
            <group android:scaleX="0.05625" android:scaleY="0.05625">
                <group android:translateX="-480" android:translateY="480">
                    <group android:scaleY="-1">
                        <path android:fillColor="${color}" android:pathData="${GLYPH}" />
                    </group>
                </group>
            </group>
        </group>`;

/** The 100-unit mark placed on the 108 dp adaptive canvas at `frac` of its width, centred. */
function vector(inner, frac) {
    const k = (108 * frac) / 100;
    const off = (108 - 100 * k) / 2;
    return `<?xml version="1.0" encoding="utf-8"?>
<!-- Made by tools/build-app-icons.mjs -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp"
    android:height="108dp"
    android:viewportWidth="108"
    android:viewportHeight="108">
    <group android:translateX="${off.toFixed(3)}" android:translateY="${off.toFixed(3)}">
        <group android:scaleX="${k.toFixed(5)}" android:scaleY="${k.toFixed(5)}">${inner}
        </group>
    </group>
</vector>
`;
}

// 55 % of the canvas, like the PWAs' maskable icon (shape at 72 % of the image) once Chrome maps its
// 80 % safe zone onto the 66 dp adaptive safe zone: 0.72 x 82.5 dp = 59.4 dp of 108
writeFileSync(
    join(res, 'drawable/ic_launcher_foreground.xml'),
    vector(
        `
        <path android:fillColor="${PURPLE}" android:pathData="${SHAPE}" />${glyphGroups(LAVENDER)}`,
        0.55
    )
);
writeFileSync(join(res, 'drawable/ic_launcher_monochrome.xml'), vector(glyphGroups('#FFFFFFFF'), 0.55));
writeFileSync(
    join(res, 'values/ic_launcher_background.xml'),
    `<?xml version="1.0" encoding="utf-8"?>\n<resources>\n    <color name="ic_launcher_background">#EADDFF</color>\n</resources>\n`
);
const adaptive = `<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@color/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
`;
writeFileSync(join(res, 'mipmap-anydpi/ic_launcher.xml'), adaptive);
writeFileSync(join(res, 'mipmap-anydpi/ic_launcher_round.xml'), adaptive);
console.log('favicon.svg, adaptive icon written');
