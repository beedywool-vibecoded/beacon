// The native popup card and the ringing alarm screen (android/…/ui/Palette.kt) wear the app's colors: whenever the kit writes
// its theme on :root, the computed color roles are copied to Preferences ("beacon.theme"), under
// "light" or "dark" (told apart by the page color), so a popup matches whichever the phone shows.
import { Preferences } from '@capacitor/preferences';

const ROLES = [
    'surface',
    'sch',
    'schh',
    'on-surface',
    'on-sv',
    'primary',
    'on-primary',
    'secc',
    'on-secc',
    'pc',
    'on-pc',
    'outline-v',
    'tc',
];
const KEY = 'beacon.theme';

function hex(color: string): string | null {
    const c = color.trim();
    if (/^#[0-9a-f]{6}$/i.test(c)) return c.toLowerCase();
    const m = c.match(/^rgba?\((\d+)[ ,]+(\d+)[ ,]+(\d+)/i);
    return m ? `#${[m[1], m[2], m[3]].map((x) => Number(x).toString(16).padStart(2, '0')).join('')}` : null;
}

async function save() {
    const css = getComputedStyle(document.documentElement);
    const roles: Record<string, string> = {};
    for (const r of ROLES) {
        const v = hex(css.getPropertyValue(`--${r}`));
        if (v) roles[r] = v;
    }
    if (!roles.surface) return;
    const n = parseInt(roles.surface.slice(1), 16);
    const dark = ((n >> 16) & 255) + ((n >> 8) & 255) + (n & 255) < 384;
    const { value } = await Preferences.get({ key: KEY });
    let all: Record<string, unknown>;
    try {
        all = value ? (JSON.parse(value) as Record<string, unknown>) : {};
    } catch {
        all = {};
    }
    all[dark ? 'dark' : 'light'] = roles;
    await Preferences.set({ key: KEY, value: JSON.stringify(all) });
}

export function syncTheme() {
    let t = 0;
    const later = () => {
        clearTimeout(t);
        t = window.setTimeout(() => void save(), 400);
    };
    new MutationObserver(later).observe(document.documentElement, {
        attributes: true,
        attributeFilter: ['style', 'class'],
    });
    window.matchMedia('(prefers-color-scheme: dark)').addEventListener('change', later);
    later();
}
