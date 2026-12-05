// The backup file (Settings → General → Backup): everything Beacon keeps, in one JSON file the
// person saves where they like and opens again on a new phone. No Vue here: node tests import it.
import type { Action, Automation } from './actions';
import type { SavedTag } from './library';

export interface Backup {
    app: 'beacon';
    version: 1;
    saved: string;
    tags: SavedTag[];
    automations: Automation[];
}

export function makeBackup(tags: SavedTag[], automations: Automation[], now = new Date()): Backup {
    return { app: 'beacon', version: 1, saved: now.toISOString(), tags, automations };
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
    if (data.version !== 1) throw new Error('This backup comes from a newer Beacon. Update first.');
    const tags: SavedTag[] = (Array.isArray(data.tags) ? data.tags : []).filter(isObj).map((t) => ({
        uid: str(t.uid),
        name: str(t.name),
        place: str(t.place),
        icon: str(t.icon) || 'nfc',
        type: str(t.type),
        lastScanned: typeof t.lastScanned === 'number' ? t.lastScanned : 0,
        automation: str(t.automation) || undefined,
    }));
    const automations: Automation[] = (Array.isArray(data.automations) ? data.automations : [])
        .filter(isObj)
        .map((a) => ({
            id: str(a.id),
            key: str(a.key),
            name: str(a.name),
            actions: (Array.isArray(a.actions) ? a.actions : []).filter(
                (x): x is Action => isObj(x) && typeof x.type === 'string'
            ),
        }));
    if (tags.some((t) => !t.uid) || automations.some((a) => !a.id || !a.key))
        throw new Error('This backup is damaged.');
    return { app: 'beacon', version: 1, saved: str(data.saved), tags, automations };
}

/** The backup's file name: beacon-2026-12-05.json */
export const backupName = (now = new Date()) => `beacon-${now.toISOString().slice(0, 10)}.json`;
