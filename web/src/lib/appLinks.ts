// The owner's apps Beacon can talk to ("Your apps" steps): each connection is the app's address and
// a token made in that app, pasted once in Settings → Apps. Kept on the phone only, in Preferences
// (`beacon.apps`), and in the backup file like the automations (whose web requests carry the same
// tokens). No Vue or Capacitor here: node tests import it; lib/appStore.ts keeps them.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { PWAS } from './pwas.ts';
import type { Step } from './steps.ts';

export const APPS_KEY = 'beacon.apps';

export interface AppLink {
    url: string;
    token: string;
}

export interface AppDef {
    id: string;
    name: string;
    icon: IconName;
    /** What its steps can do, one line */
    can: string;
    /** Where the token is made, said in the dialog */
    where: string;
    /** A GET that works with a good token: "Check" in the dialog */
    check: string;
}

const pwaUrl = (id: string) => PWAS.find((p) => p.id === id)?.url ?? '';

export const APPS: AppDef[] = [
    {
        id: 'lights',
        name: 'Lights',
        icon: 'lightbulb',
        can: 'Your scenes, for the light strip',
        where: 'In Lights: Settings, Account, API tokens.',
        check: '/api/scenes',
    },
    {
        id: 'stabilite',
        name: 'Stability',
        icon: 'speed',
        can: 'Mark a habit done, add a meal, log a mood',
        where: 'In Stability: Settings, Account, API tokens.',
        check: '/api/quick/goals',
    },
    {
        id: 'cadence',
        name: 'Cadence',
        icon: 'music',
        can: 'Play a playlist, liked songs or everything',
        where: 'In Cadence: Settings, Account, API tokens.',
        check: '/api/quick/playlists',
    },
    {
        id: 'parcel',
        name: 'Parcel',
        icon: 'box',
        can: 'Show where your parcels are',
        where: 'In Parcel: Settings, Data, Read token.',
        check: '/api/reader',
    },
    {
        id: 'recur',
        name: 'Recur',
        icon: 'repeat',
        can: 'Show the next payments',
        where: 'In Recur: Settings, Account, API tokens.',
        check: '/api/quick/next',
    },
    {
        id: 'lock',
        name: 'Lock',
        icon: 'lock',
        can: 'Show the time left',
        where: 'In Lock: Settings, Account, API tokens.',
        check: '/api/quick/status',
    },
    {
        id: 'vps-admin',
        name: 'Servers',
        icon: 'devices',
        can: 'Show the status, restart one app',
        where: 'In VPS Admin: Settings, This server, API tokens.',
        check: '/api/quick/token',
    },
];

export const appDef = (id: string) => APPS.find((a) => a.id === id);
export const defaultUrl = (id: string) => pwaUrl(id);

/** "https://lights.example.com/" → "https://lights.example.com"; null when it isn't a web address. */
export function cleanUrl(raw: string): string | null {
    const t = raw.trim().replace(/\/+$/, '');
    if (!/^https?:\/\/[^\s/?#]+$/i.test(t)) return null;
    return t;
}

/** Where a step that came from an app shows it: its sentence and icon (the native side ignores it). */
export interface StepFrom {
    app: string;
    label: string;
    icon: IconName;
}

/** A web request to one of the apps with its token: the steps "Your apps" presets become. */
export function appRequest(
    app: string,
    link: AppLink,
    method: 'GET' | 'POST' | 'PUT',
    path: string,
    body?: unknown
): Step {
    return {
        id: '',
        type: 'http',
        method,
        url: link.url + path,
        headers: body === undefined ? [] : [{ key: 'Content-Type', value: 'application/json' }],
        body: body === undefined ? '' : JSON.stringify(body),
        auth: 'bearer',
        token: link.token,
        timeout: 15,
        src: app,
    };
}

/**
 * After a connection changed (new address or token): every step that came from that app talks to
 * the new one. Nested steps too ("Only if…", "Repeat"). Returns how many steps changed.
 */
export function relinkSteps(lists: Step[][], app: string, old: AppLink | undefined, link: AppLink): number {
    let n = 0;
    const walk = (list: Step[] | undefined) => {
        for (const s of list ?? []) {
            if (s.src === app && s.type === 'http') {
                if (old && s.url?.startsWith(old.url)) s.url = link.url + s.url.slice(old.url.length);
                s.token = link.token;
                n++;
            }
            walk(s.steps);
            walk(s.then);
            walk(s.else);
        }
    };
    lists.forEach(walk);
    return n;
}
