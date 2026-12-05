// The app's identity on the web side. Change these once when starting a new app from the
// template (docs/new-app.md); main.ts hands them to the kit (`app.use(kit, { app: APP, mark: MARK })`)
// and the app's own pages read them here.
import type { KitApp, KitMark, ThemeConfig } from '@beedywool/kit';
import type { NavItem } from '@beedywool/kit/components/AppShell.vue';

export const APP = {
    /** Shown in the tab title, notifications and texts ("Add Template to the Home Screen") */
    name: 'Template',
    /** The wordmark at the top of every page: the name in capitals, letter-spaced (the kit's AppShell) */
    brand: 'TEMPLATE',
    /** Prefix of everything kept in localStorage ("template.seed", "template.applock"…) */
    id: 'template',
    /**
     * One sentence under the name on the sign-in page: what the app is for, to whoever lands there.
     * Plain, short, ends with a period (the kit's docs/design.md §14). Empty: no line (an app meant
     * to be discreet).
     */
    description: 'The look, rules and pieces every app starts from.',
} as const satisfies KitApp & { description: string };

/** The mark: the cookie with this filled glyph (the same glyph as the app icons, tools/build-app-icons.mjs) */
export const MARK: KitMark = { glyph: 'gallery' };

/**
 * The sections: rail on a computer, bottom bar on a phone (at most 4 there). The Components page can
 * leave the list before release and stay reachable by its address.
 */
export const NAV: NavItem[] = [
    { to: '/', label: 'Home', icon: 'home' },
    { to: '/components', label: 'Components', icon: 'gallery' },
    { to: '/settings', label: 'Settings', icon: 'settings' },
];

/** The theme: Launcher hello says where notifications are turned on, and that the server relays them */
export const THEME: ThemeConfig = { launcher: { notifications: '/settings/account', relay: true } };
