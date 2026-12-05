// What Beacon keeps on the phone: the tag library and the automations, in Capacitor Preferences
// (Android's SharedPreferences "CapacitorStorage", which the automation activity reads too). Loaded
// once at start; every change is written straight away.
import { reactive } from 'vue';
import { Preferences } from '@capacitor/preferences';
import { AUTOMATIONS_KEY, migrateAutomation, type Automation } from './actions';
import { CHORES_KEY, CHORE_DONE_KEY, type Chore } from './chores';
import { BeaconNfc, type RunEntry } from './nfc';
import { SCANS_KEY, TAGS_KEY, mergeScans, type SavedTag } from './library';
import type { Backup } from './backup';
import type { TagInfo } from './nfc';

export interface Light {
    address: string;
    name: string;
}
export interface Printer {
    host: string;
    port: number;
}
export const DEFAULT_PRINTER = '192.168.1.66';
export const RUNS_KEY = 'beacon.runs';
export const VARS_KEY = 'beacon.vars';
export const LIGHT_KEY = 'beacon.light';
export const PRINTER_KEY = 'beacon.printer';

export const store = reactive({
    loaded: false,
    tags: [] as SavedTag[],
    automations: [] as Automation[],
    chores: [] as Chore[],
    /** Native: when each chore was done, oldest first */
    choreDone: {} as Record<string, number[]>,
    /** Native: the last 50 runs, newest first */
    runs: [] as RunEntry[],
    /** Native: the values "Remember a value" keeps */
    vars: {} as Record<string, string>,
    /** The light strip automations drive (picked in Settings) */
    light: null as Light | null,
    /** The printer print steps send to */
    printer: { host: DEFAULT_PRINTER, port: 9100 } as Printer,
});

async function readJson<T>(key: string, fallback: T): Promise<T> {
    const { value } = await Preferences.get({ key });
    if (!value) return fallback;
    try {
        return JSON.parse(value) as T;
    } catch {
        return fallback;
    }
}

export async function loadStore() {
    const [tags, automations, scans, chores, light, printer] = await Promise.all([
        readJson<SavedTag[]>(TAGS_KEY, []),
        readJson<unknown[]>(AUTOMATIONS_KEY, []),
        readJson<Record<string, number>>(SCANS_KEY, {}),
        readJson<Chore[]>(CHORES_KEY, []),
        readJson<Light | null>(LIGHT_KEY, null),
        readJson<Printer | null>(PRINTER_KEY, null),
    ]);
    store.tags = mergeScans(tags, scans);
    const migrated = automations.map(migrateAutomation).filter((a): a is Automation => !!a);
    store.automations = migrated;
    store.chores = chores;
    store.light = light;
    if (printer?.host) store.printer = printer;
    await refreshNative();
    store.loaded = true;
    // 0.1 automations are kept as 0.2 from now on (the native side reads both)
    if (automations.some((a) => !(a as { v?: number }).v)) await saveAutomations();
}

/** What the native side wrote while Beacon was closed: runs, values, chores done. */
export async function refreshNative() {
    const [runs, vars, done] = await Promise.all([
        readJson<RunEntry[]>(RUNS_KEY, []),
        readJson<Record<string, string>>(VARS_KEY, {}),
        readJson<Record<string, number[]>>(CHORE_DONE_KEY, {}),
    ]);
    store.runs = runs;
    store.vars = vars;
    store.choreDone = done;
}

/** The native side may have scanned tags while Beacon was in the background. */
export async function refreshScans() {
    void refreshNative();
    store.tags = mergeScans(store.tags, await readJson<Record<string, number>>(SCANS_KEY, {}));
}

/** What each tag held the last time it touched the phone in this session (not kept). */
export const reads = reactive<Record<string, TagInfo>>({});

const saveTags = () => Preferences.set({ key: TAGS_KEY, value: JSON.stringify(store.tags) });
const saveAutomations = () => Preferences.set({ key: AUTOMATIONS_KEY, value: JSON.stringify(store.automations) });

export const findTag = (uid: string) => store.tags.find((t) => t.uid === uid);

export async function putTag(tag: SavedTag) {
    const i = store.tags.findIndex((t) => t.uid === tag.uid);
    if (i >= 0) store.tags[i] = tag;
    else store.tags.unshift(tag);
    await saveTags();
}

export async function removeTag(uid: string) {
    store.tags = store.tags.filter((t) => t.uid !== uid);
    await saveTags();
}

/** A known tag touched the phone inside Beacon. */
export async function touchTag(uid: string, type: string) {
    const t = findTag(uid);
    if (!t) return;
    t.lastScanned = Date.now();
    if (type) t.type = type;
    await saveTags();
}

export async function putAutomation(a: Automation) {
    const i = store.automations.findIndex((x) => x.id === a.id);
    if (i >= 0) store.automations[i] = a;
    else store.automations.push(a);
    await saveAutomations();
}

export async function removeAutomation(id: string) {
    store.automations = store.automations.filter((a) => a.id !== id);
    for (const t of store.tags) if (t.automation === id) t.automation = undefined;
    await Promise.all([saveAutomations(), saveTags()]);
}

const saveChores = async () => {
    await Preferences.set({ key: CHORES_KEY, value: JSON.stringify(store.chores) });
    await BeaconNfc.syncChores().catch(() => {});
};

export async function putChore(c: Chore) {
    const i = store.chores.findIndex((x) => x.id === c.id);
    if (i >= 0) store.chores[i] = c;
    else store.chores.push(c);
    await saveChores();
}

export async function removeChore(id: string) {
    store.chores = store.chores.filter((c) => c.id !== id);
    await saveChores();
}

export async function markChoreDone(id: string) {
    await BeaconNfc.choreDone({ id });
    await refreshNative();
}

export const lastDone = (id: string) => store.choreDone[id]?.slice(-1)[0] ?? null;

export async function setLight(l: Light | null) {
    store.light = l;
    if (l) await Preferences.set({ key: LIGHT_KEY, value: JSON.stringify(l) });
    else await Preferences.remove({ key: LIGHT_KEY });
}

export async function setPrinter(p: Printer) {
    store.printer = p;
    await Preferences.set({ key: PRINTER_KEY, value: JSON.stringify(p) });
}

export async function clearRuns() {
    store.runs = [];
    await Preferences.remove({ key: RUNS_KEY });
}

export async function clearVars() {
    store.vars = {};
    await Preferences.remove({ key: VARS_KEY });
}

export async function restoreBackup(b: Backup) {
    store.tags = b.tags;
    store.automations = b.automations;
    store.chores = b.chores;
    await Promise.all([saveTags(), saveAutomations(), saveChores()]);
}
