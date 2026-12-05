// The owner's own web apps, for the step "Your web apps": open one at a page. Domains found in each
// app's folder (deploy notes, Launcher links); the ones marked `guess` weren't written anywhere and
// follow the same pattern: the step's link stays editable either way.
import type { IconName } from '@beedywool/kit/components/Icon.vue';

export interface Pwa {
    id: string;
    name: string;
    url: string;
    icon: IconName;
    /** The address follows the pattern but wasn't found written down */
    guess?: boolean;
}

export const PWAS: Pwa[] = [
    { id: 'lock', name: 'Lock', url: 'https://lock.example.com', icon: 'lock' },
    { id: 'frames', name: 'Frames', url: 'https://frames.example.com', icon: 'image' },
    { id: 'cadence', name: 'Cadence', url: 'https://cadence.example.com', icon: 'music' },
    { id: 'escale', name: 'Escale', url: 'https://escale.example.com', icon: 'luggage', guess: true },
    { id: 'stabilite', name: 'Stability', url: 'https://stabilite.example.com', icon: 'speed' },
    { id: 'parcel', name: 'Parcel', url: 'https://parcel.example.com', icon: 'box', guess: true },
    { id: 'recur', name: 'Recur', url: 'https://recur.example.com', icon: 'repeat', guess: true },
    { id: 'lights', name: 'Lights', url: 'https://lights.example.com', icon: 'lightbulb' },
    { id: 'launcher', name: 'Launcher', url: 'https://launcher.example.com', icon: 'apps' },
    { id: 'press', name: 'Press', url: 'https://press.example.com', icon: 'print' },
    { id: 'verse', name: 'Verse', url: 'https://verse.example.com', icon: 'music' },
    { id: 'forge', name: 'Forge', url: 'https://forge.example.com', icon: 'shapes' },
    { id: 'stash', name: 'Stash', url: 'https://stash.example.com', icon: 'storage', guess: true },
    { id: 'vps-admin', name: 'VPS-Admin', url: 'https://vps-admin.example.com', icon: 'devices' },
    { id: 'other', name: 'Another address', url: '', icon: 'link' },
];

export const pwaById = (id: string) => PWAS.find((p) => p.id === id);

/** The full link a step opens: the app's address (or the step's own) plus the page. */
export function pwaLink(app: string, path: string | undefined, url?: string): string {
    const base = (app === 'other' ? (url ?? '') : (pwaById(app)?.url ?? url ?? '')).replace(/\/+$/, '');
    const p = (path ?? '').trim();
    if (!p) return base;
    return p.startsWith('/') ? base + p : `${base}/${p}`;
}
