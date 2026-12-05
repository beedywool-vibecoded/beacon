// What Beacon keeps on the phone: the tag library and the automations, in Capacitor Preferences
// (Android's SharedPreferences "CapacitorStorage", which the automation activity reads too). Loaded
// once at start; every change is written straight away.
import { reactive } from 'vue';
import { Preferences } from '@capacitor/preferences';
import { AUTOMATIONS_KEY, type Automation } from './actions';
import { SCANS_KEY, TAGS_KEY, mergeScans, type SavedTag } from './library';
import type { Backup } from './backup';
import type { TagInfo } from './nfc';

export const store = reactive({
    loaded: false,
    tags: [] as SavedTag[],
    automations: [] as Automation[],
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
    const [tags, automations, scans] = await Promise.all([
        readJson<SavedTag[]>(TAGS_KEY, []),
        readJson<Automation[]>(AUTOMATIONS_KEY, []),
        readJson<Record<string, number>>(SCANS_KEY, {}),
    ]);
    store.tags = mergeScans(tags, scans);
    store.automations = automations;
    store.loaded = true;
}

/** The native side may have scanned tags while Beacon was in the background. */
export async function refreshScans() {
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

export async function restoreBackup(b: Backup) {
    store.tags = b.tags;
    store.automations = b.automations;
    await Promise.all([saveTags(), saveAutomations()]);
}
