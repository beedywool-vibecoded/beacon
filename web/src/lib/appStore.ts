// The app connections of Settings → Apps, kept in Preferences (`beacon.apps`), and what they give:
// one "Your apps" preset source per connected app, and Lights' scenes for the light step's editor.
// Lists are asked from the apps with the token when "Add a step" opens (CORS: the apps answer token
// requests from any origin); the steps themselves run natively, without the WebView. Also the
// person's web apps (lib/pwas.ts).
import { reactive } from 'vue';
import { Preferences } from '@capacitor/preferences';
import { APPS, APPS_KEY, appDef, relinkSteps, type AppLink } from './appLinks';
import { appPresets, type LightsScene } from './appPresets';
import { registerPresetSource, registerSceneSource, unregisterPresetSource } from './presets';
import { pwaLink, readWebApps, WEBAPPS_KEY, type WebApp } from './pwas';
import { putAutomation, store } from './store';
import type { Step } from './steps';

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

// --- Your web apps (Settings → Apps): name and address, for the step "Your web apps"

export const webApps = reactive<WebApp[]>([]);

export async function loadWebApps() {
    const { value } = await Preferences.get({ key: WEBAPPS_KEY });
    let saved: unknown = [];
    try {
        saved = value ? JSON.parse(value) : [];
    } catch {
        // a broken value: none
    }
    webApps.splice(0, webApps.length, ...readWebApps(saved));
}

const saveWebApps = () => Preferences.set({ key: WEBAPPS_KEY, value: JSON.stringify(webApps) });

/**
 * Adds or changes one; the steps that open it follow its new address. Returns how many automations
 * changed.
 */
export async function putWebApp(w: WebApp) {
    const i = webApps.findIndex((x) => x.id === w.id);
    if (i < 0) webApps.push(w);
    else webApps.splice(i, 1, w);
    await saveWebApps();
    for (const a of store.automations) {
        if (relinkWebApp(a.turns, w)) await putAutomation(a);
    }
}

/** Removes one: steps that open it keep their link (and the name it had) and still work. */
export async function removeWebApp(id: string) {
    const i = webApps.findIndex((x) => x.id === id);
    if (i >= 0) webApps.splice(i, 1);
    await saveWebApps();
}

/** The backup's web apps replace these. */
export async function restoreWebApps(saved: WebApp[]) {
    webApps.splice(0, webApps.length, ...readWebApps(saved));
    await saveWebApps();
}

export const webAppById = (id: string) => webApps.find((w) => w.id === id);

/** Steps opening this web app (nested ones too) get its name and new address. */
function relinkWebApp(lists: Step[][], w: WebApp): number {
    let n = 0;
    const walk = (list: Step[] | undefined) => {
        for (const s of list ?? []) {
            if (s.type === 'pwa' && s.app === w.id) {
                s.url = pwaLink(w.url, s.path);
                s.label = w.name;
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
