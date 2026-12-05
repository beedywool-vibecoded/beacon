// What each connected app offers under "Your apps" (Add a step) and in the gallery: ready-made
// steps that read like sentences ("Stability: mark 'Pills' done", "Parcel: show my parcels"). Each
// preset is plain steps: a web request with the connection's token, then a popup or notification
// showing the line the app answers (`text`), or a light strip step, or a page of the app to open.
// The lists (habits, scenes, playlists) come from the app with the token. No Vue here: node tests
// import it; `get` is the fetch, given by lib/appStore.ts.
import type { IconName } from '@beedywool/kit/components/Icon.vue';
import { appDef, appRequest, type AppLink } from './appLinks.ts';
import { lookToStep, type Preset, type SceneLook } from './presets.ts';
import { newStep, type Step, type StepType } from './steps.ts';

export type Get = <T>(path: string) => Promise<T>;

const s = (type: StepType, fields: Partial<Step> = {}): Step => ({ ...newStep(type), ...fields });
const quote = (t: string) => `‘${t}’`;

/** A request whose answer's line is shown: in a popup (to read now) or a notification (a done note). */
function said(app: string, link: AppLink, how: 'popup' | 'notify', req: Step, label: string, icon: IconName): Step[] {
    const name = appDef(app)?.name ?? app;
    const first = { ...req, from: { app, label, icon } };
    const show =
        how === 'popup'
            ? s('popup', { title: name, text: '{http.json.text}', seconds: 0, copy: false })
            : s('notify', { title: name, text: '{http.json.text}', buttons: [] });
    show.from = { app, label: `Show what ${name} says`, icon: how === 'popup' ? 'popup' : 'bell' };
    return [first, show];
}

function preset(app: string, key: string, label: string, icon: IconName, steps: () => Step[]): Preset {
    return { id: `${app}:${key}`, label, icon, source: appDef(app)?.name ?? app, steps };
}

// --- Lights: the account's scenes, sent to the strip by Beacon itself (no request on a tap)

export interface LightsScene {
    id: string;
    name: string;
    icon?: string;
    state: SceneLook;
}

export function lightsPresets(scenes: LightsScene[]): Preset[] {
    return scenes.map((sc) =>
        preset('lights', `scene.${sc.id}`, `Lights: scene ${quote(sc.name)}`, 'lightbulb', () => [
            s('lights', {
                ...lookToStep(sc.state),
                from: { app: 'lights', label: `Lights: scene ${quote(sc.name)}`, icon: 'lightbulb' },
            }),
        ])
    );
}

// --- Stability: a habit done, a meal, a mood

export interface StabilityGoal {
    id: number | string;
    title: string;
}

const MOODS: { level: number; word: string }[] = [
    { level: 4, word: 'good' },
    { level: 3, word: 'okay' },
    { level: 2, word: 'low' },
];

export function stabilityPresets(link: AppLink, goals: StabilityGoal[]): Preset[] {
    const app = 'stabilite';
    return [
        ...goals.map((g) => {
            const label = `Stability: mark ${quote(g.title)} done`;
            return preset(app, `goal.${g.id}`, label, 'choreDone', () =>
                said(
                    app,
                    link,
                    'notify',
                    appRequest(app, link, 'POST', `/api/quick/goals/${g.id}/done`, {}),
                    label,
                    'choreDone'
                )
            );
        }),
        preset(app, 'meal', 'Stability: add a meal', 'meal', () =>
            said(
                app,
                link,
                'notify',
                appRequest(app, link, 'POST', '/api/quick/meals', {}),
                'Stability: add a meal',
                'meal'
            )
        ),
        ...MOODS.map((m) => {
            const label = `Stability: mood ${m.word}`;
            return preset(app, `mood.${m.level}`, label, 'mood', () =>
                said(
                    app,
                    link,
                    'notify',
                    appRequest(app, link, 'PUT', '/api/quick/mood', { level: m.level }),
                    label,
                    'mood'
                )
            );
        }),
    ];
}

// --- Cadence: playback is in the browser, so its steps open Cadence at the music and it starts

export interface CadencePlaylist {
    id: string;
    name: string;
}

/** A page of Cadence to open: its app entry when the address is the usual one, else that address. */
export function cadenceOpen(link: AppLink, path: string, label: string, icon: IconName): Step {
    const usual = link.url === 'https://cadence.example.com';
    return s('pwa', {
        app: usual ? 'cadence' : 'other',
        path,
        url: link.url + path,
        from: { app: 'cadence', label, icon },
    });
}

export function cadencePresets(link: AppLink, playlists: CadencePlaylist[]): Preset[] {
    const app = 'cadence';
    return [
        ...playlists.map((p) => {
            const label = `Cadence: play ${quote(p.name)}`;
            return preset(app, `playlist.${p.id}`, label, 'playlist', () => [
                cadenceOpen(link, `/playlist/${encodeURIComponent(p.id)}?play=1`, label, 'playlist'),
            ]);
        }),
        preset(app, 'liked', 'Cadence: play liked songs', 'heart', () => [
            cadenceOpen(link, '/c/mix/liked?play=1', 'Cadence: play liked songs', 'heart'),
        ]),
        preset(app, 'shuffle', 'Cadence: shuffle everything', 'shuffle', () => [
            cadenceOpen(link, '/?shuffle=1', 'Cadence: shuffle everything', 'shuffle'),
        ]),
    ];
}

