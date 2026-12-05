// The app connections of Settings → Apps, kept in Preferences (`beacon.apps`), and what they give:
// one "Your apps" preset source per connected app, and Lights' scenes for the light step's editor.
// Lists are asked from the apps with the token when "Add a step" opens (CORS: the apps answer token
// requests from any origin); the steps themselves run natively, without the WebView.
import { reactive } from 'vue';
import { Preferences } from '@capacitor/preferences';
import { APPS, APPS_KEY, appDef, relinkSteps, type AppLink } from './appLinks';
import { appPresets, type LightsScene } from './appPresets';
import { registerPresetSource, registerSceneSource, unregisterPresetSource } from './presets';
import { putAutomation, store } from './store';

export const links = reactive<Record<string, AppLink>>({});

/** A request to a connected app with its token; throws an Error with a line for people. */
export async function appGet<T>(link: AppLink, path: string, timeout = 10_000): Promise<T> {
    const ctrl = new AbortController();
    const timer = setTimeout(() => ctrl.abort(), timeout);
    let res: Response;
    try {
        res = await fetch(link.url + path, {
            headers: { Authorization: `Bearer ${link.token}`, Accept: 'application/json' },
            credentials: 'omit',
            signal: ctrl.signal,
        });
    } catch {
        throw new Error(navigator.onLine ? 'The app did not answer. Check the address.' : 'You are offline.');
    } finally {
        clearTimeout(timer);
    }
    if (res.status === 401 || res.status === 403) throw new Error('The app refused this token.');
    if (!res.ok) throw new Error(`The app answered with an error (${res.status}).`);
    try {
        return (await res.json()) as T;
    } catch {
        throw new Error('This address is not that app.');
    }
}

function register(id: string) {
    const link = links[id];
    if (!link) {
        unregisterPresetSource(id);
        if (id === 'lights') registerSceneSource(null);
        return;
    }
    registerPresetSource({
        id,
        name: appDef(id)?.name ?? id,
        list: () => appPresets(id, link, (path) => appGet(link, path)),
    });
    if (id === 'lights')
        registerSceneSource({
            name: 'Lights',
            list: async () =>
                (await appGet<{ scenes: LightsScene[] }>(link, '/api/scenes')).scenes.map((s) => ({
                    id: s.id,
                    name: s.name,
                    icon: 'lightbulb' as const,
                    look: s.state,
                })),
        });
}

export async function loadLinks() {
    const { value } = await Preferences.get({ key: APPS_KEY });
    let saved: Record<string, AppLink> = {};
    try {
        saved = value ? (JSON.parse(value) as Record<string, AppLink>) : {};
    } catch {
        // a broken value: no connections
    }
    for (const a of APPS) {
        const l = saved[a.id];
        if (l?.url && l.token) links[a.id] = { url: l.url, token: l.token };
        register(a.id);
    }
}

const saveLinks = () => Preferences.set({ key: APPS_KEY, value: JSON.stringify(links) });

/** Saves a connection; the steps already made from that app follow it (address, token). */
export async function putLink(id: string, link: AppLink) {
    const old = links[id] ? { ...links[id] } : undefined;
    links[id] = link;
    await saveLinks();
    register(id);
    for (const a of store.automations) {
        if (relinkSteps(a.turns, id, old, link)) await putAutomation(a);
    }
}

export async function removeLink(id: string) {
    delete links[id];
    await saveLinks();
    register(id);
}

/** The backup's connections replace these. */
export async function restoreLinks(saved: Record<string, AppLink> | undefined) {
    for (const k of Object.keys(links)) delete links[k];
    for (const a of APPS) {
        const l = saved?.[a.id];
        if (l?.url && l.token) links[a.id] = { url: l.url, token: l.token };
        register(a.id);
    }
    await saveLinks();
}
