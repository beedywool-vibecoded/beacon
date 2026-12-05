// The named tag library: what Beacon remembers about a tag, keyed by its UID. No Vue here.
import type { IconName } from '@beedywool/kit/components/Icon.vue';

export interface SavedTag {
    uid: string;
    name: string;
    place: string;
    /** A name from TAG_ICONS */
    icon: string;
    /** The chip, as read the last time ("NTAG215") */
    type: string;
    /** When it last touched the phone (ms), 0 when never since it was saved */
    lastScanned: number;
    /** The automation written on it, when there is one */
    automation?: string;
    /** The chore written on it, when there is one */
    chore?: string;
}

export const TAGS_KEY = 'beacon.tags';
/** Written by the native side when an automation tag is scanned with Beacon closed: { uid: ms } */
export const SCANS_KEY = 'beacon.scans';

/** The icons a tag can have in the library (all in icons.ts). */
export const TAG_ICONS: IconName[] = [
    'nfc',
    'home',
    'bed',
    'kitchen',
    'door',
    'bathtub',
    'tv',
    'desk',
    'work',
    'laptop',
    'car',
    'garage',
    'bike',
    'key',
    'gym',
    'coffee',
    'plant',
    'pets',
    'alarm',
    'lightbulb',
    'music',
    'shopping',
    'medication',
    'luggage',
];

export const tagIcon = (name: string): IconName =>
    (TAG_ICONS as string[]).includes(name) ? (name as IconName) : 'nfc';

/** Latest scan time per tag: the library's own, or a newer one the native side wrote. */
export function mergeScans(tags: SavedTag[], scans: Record<string, number>): SavedTag[] {
    return tags.map((t) => {
        const s = scans[t.uid];
        return typeof s === 'number' && s > t.lastScanned ? { ...t, lastScanned: s } : t;
    });
}

/** "Just now", "5 min ago", "3 h ago", "2 days ago", or a date. */
export function ago(ms: number, now = Date.now()): string {
    if (!ms) return 'Not scanned yet';
    const s = Math.max(0, Math.round((now - ms) / 1000));
    if (s < 60) return 'Just now';
    if (s < 3600) return `${Math.floor(s / 60)} min ago`;
    if (s < 86400) return `${Math.floor(s / 3600)} h ago`;
    const d = Math.floor(s / 86400);
    if (d < 30) return d === 1 ? 'Yesterday' : `${d} days ago`;
    return new Date(ms).toLocaleDateString();
}