// --- Parcel, Recur, Lock: one line to read

export const parcelSteps = (link: AppLink) =>
    said(
        'parcel',
        link,
        'popup',
        appRequest('parcel', link, 'GET', '/api/reader/parcels'),
        'Parcel: show my parcels',
        'box'
    );

export const recurSteps = (link: AppLink) =>
    said(
        'recur',
        link,
        'popup',
        appRequest('recur', link, 'GET', '/api/quick/next?days=7'),
        'Recur: next payments',
        'payments'
    );

// Lock stays discreet: a neutral line, and the request can only read
export const lockSteps = (link: AppLink) =>
    said('lock', link, 'popup', appRequest('lock', link, 'GET', '/api/quick/status'), 'Lock: time left', 'clock');

// --- Servers (VPS Admin): the status; restarting the one app the token was made for

export interface ServerToken {
    scopes: string[];
    target?: { kind: string; id: string };
}

export const serverStatusSteps = (link: AppLink) =>
    said(
        'vps-admin',
        link,
        'popup',
        appRequest('vps-admin', link, 'GET', '/api/quick/status'),
        'Servers: show the status',
        'server'
    );

export const serverRestartSteps = (link: AppLink, target: string) =>
    said(
        'vps-admin',
        link,
        'notify',
        appRequest('vps-admin', link, 'POST', '/api/quick/restart', {}),
        `Servers: restart ${target}`,
        'restart'
    );

export function serverPresets(link: AppLink, t: ServerToken): Preset[] {
    const out: Preset[] = [];
    if (t.scopes.includes('status:read'))
        out.push(preset('vps-admin', 'status', 'Servers: show the status', 'server', () => serverStatusSteps(link)));
    if (t.scopes.includes('restart') && t.target)
        out.push(
            preset('vps-admin', 'restart', `Servers: restart ${t.target.id}`, 'restart', () =>
                serverRestartSteps(link, t.target!.id)
            )
        );
    return out;
}

/** Every preset of one connected app (the lists asked from the app). */
export async function appPresets(app: string, link: AppLink, get: Get): Promise<Preset[]> {
    switch (app) {
        case 'lights':
            return lightsPresets((await get<{ scenes: LightsScene[] }>('/api/scenes')).scenes);
        case 'stabilite':
            return stabilityPresets(link, (await get<{ goals: StabilityGoal[] }>('/api/quick/goals')).goals);
        case 'cadence':
            return cadencePresets(
                link,
                (await get<{ playlists: CadencePlaylist[] }>('/api/quick/playlists')).playlists
            );
        case 'parcel':
            return [preset('parcel', 'parcels', 'Parcel: show my parcels', 'box', () => parcelSteps(link))];
        case 'recur':
            return [preset('recur', 'next', 'Recur: next payments', 'payments', () => recurSteps(link))];
        case 'lock':
            return [preset('lock', 'status', 'Lock: time left', 'clock', () => lockSteps(link))];
        case 'vps-admin':
            return serverPresets(link, await get<ServerToken>('/api/quick/token'));
    }
    return [];
}

// --- Ready-made automations in the gallery, only for the apps connected

export interface AppTemplate {
    id: string;
    name: string;
    icon: IconName;
    hint: string;
    turns: () => Step[][];
}

const withIds = (l: Step[]) => l.map((x) => ({ ...x, id: x.id || newStep('stop').id }));

export function appTemplates(links: Record<string, AppLink>): AppTemplate[] {
    const out: AppTemplate[] = [];
    const t = (app: string, name: string, icon: IconName, hint: string, steps: (l: AppLink) => Step[]) => {
        const l = links[app];
        if (l) out.push({ id: `app.${app}`, name, icon, hint, turns: () => [withIds(steps(l))] });
    };
    t('parcel', 'My parcels', 'box', 'Where each parcel is', parcelSteps);
    t('recur', 'Next payments', 'payments', 'What is due this week', recurSteps);
    t('lock', 'Time left', 'clock', 'A quick look, nothing changes', lockSteps);
    t('stabilite', 'Meal', 'meal', 'Adds a meal in Stability', (l) =>
        said(
            'stabilite',
            l,
            'notify',
            appRequest('stabilite', l, 'POST', '/api/quick/meals', {}),
            'Stability: add a meal',
            'meal'
        )
    );
    t('cadence', 'Music', 'shuffle', 'Cadence plays everything', (l) => [
        cadenceOpen(l, '/?shuffle=1', 'Cadence: shuffle everything', 'shuffle'),
    ]);
    return out;
}
