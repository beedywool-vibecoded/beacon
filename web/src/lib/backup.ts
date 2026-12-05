// The backup file (Settings → General → Backup): everything Beacon keeps, in one JSON file the
// person saves where they like and opens again on a new phone. No Vue here: node tests import it.
import { migrateAutomation, type Automation } from './actions.ts';
import type { Chore } from './chores.ts';
import { readAlarm, type Alarm } from './alarms.ts';
import type { SavedTag } from './library';
import type { AppLink } from './appLinks.ts';
import { readWebApps, type WebApp } from './pwas.ts';

export interface Backup {
    app: 'beacon';
    /** 2 since 0.2.0 (steps, chores); 1 is still read */
    version: 2;
    saved: string;
    tags: SavedTag[];
    automations: Automation[];
    chores: Chore[];
    /** The app connections (Settings → Apps), since 0.3.0; their tokens are in the automations too */
    apps?: Record<string, AppLink>;
    /** Your web apps (Settings → Apps), since 0.3.1 */
    webApps?: WebApp[];
    /** Alarms, since 0.4.0 */
    alarms?: Alarm[];
}

export function makeBackup(
    tags: SavedTag[],
    automations: Automation[],
    chores: Chore[] = [],
    now = new Date(),
    apps: Record<string, AppLink> = {},
    webApps: WebApp[] = [],
    alarms: Alarm[] = []
): Backup {
    return { app: 'beacon', version: 2, saved: now.toISOString(), tags, automations, chores, apps, webApps, alarms };
}

const str = (v: unknown) => (typeof v === 'string' ? v : '');
const isObj = (v: unknown): v is Record<string, unknown> => typeof v === 'object' && v !== null && !Array.isArray(v);

/** Reads a backup file's text; throws an Error with a message for people when it isn't one. */
export function parseBackup(text: string): Backup {
    let data: unknown;
    try {
        data = JSON.parse(text);
    } catch {
        throw new Error('This file is not a Beacon backup.');
    }
    if (!isObj(data) || data.app !== 'beacon') throw new Error('This file is not a Beacon backup.');
    if (data.version !== 1 && data.version !== 2)
        throw new Error('This backup comes from a newer Beacon. Update first.');
    const tags: SavedTag[] = (Array.isArray(data.tags) ? data.tags : []).filter(isObj).map((t) => ({
        uid: str(t.uid),
        name: str(t.name),
        place: str(t.place),
        icon: str(t.icon) || 'nfc',
        type: str(t.type),
        lastScanned: typeof t.lastScanned === 'number' ? t.lastScanned : 0,
        automation: str(t.automation) || undefined,
        ...(str(t.chore) ? { chore: str(t.chore) } : {}),
    }));
    const automations = (Array.isArray(data.automations) ? data.automations : []).map(migrateAutomation);
    const chores: Chore[] = (Array.isArray(data.chores) ? data.chores : []).filter(isObj).map((c) => ({
        id: str(c.id),
        key: str(c.key),
        name: str(c.name),
        icon: str(c.icon) || 'chores',
        schedule: isObj(c.schedule)
            ? (c.schedule as unknown as Chore['schedule'])
            : { kind: 'every', every: 3, unit: 'days' },
        created: typeof c.created === 'number' ? c.created : Date.now(),
    }));
    if (tags.some((t) => !t.uid) || automations.some((a) => !a) || chores.some((c) => !c.id || !c.key))
        throw new Error('This backup is damaged.');
    return {
        app: 'beacon',
        version: 2,
        saved: str(data.saved),
        tags,
        automations: automations as Automation[],
        chores,
        apps: readApps(data.apps),
        webApps: readWebApps(data.webApps),
        alarms: (Array.isArray(data.alarms) ? data.alarms : []).map(readAlarm).filter((a): a is Alarm => !!a),
    };
}

function readApps(v: unknown): Record<string, AppLink> {
    const out: Record<string, AppLink> = {};
    if (!isObj(v)) return out;
    for (const [k, l] of Object.entries(v)) {
        if (isObj(l) && str(l.url) && str(l.token)) out[k] = { url: str(l.url), token: str(l.token) };
    }
    return out;
}

/** The backup's file name: beacon-2026-12-05.json */
export const backupName = (now = new Date()) => `beacon-${now.toISOString().slice(0, 10)}.json`;
