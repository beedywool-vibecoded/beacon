// Beacon's identity on the web side: main.ts hands it to the kit (`app.use(kit, { app: APP, mark: MARK })`)
// and the pages read it here.
import type { KitApp, KitMark, ThemeConfig } from '@beedywool/kit';
import type { NavItem } from '@beedywool/kit/components/AppShell.vue';

export const APP = {
    /** Shown in the tab title and texts */
    name: 'Beacon',
    /** The wordmark at the top of every page */
    brand: 'BEACON',
    /** Prefix of everything the kit keeps in localStorage ("beacon.seed"…) */
    id: 'beacon',
} as const satisfies KitApp;

/** The GitHub repository whose releases carry the APK (Settings → About checks it) */
export const REPO = 'beedywool-vibecoded/beacon';

/** The mark: the cookie with this filled glyph (the same glyph as the app icon) */
export const MARK: KitMark = { glyph: 'contactless' };

/** Six sections: the four used most in the phone's bottom bar, Alarms and Settings in the hub (the rail shows all). */
export const NAV: NavItem[] = [
    { to: '/', label: 'Tags', icon: 'nfc', also: ['/tag'] },
    { to: '/write', label: 'Write', icon: 'write' },
    { to: '/automations', label: 'Automations', short: 'Actions', icon: 'bolt' },
    { to: '/chores', label: 'Chores', icon: 'chores' },
    { to: '/alarms', label: 'Alarms', icon: 'alarm', mobile: false },
    { to: '/settings', label: 'Settings', icon: 'settings', mobile: false },
];

/** No notifications, nothing to tell the Launcher: the kit's defaults, under Beacon's own keys */
export const THEME: ThemeConfig = { storageKey: 'beacon' };
